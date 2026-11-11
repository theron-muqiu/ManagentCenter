package com.muqiu.managentcenter.finance.controller;

import com.muqiu.managentcenter.common.ApiResponse;
import com.muqiu.managentcenter.common.PageData;
import com.muqiu.managentcenter.finance.dto.SaveBudgetRequest;
import com.muqiu.managentcenter.finance.service.FinanceBudgetService;
import com.muqiu.managentcenter.finance.vo.BudgetMonthSummaryView;
import com.muqiu.managentcenter.finance.vo.BudgetProgressView;
import com.muqiu.managentcenter.finance.vo.BudgetView;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 月度预算接口。 */
@RestController
@RequestMapping("/api/finance/budgets")
public class FinanceBudgetController {
    /** 入口日志。 */ private static final Logger log = LoggerFactory.getLogger(FinanceBudgetController.class);
    /** 预算业务。 */ private final FinanceBudgetService service;
    /** 注入预算业务。 */ public FinanceBudgetController(FinanceBudgetService service) { this.service = service; }

    /** 分页查询历史预算。 */
    @GetMapping
    public ApiResponse<PageData<BudgetMonthSummaryView>> history(@RequestParam(defaultValue = "1") @Min(1) int page,
            @RequestParam(defaultValue = "12") @Min(1) @Max(100) int size) {
        log.info("[记账] 查询历史预算 page={} size={}", page, size);
        return ApiResponse.success(service.history(page, size));
    }

    /** 查询指定月份预算配置。 */
    @GetMapping("/{month}")
    public ApiResponse<BudgetView> view(@PathVariable @Pattern(regexp = "[0-9]{4}-(0[1-9]|1[0-2])") String month) {
        log.info("[记账] 查询预算 month={}", month);
        return ApiResponse.success(service.view(month));
    }

    /** 整月保存预算配置。 */
    @PutMapping("/{month}")
    public ApiResponse<BudgetView> save(@PathVariable @Pattern(regexp = "[0-9]{4}-(0[1-9]|1[0-2])") String month,
            @Valid @RequestBody SaveBudgetRequest request) {
        log.info("[记账] 保存预算 month={} categoryCount={}", month,
                request.categoryBudgets() == null ? 0 : request.categoryBudgets().size());
        return ApiResponse.success(service.save(month, request));
    }

    /** 查询预算使用进度。 */
    @GetMapping("/{month}/progress")
    public ApiResponse<BudgetProgressView> progress(@PathVariable @Pattern(regexp = "[0-9]{4}-(0[1-9]|1[0-2])") String month) {
        log.info("[记账] 查询预算进度 month={}", month);
        return ApiResponse.success(service.progress(month));
    }
}
