package com.muqiu.managentcenter.poe2.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.muqiu.managentcenter.common.ApiException;
import com.muqiu.managentcenter.common.ErrorCode;
import com.muqiu.managentcenter.poe2.dto.Poe2Dtos.RateSnapshot;
import com.muqiu.managentcenter.poe2.dto.Poe2Dtos.RollTierView;
import com.muqiu.managentcenter.poe2.dto.Poe2Dtos.TabletEntryView;
import com.muqiu.managentcenter.poe2.dto.Poe2Dtos.TabletMarketResponse;
import com.muqiu.managentcenter.poe2.dto.Poe2Dtos.TabletModView;
import com.muqiu.managentcenter.poe2.dto.Poe2Dtos.TopValueModView;
import com.muqiu.managentcenter.poe2.repository.Poe2TabletRepository;
import com.muqiu.managentcenter.poe2.repository.Poe2TabletRepository.CatalogCacheRow;
import com.muqiu.managentcenter.poe2.repository.Poe2TabletRepository.TierStateRow;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** PoE2 石板词缀目录与档位价格聚合服务。 */
@Service
public class Poe2TabletCatalogService {

    private static final Logger log = LoggerFactory.getLogger(Poe2TabletCatalogService.class);
    private static final String CATALOG_KEY = "poe2_cn_tablets";
    public static final int DEFAULT_IMPLICIT_USES_MIN = 10;

    private static final Pattern MODS_VIEW_PATTERN = Pattern.compile("new\\s+ModsView\\((\\{.*?\\})\\);", Pattern.DOTALL);
    private static final Pattern HTML_TAG_PATTERN = Pattern.compile("<[^>]+>");
    private static final Pattern RANGE_PATTERN = Pattern.compile("\\((\\d+(?:\\.\\d+)?)\\s*[—\\-]\\s*(\\d+(?:\\.\\d+)?)\\)");
    private static final Pattern SINGLE_NUM_PATTERN = Pattern.compile("(\\d+(?:\\.\\d+)?)");

    public record TabletDef(
            String code,
            String name,
            String slug,
            String implicitStatId,
            String implicitDesc) {}

    public static final List<TabletDef> TABLET_DEFS = List.of(
            new TabletDef("breach", "裂隙石板", "Breach_Tablet", "implicit.stat_2219129443", "为一张地图增加异界裂隙"),
            new TabletDef("expedition", "先祖秘藏石板", "Expedition_Tablet", "implicit.stat_1714888636", "为一张地图增加卡古兰先祖秘藏"),
            new TabletDef("delirium", "惊悸迷雾石板", "Delirium_Tablet", "implicit.stat_3879011313", "为一张地图增加惊悸迷雾之镜"),
            new TabletDef("ritual", "驱灵仪式石板", "Ritual_Tablet", "implicit.stat_3166002380", "为一张地图增加驱灵祭坛"),
            new TabletDef("irradiated", "能量辐照石板", "Irradiated_Tablet", "implicit.stat_4041853756", "为一张地图增加能量辐照"),
            new TabletDef("overseer", "霸主石板", "Overseer_Tablet", "implicit.stat_3376302538", "强化一张地图中的地图首领"),
            new TabletDef("abyss", "深渊石板", "Abyss_Tablet", "implicit.stat_2369421690", "为一张地图增加深渊"),
            new TabletDef("temple", "神庙石板", "Temple_Tablet", "implicit.stat_3035440454", "为一张地图增加瓦尔灯塔")
    );

    private final Poe2TabletRepository repository;
    private final Poe2CurrencyRateService rateService;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public Poe2TabletCatalogService(
            Poe2TabletRepository repository,
            Poe2CurrencyRateService rateService,
            ObjectMapper objectMapper) {
        this.repository = repository;
        this.rateService = rateService;
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
    }

