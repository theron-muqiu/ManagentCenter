package com.muqiu.managentcenter.finance.service;

import com.muqiu.managentcenter.finance.vo.MonthSummaryView;
import com.muqiu.managentcenter.finance.vo.TrendPoint;
import com.muqiu.managentcenter.finance.vo.TrendView;

import java.nio.charset.StandardCharsets;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 汇总导出业务，只输出汇总数据，不提供交易明细导出。 */
@Service
public class FinanceExportService {
    /** 业务节点日志。 */
    private static final Logger log = LoggerFactory.getLogger(FinanceExportService.class);
    /** UTF-8 BOM，便于表格软件识别中文。 */
    private static final String BOM = "\uFEFF";
    /** 换行符。 */
    private static final String CRLF = "\r\n";
    /** 统计业务，导出复用同一聚合口径。 */
    private final FinanceReportService reportService;

    /** 注入统计业务。 */
    public FinanceExportService(FinanceReportService reportService) { this.reportService = reportService; }

    /** 月度财务汇总 CSV。 */
    @Transactional
    public byte[] monthlySummaryCsv(String monthRaw) {
        YearMonth month = FinanceSupport.requireMonth(monthRaw);
        MonthSummaryView summary = reportService.summary(month.toString(), null, null);
        StringBuilder content = new StringBuilder(BOM);
        content.append("月份,收入合计,支出合计,退款合计,净支出,结余,储蓄率").append(CRLF);
        content.append(summary.month()).append(',').append(summary.income()).append(',').append(summary.expense())
                .append(',').append(summary.refund()).append(',').append(summary.netExpense()).append(',')
                .append(summary.balance()).append(',')
                .append(summary.savingsRate() == null ? "" : summary.savingsRate() + "%").append(CRLF);
        log.info("[记账] 导出月度汇总 month={}", month);
        return content.toString().getBytes(StandardCharsets.UTF_8);
    }

    /** 按月收支趋势 CSV。 */
    @Transactional
    public byte[] monthlyTrendCsv(String fromRaw, String toRaw) {
        YearMonth from = FinanceSupport.requireMonth(fromRaw);
        YearMonth to = FinanceSupport.requireMonth(toRaw);
        TrendView trend = reportService.trend(from.toString(), to.toString(), "MONTH");
        StringBuilder content = new StringBuilder(BOM);
        content.append("月份,收入合计,支出合计,退款合计,净支出,结余").append(CRLF);
        for (TrendPoint point : trend.points()) {
            String netExpense = new java.math.BigDecimal(point.expense())
                    .subtract(new java.math.BigDecimal(point.refund())).toPlainString();
            content.append(point.period()).append(',').append(point.income()).append(',').append(point.expense())
                    .append(',').append(point.refund()).append(',').append(netExpense).append(',')
                    .append(point.balance()).append(CRLF);
        }
        log.info("[记账] 导出按月趋势 monthCount={}", ChronoUnit.MONTHS.between(from, to) + 1);
        return content.toString().getBytes(StandardCharsets.UTF_8);
    }
}
