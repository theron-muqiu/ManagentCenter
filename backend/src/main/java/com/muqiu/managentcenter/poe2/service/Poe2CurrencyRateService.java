package com.muqiu.managentcenter.poe2.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.muqiu.managentcenter.poe2.config.Poe2Properties;
import com.muqiu.managentcenter.poe2.dto.Poe2Dtos.IngestListingItem;
import com.muqiu.managentcenter.poe2.dto.Poe2Dtos.RateSnapshot;
import com.muqiu.managentcenter.poe2.repository.Poe2TabletRepository;
import com.muqiu.managentcenter.poe2.repository.Poe2TabletRepository.RateCacheRow;
import com.muqiu.managentcenter.poe2.repository.Poe2TabletRepository.TierStateRow;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/** 通货汇率定时拉取、缓存与存量标价重算服务。 */
@Service
public class Poe2CurrencyRateService {

    private static final Logger log = LoggerFactory.getLogger(Poe2CurrencyRateService.class);
    private static final String RATE_KEY_DEFAULT = "poe2_cn";

    private final Poe2TabletRepository repository;
    private final Poe2ValuationService valuationService;
    private final Poe2Properties properties;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public Poe2CurrencyRateService(
            Poe2TabletRepository repository,
            Poe2ValuationService valuationService,
            Poe2Properties properties,
            ObjectMapper objectMapper) {
        this.repository = repository;
        this.valuationService = valuationService;
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(8))
                .build();
    }

    public RateSnapshot getRates(boolean forceRefresh) {
        Optional<RateCacheRow> cachedOpt = repository.findRateCache(RATE_KEY_DEFAULT);
        if (!forceRefresh && cachedOpt.isPresent()) {
            RateCacheRow cached = cachedOpt.get();
            if (isFresh(cached.fetchedAt())) {
                Map<String, Double> parsed = parseStoredRates(cached.ratesJson());
                if (!parsed.isEmpty()) {
                    return new RateSnapshot(cached.rateSource(), "exalted", cached.fetchedAt().toString(), true, parsed);
                }
            }
        }

        try {
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(properties.currencyRateUrl()))
                    .timeout(Duration.ofSeconds(15))
                    .header("Accept", "application/json")
                    .GET()
                    .build();
            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() >= 200 && resp.statusCode() < 300 && resp.body() != null) {
                Map<String, Double> parsed = parseSummaryJson(resp.body());
                if (!parsed.isEmpty()) {
                    Instant now = Instant.now();
                    String serialized = objectMapper.writeValueAsString(parsed);
                    repository.upsertRateCache(RATE_KEY_DEFAULT, "poecurrency.top", serialized, now);
                    if (forceRefresh) {
                        recalculateAllStoredTiers(parsed, now);
                    }
                    return new RateSnapshot("poecurrency.top", "exalted", now.toString(), false, parsed);
                }
            }
        } catch (Exception e) {
            log.warn("[poe2] 拉取 poecurrency.top 汇率失败: {}", e.getMessage());
        }

        if (cachedOpt.isPresent()) {
            RateCacheRow stale = cachedOpt.get();
            Map<String, Double> parsed = parseStoredRates(stale.ratesJson());
            if (!parsed.isEmpty()) {
                return new RateSnapshot(stale.rateSource() + " (stale)", "exalted", stale.fetchedAt().toString(), true, parsed);
            }
        }
        return new RateSnapshot("fallback-default", "exalted", Instant.now().toString(), true, defaultRates());
    }

    @Scheduled(cron = "${poe2.rate-refresh-cron:0 0/30 * * * ?}")
    public void scheduledRefreshAndRecalculate() {
        RateSnapshot snapshot = getRates(true);
        log.info("[poe2] 定时刷新通货汇率完成 source={} divine={}", snapshot.source(), snapshot.ratesToExalted().get("divine"));
    }

    public int recalculateAllStoredTiers(Map<String, Double> ratesToExalted, Instant now) {
        List<TierStateRow> rows = repository.findAllTierStates();
        int updated = 0;
        for (TierStateRow row : rows) {
            if (!row.loaded() || row.rawListingsJson() == null || row.rawListingsJson().isBlank()) {
                continue;
            }
            try {
                List<IngestListingItem> listings = objectMapper.readValue(
                        row.rawListingsJson(), new TypeReference<List<IngestListingItem>>() {});
                if (listings.isEmpty()) {
                    continue;
                }
                var calc = valuationService.evaluate(listings, ratesToExalted);
                repository.updateRecalculatedPrices(
                        row.tabletCode(),
                        row.modKey(),
                        row.tierKey(),
                        calc.sampleCount(),
                        calc.minExalted(),
                        calc.medianExalted(),
                        calc.minDivine(),
                        calc.medianDivine(),
                        now);
                updated++;
            } catch (Exception e) {
                log.warn("[poe2] 重算档位价格失败 tablet={} mod={} tier={}: {}",
                        row.tabletCode(), row.modKey(), row.tierKey(), e.getMessage());
            }
        }
        return updated;
    }

    private boolean isFresh(Instant fetchedAt) {
        if (fetchedAt == null) {
            return false;
        }
        return Instant.now().isBefore(fetchedAt.plus(Duration.ofMinutes(properties.rateCacheTtlMinutes())));
    }

    private Map<String, Double> parseStoredRates(String json) {
        if (json == null || json.isBlank()) {
            return Map.of();
        }
        try {
            Map<String, Double> map = objectMapper.readValue(json, new TypeReference<Map<String, Double>>() {});
            map.put("exalted", 1.0);
            return map;
        } catch (Exception e) {
            return Map.of();
        }
    }

    Map<String, Double> parseSummaryJson(String json) {
        Map<String, Double> rates = new LinkedHashMap<>(defaultRates());
        if (json == null || json.isBlank()) {
            return rates;
        }
        try {
            JsonNode root = objectMapper.readTree(json);
            JsonNode dataNode = root.has("data") ? root.get("data") : root;
            if (dataNode.isArray()) {
                for (JsonNode entry : dataNode) {
                    if (entry.has("items") && entry.get("items").isArray()) {
                        for (JsonNode sub : entry.get("items")) {
                            extractEntry(sub, rates);
                        }
                    } else {
                        extractEntry(entry, rates);
                    }
                }
            } else if (dataNode.isObject()) {
                dataNode.fields().forEachRemaining(e -> {
                    JsonNode val = e.getValue();
                    if (val.isObject()) {
                        extractEntry(val, rates);
                    } else if (val.isArray()) {
                        for (JsonNode sub : val) {
                            extractEntry(sub, rates);
                        }
                    }
                });
            }
        } catch (Exception e) {
            log.warn("[poe2] 解析通货汇率 JSON 失败: {}", e.getMessage());
        }
        rates.put("exalted", 1.0);
        return rates;
    }

    private void extractEntry(JsonNode entry, Map<String, Double> rates) {
        String name = textOf(entry, "item_name", "name", "currency");
        String engName = textOf(entry, "engname", "en_name");
        String unit = textOf(entry, "currency_unit", "unit");
        double price = numberOf(entry, "sell_avg", "buy_avg", "latest_sell1", "latest_buy1", "price");
        if (price <= 0 || name == null) {
            return;
        }

        String mappedKey = null;
        if ("神圣石".equals(name) || "Divine Orb".equalsIgnoreCase(engName)) {
            mappedKey = "divine";
        } else if ("混沌石".equals(name) || "Chaos Orb".equalsIgnoreCase(engName)) {
            mappedKey = "chaos";
        } else if ("富豪石".equals(name) || "Regal Orb".equalsIgnoreCase(engName)) {
            mappedKey = "regal";
        } else if ("瓦尔宝珠".equals(name) || "Vaal Orb".equalsIgnoreCase(engName)) {
            mappedKey = "vaal";
        } else if ("点金石".equals(name) || "Orb of Alchemy".equalsIgnoreCase(engName)) {
            mappedKey = "alchemy";
        } else if ("机会石".equals(name) || "Orb of Chance".equalsIgnoreCase(engName)) {
            mappedKey = "chance";
        } else if ("玻璃弹珠".equals(name) || "Glassblower's Bauble".equalsIgnoreCase(engName)) {
            mappedKey = "bauble";
        }

        if (mappedKey != null) {
            if ("d".equalsIgnoreCase(unit) && !"divine".equals(mappedKey)) {
                double divineRate = rates.getOrDefault("divine", 427.83);
                rates.put(mappedKey, round2(price * divineRate));
            } else {
                rates.put(mappedKey, round2(price));
            }
        }
    }

    private static String textOf(JsonNode node, String... keys) {
        for (String k : keys) {
            if (node.hasNonNull(k)) {
                String v = node.get(k).asText();
                if (!v.isBlank()) return v;
            }
        }
        return null;
    }

    private static double numberOf(JsonNode node, String... keys) {
        for (String k : keys) {
            if (node.hasNonNull(k) && node.get(k).isNumber()) {
                double v = node.get(k).asDouble();
                if (v > 0) return v;
            }
        }
        return 0.0;
    }

    private static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    private static Map<String, Double> defaultRates() {
        Map<String, Double> map = new LinkedHashMap<>();
        map.put("exalted", 1.0);
        map.put("divine", 120.0);
        map.put("chaos", 1.2);
        map.put("regal", 0.5);
        map.put("vaal", 1.5);
        map.put("alchemy", 0.8);
        return map;
    }
}