    public TabletMarketResponse getMarketView(String unit, boolean forceRefreshCatalog) {
        String normalizedUnit = "divine".equalsIgnoreCase(unit) ? "divine" : "exalted";
        BaseCatalog base = loadBaseCatalog(forceRefreshCatalog);
        RateSnapshot rates = rateService.getRates(false);

        Map<String, TierStateRow> stateIndex = new HashMap<>();
        for (TierStateRow row : repository.findAllTierStates()) {
            stateIndex.put(row.tabletCode() + "|" + row.modKey() + "|" + row.tierKey(), row);
        }

        List<TabletEntryView> enrichedTablets = new ArrayList<>();
        for (TabletEntryView tablet : base.tablets()) {
            List<TabletModView> prefixes = enrichMods(tablet.code(), tablet.prefixes(), stateIndex);
            List<TabletModView> suffixes = enrichMods(tablet.code(), tablet.suffixes(), stateIndex);

            List<TabletModView> allMods = new ArrayList<>(prefixes.size() + suffixes.size());
            allMods.addAll(prefixes);
            allMods.addAll(suffixes);

            List<TabletModView> pricedSorted = allMods.stream()
                    .filter(m -> m.lowestRollPrice() != null && m.lowestRollPrice().medianExalted() != null)
                    .sorted(Comparator.comparingDouble((TabletModView m) -> m.lowestRollPrice().medianExalted()).reversed())
                    .limit(10)
                    .toList();

            List<TopValueModView> top10 = new ArrayList<>();
            for (int i = 0; i < pricedSorted.size(); i++) {
                TabletModView m = pricedSorted.get(i);
                top10.add(new TopValueModView(
                        i + 1,
                        m.modKey(),
                        m.name(),
                        m.generationType(),
                        m.description(),
                        m.officialStatId(),
                        m.lowestRollPrice()));
            }

            enrichedTablets.add(new TabletEntryView(
                    tablet.code(),
                    tablet.name(),
                    tablet.slug(),
                    tablet.sourceUrl(),
                    tablet.implicitStatId(),
                    tablet.implicitDesc(),
                    DEFAULT_IMPLICIT_USES_MIN,
                    top10,
                    prefixes,
                    suffixes));
        }

        return new TabletMarketResponse(base.source(), base.updatedAt(), normalizedUnit, rates, enrichedTablets);
    }

    private BaseCatalog loadBaseCatalog(boolean forceRefresh) {
        Optional<CatalogCacheRow> cached = repository.findCatalogCache(CATALOG_KEY);
        if (!forceRefresh && cached.isPresent()) {
            try {
                BaseCatalog base = objectMapper.readValue(cached.get().payloadJson(), BaseCatalog.class);
                return base;
            } catch (Exception e) {
                log.warn("[poe2] 反序列化石板目录缓存失败: {}", e.getMessage());
            }
        }
        try {
            return refreshFromPoe2Db();
        } catch (Exception e) {
            log.warn("[poe2] 拉取 PoE2DB 目录失败，回退占位目录: {}", e.getMessage());
            if (cached.isPresent()) {
                try {
                    return objectMapper.readValue(cached.get().payloadJson(), BaseCatalog.class);
                } catch (Exception ignored) {
                }
            }
            return buildSkeletonCatalog();
        }
    }

    public BaseCatalog refreshFromPoe2Db() {
        List<TabletEntryView> tablets = new ArrayList<>();
        for (TabletDef def : TABLET_DEFS) {
            String url = "https://poe2db.tw/cn/" + def.slug();
            String html = fetchHtml(url);
            ParsedMods parsed = parseModsViewHtml(def.code(), html);
            tablets.add(new TabletEntryView(
                    def.code(),
                    def.name(),
                    def.slug(),
                    url,
                    def.implicitStatId(),
                    def.implicitDesc(),
                    DEFAULT_IMPLICIT_USES_MIN,
                    List.of(),
                    parsed.prefixes(),
                    parsed.suffixes()));
        }
        Instant now = Instant.now();
        BaseCatalog base = new BaseCatalog("poe2db.tw/cn", now.toString(), tablets);
        try {
            repository.upsertCatalogCache(CATALOG_KEY, "poe2db.tw/cn", objectMapper.writeValueAsString(base), now);
        } catch (Exception e) {
            log.warn("[poe2] 缓存石板目录失败: {}", e.getMessage());
        }
        return base;
    }

