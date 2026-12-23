package com.muqiu.managentcenter.poe2.controller;

import com.muqiu.managentcenter.common.ApiResponse;
import com.muqiu.managentcenter.poe2.dto.Poe2Dtos.IngestCatalogResponse;
import com.muqiu.managentcenter.poe2.dto.Poe2Dtos.IngestTierResultRequest;
import com.muqiu.managentcenter.poe2.dto.Poe2Dtos.IngestTierResultResponse;
import com.muqiu.managentcenter.poe2.service.Poe2IngestService;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 本地客户端数据上报与目录拉取接口（由 X-Ingest-Token 鉴权）。 */
@RestController
@RequestMapping("/api/poe2/ingest")
public class Poe2IngestController {

    private static final Logger log = LoggerFactory.getLogger(Poe2IngestController.class);

    private final Poe2IngestService ingestService;

    public Poe2IngestController(Poe2IngestService ingestService) {
        this.ingestService = ingestService;
    }

    @GetMapping("/catalog")
    public ApiResponse<IngestCatalogResponse> catalog() {
        log.info("[poe2] 客户端拉取石板档位目录");
        return ApiResponse.success(ingestService.getIngestCatalog());
    }

    @PostMapping("/tier-result")
    public ApiResponse<IngestTierResultResponse> ingestTierResult(@Valid @RequestBody IngestTierResultRequest request) {
        log.info("[poe2] 接收档位价格上报 tabletCode={} modKey={} tierKey={} totalCount={}",
                request.tabletCode(), request.modKey(), request.tierKey(), request.totalCount());
        return ApiResponse.success(ingestService.ingestTierResult(request));
    }
}
