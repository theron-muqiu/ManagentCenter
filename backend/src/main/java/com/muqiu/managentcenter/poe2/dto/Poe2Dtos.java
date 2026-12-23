package com.muqiu.managentcenter.poe2.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import java.util.List;
import java.util.Map;

/** PoE2 石板远程展示与数据中心 DTO。 */
public final class Poe2Dtos {

    private Poe2Dtos() {}

    /** 客户端上报的单条在售原始标价。 */
    public record IngestListingItem(
            String itemId,
            Double amount,
            String currency,
            Double rollValue,
            String sellerAccount,
            String listedAt) {}

    /** 客户端按词缀档位单次拉取上报请求。 */
    public record IngestTierResultRequest(
            @NotBlank String tabletCode,
            @NotBlank String modKey,
            String generationType,
            String modName,
            String modDesc,
            String officialStatId,
            @NotBlank String tierKey,
            String tierLabel,
            Double rollMin,
            Double rollMax,
            @Min(0) int totalCount,
            Boolean loaded,
            @Valid List<IngestListingItem> listings,
            String capturedAt) {}

    /** 上报处理结果。 */
    public record IngestTierResultResponse(
            String tabletCode,
            String modKey,
            String tierKey,
            boolean loaded,
            int totalCount,
            int sampleCount,
            Double minExalted,
            Double medianExalted,
            Double minDivine,
            Double medianDivine,
            String lastLoadedAt) {}

    /** 下发给本地客户端的单个档位采集任务定义。 */
    public record IngestTierTask(
            String tabletCode,
            String tabletName,
            String implicitStatId,
            int defaultImplicitUsesMin,
            String modKey,
            String generationType,
            String modName,
            String modDesc,
            String officialStatId,
            String tierKey,
            String tierLabel,
            Double rollMin,
            Double rollMax) {}

    /** 客户端拉取的目录响应。 */
    public record IngestCatalogResponse(
            String source,
            String updatedAt,
            List<IngestTierTask> tasks) {}

    /** 通货汇率快照（以 exalted=1.0 为基准）。 */
    public record RateSnapshot(
            String source,
            String baseUnit,
            String fetchedAt,
            boolean cached,
            Map<String, Double> ratesToExalted) {}

    /** 单个 Roll 档位价格与加载状态。 */
    public record RollTierView(
            String tierKey,
            String tierLabel,
            Double rollMin,
            Double rollMax,
            boolean loaded,
            int totalCount,
            int sampleCount,
            Double minExalted,
            Double medianExalted,
            Double minDivine,
            Double medianDivine,
            String lastLoadedAt) {}

    /** 单个词缀条目。 */
    public record TabletModView(
            String modKey,
            String name,
            String generationType,
            int level,
            double weight,
            String family,
            String description,
            String officialStatId,
            RollTierView lowestRollPrice,
            List<RollTierView> rollTiers) {}

    /** 高价值词缀排行项。 */
    public record TopValueModView(
            int rank,
            String modKey,
            String name,
            String generationType,
            String description,
            String officialStatId,
            RollTierView lowestRollPrice) {}

    /** 单类石板视图。 */
    public record TabletEntryView(
            String code,
            String name,
            String slug,
            String sourceUrl,
            String implicitStatId,
            String implicitDesc,
            int defaultImplicitUsesMin,
            List<TopValueModView> topValueMods,
            List<TabletModView> prefixes,
            List<TabletModView> suffixes) {}

    /** 看板全量响应。 */
    public record TabletMarketResponse(
            String catalogSource,
            String catalogUpdatedAt,
            String unit,
            RateSnapshot rates,
            List<TabletEntryView> tablets) {}
}
