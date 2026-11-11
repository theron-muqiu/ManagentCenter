package com.muqiu.managentcenter.finance.controller;

import com.muqiu.managentcenter.finance.service.FinanceExportService;

import jakarta.validation.constraints.Size;
import java.nio.charset.StandardCharsets;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 汇总导出接口，成功导出由审计过滤器写入操作记录留痕。 */
@RestController
@RequestMapping("/api/finance/exports")
public class FinanceExportController {
    /** 入口日志。 */ private static final Logger log = LoggerFactory.getLogger(FinanceExportController.class);
    /** 导出业务。 */ private final FinanceExportService service;
    /** 注入导出业务。 */ public FinanceExportController(FinanceExportService service) { this.service = service; }

    /** 导出月度财务汇总。 */
    @GetMapping("/monthly-summary")
    public ResponseEntity<byte[]> monthlySummary(@RequestParam @Size(max = 7) String month) {
        log.info("[记账] 导出月度汇总 month={}", month);
        return csv(service.monthlySummaryCsv(month), "finance-monthly-summary-" + month + ".csv");
    }

    /** 导出按月收支趋势。 */
    @GetMapping("/monthly-trend")
    public ResponseEntity<byte[]> monthlyTrend(@RequestParam @Size(max = 7) String from,
            @RequestParam @Size(max = 7) String to) {
        log.info("[记账] 导出按月趋势 from={} to={}", from, to);
        return csv(service.monthlyTrendCsv(from, to), "finance-monthly-trend-" + from + "-" + to + ".csv");
    }

    /** 装配 CSV 响应头。 */
    private ResponseEntity<byte[]> csv(byte[] content, String fileName) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(new MediaType("text", "csv", StandardCharsets.UTF_8));
        headers.setContentDisposition(ContentDisposition.attachment().filename(fileName, StandardCharsets.UTF_8).build());
        return ResponseEntity.ok().headers(headers).body(content);
    }
}
