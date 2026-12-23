package com.muqiu.managentcenter.poe2.controller;

import com.muqiu.managentcenter.common.ApiResponse;
import com.muqiu.managentcenter.poe2.dto.Poe2Dtos.RollTierView;
import com.muqiu.managentcenter.poe2.dto.Poe2Dtos.TabletEntryView;
import com.muqiu.managentcenter.poe2.dto.Poe2Dtos.TabletMarketResponse;
import com.muqiu.managentcenter.poe2.dto.Poe2Dtos.TabletModView;
import com.muqiu.managentcenter.poe2.service.Poe2TabletCatalogService;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 独立公开前台 /public/ 使用的只读石板价格查询接口。 */
@RestController
@RequestMapping("/api/base/tablets")
public class Poe2PublicController {

    private static final Logger log = LoggerFactory.getLogger(Poe2PublicController.class);

    private final Poe2TabletCatalogService catalogService;

    public Poe2PublicController(Poe2TabletCatalogService catalogService) {
        this.catalogService = catalogService;
    }

    public record PublicRollTierPrice(
            String tierKey,
            String tierLabel,
            Double rollMin,
            Double rollMax,
            int sampleCount,
            Double minExalted,
            Double minChaos,
            Double minDivine,
            Double medianExalted,
            Double medianChaos,
            Double medianDivine,
            String updatedAt) {}

    public record PublicTabletModEntry(
            String modKey,
            String name,
            String generationType,
            int level,
            double weight,
            String family,
            String description,
            String officialStatId,
            PublicRollTierPrice lowestRollPrice,
            List<PublicRollTierPrice> rollTiers) {}

    public record PublicTabletEntry(
            String code,
            String name,
            String slug,
            String sourceUrl,
            String implicitStatId,
            String implicitDesc,
            int defaultImplicitUsesMin,
            List<PublicTabletModEntry> prefixes,
            List<PublicTabletModEntry> suffixes) {}

    public record PublicTabletCatalog(
            String source,
            String updatedAt,
            boolean fromCache,
            List<PublicTabletEntry> tablets) {}

    @GetMapping("/mods")
    public ApiResponse<PublicTabletCatalog> publicMods() {
        log.info("[poe2] 公开查询石板词缀目录");
        TabletMarketResponse market = catalogService.getMarketView("exalted", false);
        Double chaosRate = market.rates() != null && market.rates().ratesToExalted() != null
                ? market.rates().ratesToExalted().get("chaos")
                : null;
        List<PublicTabletEntry> tablets = market.tablets().stream()
                .map(t -> toPublicTablet(t, chaosRate))
                .toList();
        return ApiResponse.success(new PublicTabletCatalog(
                market.catalogSource(),
                market.catalogUpdatedAt(),
                true,
                tablets));
    }

    private PublicTabletEntry toPublicTablet(TabletEntryView tablet, Double chaosRate) {
        return new PublicTabletEntry(
                tablet.code(),
                tablet.name(),
                tablet.slug(),
                tablet.sourceUrl(),
                tablet.implicitStatId(),
                tablet.implicitDesc(),
                tablet.defaultImplicitUsesMin(),
                tablet.prefixes().stream().map(m -> toPublicMod(m, chaosRate)).toList(),
                tablet.suffixes().stream().map(m -> toPublicMod(m, chaosRate)).toList());
    }

    private PublicTabletModEntry toPublicMod(TabletModView mod, Double chaosRate) {
        return new PublicTabletModEntry(
                mod.modKey(),
                mod.name(),
                mod.generationType(),
                mod.level(),
                mod.weight(),
                mod.family(),
                mod.description(),
                mod.officialStatId(),
                toPublicTier(mod.lowestRollPrice(), chaosRate),
                mod.rollTiers().stream().map(t -> toPublicTier(t, chaosRate)).toList());
    }

    private PublicRollTierPrice toPublicTier(RollTierView tier, Double chaosRate) {
        if (tier == null) {
            return null;
        }
        return new PublicRollTierPrice(
                tier.tierKey(),
                tier.tierLabel(),
                tier.rollMin(),
                tier.rollMax(),
                tier.sampleCount(),
                tier.minExalted(),
                toChaos(tier.minExalted(), chaosRate),
                tier.minDivine(),
                tier.medianExalted(),
                toChaos(tier.medianExalted(), chaosRate),
                tier.medianDivine(),
                tier.lastLoadedAt());
    }

    private Double toChaos(Double exalted, Double chaosRate) {
        if (exalted == null || chaosRate == null || chaosRate <= 0) {
            return null;
        }
        return Math.round((exalted / chaosRate) * 100.0) / 100.0;
    }
}
