package com.muqiu.managentcenter.finance.controller;

import com.muqiu.managentcenter.common.ApiResponse;
import com.muqiu.managentcenter.finance.service.FinanceReportService;
import com.muqiu.managentcenter.finance.vo.AccountAnalysisView;
import com.muqiu.managentcenter.finance.vo.CategoryStatResult;
import com.muqiu.managentcenter.finance.vo.DashboardView;
import com.muqiu.managentcenter.finance.vo.MonthSummaryView;
import com.muqiu.managentcenter.finance.vo.StatsPanelView;
import com.muqiu.managentcenter.finance.vo.TrendView;
import com.muqiu.managentcenter.finance.vo.YearlyReportView;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 汇总、总览与分析报表接口。 */
@RestController
@RequestMapping("/api/finance")
public class FinanceReportController {
    /** 入口日志。 */ private static final Logger log = LoggerFactory.getLogger(FinanceReportController.class);
    /** 统计业务。 */ private final FinanceReportService service;
    /** 注入统计业务。 */ public FinanceReportController(FinanceReportService service) { this.service = service; }

    /** 月度收支汇总，筛选口径与交易列表一致。 */
    @GetMapping("/summary")
    public ApiResponse<MonthSummaryView> summary(
            @RequestParam(required = false) @Size(max = 7) String month,
            @RequestParam(required = false) @Size(max = 19) String categoryId,
            @RequestParam(required = false) @Size(max = 19) String accountId) {
        log.info("[记账] 月度汇总 month={}", month);
        return ApiResponse.success(service.summary(month, categoryId, accountId));
    }

    /** 财务总览。 */
    @GetMapping("/dashboard")
    public ApiResponse<DashboardView> dashboard(@RequestParam(required = false) @Size(max = 7) String month) {
        log.info("[记账] 财务总览 month={}", month);
        return ApiResponse.success(service.dashboard(month));
    }

    /** 收支趋势。 */
    @GetMapping("/reports/trend")
    public ApiResponse<TrendView> trend(@RequestParam @Size(max = 7) String from, @RequestParam @Size(max = 7) String to,
            @RequestParam(required = false) @Size(max = 8) String granularity) {
        log.info("[记账] 收支趋势 granularity={}", granularity);
        return ApiResponse.success(service.trend(from, to, granularity));
    }

    /** 分类统计。 */
    @GetMapping("/reports/categories")
    public ApiResponse<CategoryStatResult> categories(@RequestParam(required = false) @Size(max = 7) String month,
            @RequestParam(required = false) @Min(0) @Max(1) Integer type) {
        log.info("[记账] 分类统计 month={} type={}", month, type);
        return ApiResponse.success(service.categories(month, type));
    }

    /** 账户分析。 */
    @GetMapping("/reports/accounts")
    public ApiResponse<List<AccountAnalysisView>> accounts(@RequestParam(required = false) @Size(max = 7) String from,
            @RequestParam(required = false) @Size(max = 7) String to) {
        log.info("[记账] 账户分析");
        return ApiResponse.success(service.accounts(from, to));
    }

    /** 年度报告。 */
    @GetMapping("/reports/yearly")
    public ApiResponse<YearlyReportView> yearly(@RequestParam(required = false)
            @jakarta.validation.constraints.Min(2000) @jakarta.validation.constraints.Max(2999) Integer year) {
        log.info("[记账] 年度报告 year={}", year);
        return ApiResponse.success(service.yearly(year));
    }

    /** 统计面板统一聚合接口：钱包走马灯、多粒度折线、支出分类 TOP10 条形图与全类型饼图、高额 TOP10 记录。 */
    @GetMapping("/stats/panel")
    public ApiResponse<StatsPanelView> statsPanel(
            @RequestParam(required = false) @Size(max = 10) String from,
            @RequestParam(required = false) @Size(max = 10) String to,
            @RequestParam(required = false) @Size(max = 8) String granularity,
            @RequestParam(required = false) @Size(max = 8) String categoryLevel) {
        log.info("[记账] 统计面板 from={} to={} granularity={} categoryLevel={}",
                from, to, granularity, categoryLevel);
        return ApiResponse.success(service.statsPanel(from, to, granularity, categoryLevel));
    }
}