    private BaseCatalog buildSkeletonCatalog() {
        List<TabletEntryView> tablets = TABLET_DEFS.stream()
                .map(def -> new TabletEntryView(
                        def.code(),
                        def.name(),
                        def.slug(),
                        "https://poe2db.tw/cn/" + def.slug(),
                        def.implicitStatId(),
                        def.implicitDesc(),
                        DEFAULT_IMPLICIT_USES_MIN,
                        List.of(),
                        List.of(),
                        List.of()))
                .toList();
        return new BaseCatalog("skeleton-fallback", Instant.now().toString(), tablets);
    }

    private List<TabletModView> enrichMods(
            String tabletCode,
            List<TabletModView> mods,
            Map<String, TierStateRow> stateIndex) {
        if (mods == null) {
            return List.of();
        }
        List<TabletModView> result = new ArrayList<>(mods.size());
        for (TabletModView m : mods) {
            String modKey = (m.modKey() != null && !m.modKey().isBlank())
                    ? m.modKey()
                    : buildModKey(tabletCode, m.generationType(), m.family(), m.name(), m.level());
            List<RollTierView> baseTiers = (m.rollTiers() != null && !m.rollTiers().isEmpty())
                    ? m.rollTiers()
                    : buildRollTiers(m.description());

            List<RollTierView> mergedTiers = new ArrayList<>(baseTiers.size());
            for (RollTierView tier : baseTiers) {
                TierStateRow row = stateIndex.get(tabletCode + "|" + modKey + "|" + tier.tierKey());
                if (row != null) {
                    mergedTiers.add(new RollTierView(
                            tier.tierKey(),
                            tier.tierLabel(),
                            tier.rollMin(),
                            tier.rollMax(),
                            row.loaded(),
                            row.totalCount(),
                            row.sampleCount(),
                            row.minExalted(),
                            row.medianExalted(),
                            row.minDivine(),
                            row.medianDivine(),
                            row.lastLoadedAt() != null ? row.lastLoadedAt().toString() : null));
                } else {
                    mergedTiers.add(tier);
                }
            }

            RollTierView lowest = mergedTiers.isEmpty() ? null : mergedTiers.get(0);
            result.add(new TabletModView(
                    modKey,
                    m.name(),
                    m.generationType(),
                    m.level(),
                    m.weight(),
                    m.family(),
                    m.description(),
                    m.officialStatId(),
                    lowest,
                    mergedTiers));
        }
        return result;
    }

    public ParsedMods parseModsViewHtml(String tabletCode, String html) {
        Matcher m = MODS_VIEW_PATTERN.matcher(html);
        if (!m.find()) {
            throw new ApiException(ErrorCode.INTERNAL_ERROR, "未能从 PoE2DB 页面解析出 ModsView 数据");
        }
        try {
            JsonNode root = objectMapper.readTree(m.group(1));
            List<TabletModView> prefixes = new ArrayList<>();
            List<TabletModView> suffixes = new ArrayList<>();

            JsonNode normal = root.path("normal");
            if (normal.isArray()) {
                for (JsonNode item : normal) {
                    String genType = item.path("ModGenerationTypeID").asText("");
                    if (!"1".equals(genType) && !"2".equals(genType)) {
                        continue;
                    }
                    String genLabel = "1".equals(genType) ? "PREFIX" : "SUFFIX";
                    String name = item.path("Name").asText("");
                    int level = item.path("Level").asInt(1);
                    double weight = item.path("DropChance").asDouble(0);
                    String family = item.path("ModFamilyList").isArray() && !item.path("ModFamilyList").isEmpty()
                            ? item.path("ModFamilyList").get(0).asText("")
                            : "";
                    String desc = cleanHtmlText(item.path("str").asText(""));
                    String modKey = buildModKey(tabletCode, genLabel, family, name, level);
                    List<RollTierView> rollTiers = buildRollTiers(desc);
                    RollTierView lowest = rollTiers.isEmpty() ? null : rollTiers.get(0);

                    TabletModView entry = new TabletModView(
                            modKey,
                            name,
                            genLabel,
                            level,
                            weight,
                            family,
                            desc,
                            null,
                            lowest,
                            rollTiers);
                    if ("PREFIX".equals(genLabel)) {
                        prefixes.add(entry);
                    } else {
                        suffixes.add(entry);
                    }
                }
            }
            return new ParsedMods(prefixes, suffixes);
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            throw new ApiException(ErrorCode.INTERNAL_ERROR, "解析 PoE2DB 词缀 JSON 失败");
        }
    }

