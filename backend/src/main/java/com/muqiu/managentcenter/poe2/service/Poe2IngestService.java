package com.muqiu.managentcenter.poe2.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.muqiu.managentcenter.poe2.dto.Poe2Dtos.IngestCatalogResponse;
import com.muqiu.managentcenter.poe2.dto.Poe2Dtos.IngestListingItem;
import com.muqiu.managentcenter.poe2.dto.Poe2Dtos.IngestTierResultRequest;
import com.muqiu.managentcenter.poe2.dto.Poe2Dtos.IngestTierResultResponse;
import com.muqiu.managentcenter.poe2.dto.Poe2Dtos.IngestTierTask;
import com.muqiu.managentcenter.poe2.dto.Poe2Dtos.RateSnapshot;
import com.muqiu.managentcenter.poe2.dto.Poe2Dtos.RollTierView;
import com.muqiu.managentcenter.poe2.dto.Poe2Dtos.TabletEntryView;
import com.muqiu.managentcenter.poe2.dto.Poe2Dtos.TabletMarketResponse;
import com.muqiu.managentcenter.poe2.dto.Poe2Dtos.TabletModView;
import com.muqiu.managentcenter.poe2.repository.Poe2TabletRepository;
import com.muqiu.managentcenter.poe2.repository.Poe2TabletRepository.TierStateRow;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 本地客户端数据上报与目录分发服务。 */
@Service
public class Poe2IngestService {

    private static final Logger log = LoggerFactory.getLogger(Poe2IngestService.class);

    private final Poe2TabletRepository repository;
    private final Poe2TabletCatalogService catalogService;
    private final Poe2CurrencyRateService rateService;
    private final Poe2ValuationService valuationService;
    private final ObjectMapper objectMapper;

    public Poe2IngestService(
            Poe2TabletRepository repository,
            Poe2TabletCatalogService catalogService,
            Poe2CurrencyRateService rateService,
            Poe2ValuationService valuationService,
            ObjectMapper objectMapper) {
        this.repository = repository;
        this.catalogService = catalogService;
        this.rateService = rateService;
        this.valuationService = valuationService;
        this.objectMapper = objectMapper;
    }

    public IngestCatalogResponse getIngestCatalog() {
        TabletMarketResponse market = catalogService.getMarketView("exalted", false);
        List<IngestTierTask> tasks = new ArrayList<>();
        for (TabletEntryView tablet : market.tablets()) {
            appendModTasks(tasks, tablet, tablet.prefixes());
            appendModTasks(tasks, tablet, tablet.suffixes());
        }
        return new IngestCatalogResponse(market.catalogSource(), market.catalogUpdatedAt(), tasks);
    }

    private void appendModTasks(List<IngestTierTask> tasks, TabletEntryView tablet, List<TabletModView> mods) {
        if (mods == null) {
            return;
        }
        for (TabletModView mod : mods) {
            if (mod.rollTiers() == null) {
                continue;
            }
            for (RollTierView tier : mod.rollTiers()) {
                tasks.add(new IngestTierTask(
                        tablet.code(),
                        tablet.name(),
                        tablet.implicitStatId(),
                        tablet.defaultImplicitUsesMin(),
                        mod.modKey(),
                        mod.generationType(),
                        mod.name(),
                        mod.description(),
                        mod.officialStatId(),
                        tier.tierKey(),
                        tier.tierLabel(),
                        tier.rollMin(),
                        tier.rollMax()));
            }
        }
    }

    @Transactional
    public IngestTierResultResponse ingestTierResult(IngestTierResultRequest req) {
        Instant now = Instant.now();
        Instant loadedAt = parseInstantOrDefault(req.capturedAt(), now);
        List<IngestListingItem> listings = req.listings() != null ? req.listings() : List.of();
        boolean hasData = req.totalCount() > 0 && !listings.isEmpty();

        int sampleCount = 0;
        Double minExalted = null;
        Double medianExalted = null;
        Double minDivine = null;
        Double medianDivine = null;
        String rawJson = "[]";

        if (hasData) {
            RateSnapshot rates = rateService.getRates(false);
            var calc = valuationService.evaluate(listings, rates.ratesToExalted());
            sampleCount = calc.sampleCount();
            minExalted = calc.minExalted();
            medianExalted = calc.medianExalted();
            minDivine = calc.minDivine();
            medianDivine = calc.medianDivine();
            try {
                rawJson = objectMapper.writeValueAsString(listings);
            } catch (Exception e) {
                log.warn("[poe2] 序列化原始标价列表失败 tablet={} mod={} tier={}: {}",
                        req.tabletCode(), req.modKey(), req.tierKey(), e.getMessage());
            }
        }

        String genType = (req.generationType() == null || req.generationType().isBlank()) ? "PREFIX" : req.generationType().trim();
        String tierLabel = (req.tierLabel() == null || req.tierLabel().isBlank()) ? req.tierKey() : req.tierLabel().trim();

        repository.upsertTierState(new TierStateRow(
                req.tabletCode().trim(),
                req.modKey().trim(),
                genType,
                req.modName(),
                req.modDesc(),
                req.officialStatId(),
                req.tierKey().trim(),
                tierLabel,
                req.rollMin(),
                req.rollMax(),
                true,
                Math.max(0, req.totalCount()),
                sampleCount,
                rawJson,
                minExalted,
                medianExalted,
                minDivine,
                medianDivine,
                loadedAt,
                now));

        return new IngestTierResultResponse(
                req.tabletCode().trim(),
                req.modKey().trim(),
                req.tierKey().trim(),
                true,
                Math.max(0, req.totalCount()),
                sampleCount,
                minExalted,
                medianExalted,
                minDivine,
                medianDivine,
                loadedAt.toString());
    }

    private static Instant parseInstantOrDefault(String raw, Instant fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            return Instant.parse(raw.trim());
        } catch (Exception e) {
            return fallback;
        }
    }
}
