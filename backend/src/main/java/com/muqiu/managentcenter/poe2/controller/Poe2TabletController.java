package com.muqiu.managentcenter.poe2.controller;

import com.muqiu.managentcenter.common.ApiResponse;
import com.muqiu.managentcenter.poe2.dto.Poe2Dtos.RateSnapshot;
import com.muqiu.managentcenter.poe2.dto.Poe2Dtos.TabletMarketResponse;
import com.muqiu.managentcenter.poe2.service.Poe2CurrencyRateService;
import com.muqiu.managentcenter.poe2.service.Poe2TabletCatalogService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** PoE2 石板价格看板与通货汇率接口。 */
@RestController
@RequestMapping("/api/poe2")
public class Poe2TabletController {

    private static final Logger log = LoggerFactory.getLogger(Poe2TabletController.class);

    private final Poe2TabletCatalogService catalogService;
    private final Poe2CurrencyRateService rateService;

    public Poe2TabletController(Poe2TabletCatalogService catalogService, Poe2CurrencyRateService rateService) {
        this.catalogService = catalogService;
        this.rateService = rateService;
    }

    @GetMapping("/tablets/prices")
    public ApiResponse<TabletMarketResponse> tabletPrices(
            @RequestParam(value = "unit", defaultValue = "exalted") String unit,
            @RequestParam(value = "refreshCatalog", defaultValue = "false") boolean refreshCatalog) {
        log.info("[poe2] 查询石板价格看板 unit={} refreshCatalog={}", unit, refreshCatalog);
        return ApiResponse.success(catalogService.getMarketView(unit, refreshCatalog));
    }

    @GetMapping("/rates")
    public ApiResponse<RateSnapshot> rates() {
        log.info("[poe2] 查询当前通货汇率");
        return ApiResponse.success(rateService.getRates(false));
    }

    @PostMapping("/rates/refresh")
    public ApiResponse<RateSnapshot> refreshRates() {
        log.info("[poe2] 手动刷新通货汇率并重算石板价格");
        return ApiResponse.success(rateService.getRates(true));
    }
}