    public static List<RollTierView> buildRollTiers(String description) {
        if (description == null || description.isBlank()) {
            return List.of(emptyTier("FIXED", "固定值", null, null));
        }
        Matcher rm = RANGE_PATTERN.matcher(description);
        if (rm.find()) {
            int minVal = (int) Math.round(Double.parseDouble(rm.group(1)));
            int maxVal = (int) Math.round(Double.parseDouble(rm.group(2)));
            if (maxVal < minVal) {
                int tmp = minVal;
                minVal = maxVal;
                maxVal = tmp;
            }
            int count = maxVal - minVal + 1;
            if (count <= 1) {
                return List.of(emptyTier("FIXED", "固定值", (double) minVal, (double) minVal));
            }
            if (count == 2) {
                return List.of(
                        emptyTier("LOW", "最低档", (double) minVal, (double) minVal),
                        emptyTier("HIGH", "最高档", (double) maxVal, (double) maxVal));
            }
            int subSize = count / 3;
            int lowSize = count - 2 * subSize;
            int lowEnd = minVal + lowSize - 1;
            int midStart = lowEnd + 1;
            int midEnd = midStart + subSize - 1;
            int highStart = midEnd + 1;
            return List.of(
                    emptyTier("LOW", "最低档", (double) minVal, (double) lowEnd),
                    emptyTier("MID", "中间档", (double) midStart, (double) midEnd),
                    emptyTier("HIGH", "最高档", (double) highStart, (double) maxVal));
        }

        Matcher sm = SINGLE_NUM_PATTERN.matcher(description);
        if (sm.find()) {
            double val = Double.parseDouble(sm.group(1));
            return List.of(emptyTier("FIXED", "固定值", val, val));
        }
        return List.of(emptyTier("FIXED", "固定值", null, null));
    }

    private static RollTierView emptyTier(String tierKey, String tierLabel, Double rollMin, Double rollMax) {
        return new RollTierView(tierKey, tierLabel, rollMin, rollMax, false, 0, 0, null, null, null, null, null);
    }

    private static String buildModKey(String tabletCode, String genType, String family, String name, int level) {
        String base = (family != null && !family.isBlank()) ? family : name;
        return tabletCode + ":" + genType + ":" + base + ":L" + level;
    }

    private String fetchHtml(String url) {
        try {
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(Duration.ofSeconds(20))
                    .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/131.0.0.0 Safari/537.36")
                    .header("Accept-Language", "zh-CN,zh;q=0.9")
                    .GET()
                    .build();
            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() < 200 || resp.statusCode() >= 300 || resp.body() == null) {
                throw new ApiException(ErrorCode.INTERNAL_ERROR, "拉取 PoE2DB 页面失败: HTTP " + resp.statusCode());
            }
            return resp.body();
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            throw new ApiException(ErrorCode.INTERNAL_ERROR, "请求 PoE2DB 网络异常");
        }
    }

    static String cleanHtmlText(String raw) {
        if (raw == null) return "";
        String noTags = HTML_TAG_PATTERN.matcher(raw.replace("<br>", "\n").replace("<br/>", "\n")).replaceAll("");
        return noTags.replace("&mdash;", "—")
                .replace("&ndash;", "—")
                .replace("&nbsp;", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }

    public record ParsedMods(List<TabletModView> prefixes, List<TabletModView> suffixes) {}
    public record BaseCatalog(String source, String updatedAt, List<TabletEntryView> tablets) {}
}
