package com.muqiu.managentcenter.finance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.muqiu.managentcenter.common.ApiException;
import com.muqiu.managentcenter.common.ErrorCode;
import com.muqiu.managentcenter.common.enums.finance.EnableStatus;
import com.muqiu.managentcenter.finance.repository.FinanceReportRepository;
import com.muqiu.managentcenter.finance.service.BookContext;
import com.muqiu.managentcenter.finance.service.FinanceAccountService;
import com.muqiu.managentcenter.finance.service.FinanceBookService;
import com.muqiu.managentcenter.finance.service.FinanceCategoryService;
import com.muqiu.managentcenter.finance.service.FinanceReportService;
import com.muqiu.managentcenter.finance.service.FinanceTransactionService;
import com.muqiu.managentcenter.finance.vo.AccountView;
import com.muqiu.managentcenter.finance.vo.TransactionView;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class FinanceStatsPanelServiceTest {

    @Test
    void statsPanelAggregatesWalletsTrendPieTop10AndRejectsInvalidDates() {
        var bookService = mock(FinanceBookService.class);
        var reportRepo = mock(FinanceReportRepository.class);
        var accountService = mock(FinanceAccountService.class);
        var categoryService = mock(FinanceCategoryService.class);
        var txService = mock(FinanceTransactionService.class);

        var service = new FinanceReportService(bookService, reportRepo, accountService, categoryService, txService);
        var book = new BookContext(1L, "个人账本", "CNY", "Asia/Shanghai", ZoneId.of("Asia/Shanghai"));
        when(bookService.currentBook()).thenReturn(book);

        assertThatThrownBy(() -> service.statsPanel("2026-12-10", "2026-12-01", "DAY", "PARENT"))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).error())
                .isEqualTo(ErrorCode.INVALID_INPUT);

        when(accountService.list(EnableStatus.ENABLED.code())).thenReturn(List.of(
                new AccountView("1", "A银行卡", 1, "0.00", Instant.now(), "-150.00", "bank", "#2563EB", 10, null, 1, "0"),
                new AccountView("2", "微信钱包", 2, "500.00", Instant.now(), "500.00", "wechat", "#22C55E", 20, null, 1, "0")));
        when(reportRepo.accountTotals(eq(1L), any(), any())).thenReturn(List.of(
                new FinanceReportRepository.AccountTotal(1L, "A银行卡", 1, BigDecimal.ZERO, new BigDecimal("150.00"),
                        BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("200.00"), BigDecimal.ZERO, BigDecimal.ZERO)));
        when(reportRepo.dailyTotals(eq(1L), any(), any(), anyInt())).thenReturn(List.of(
                new FinanceReportRepository.DailyTotal("2026-12-01", new BigDecimal("1000.00"),
                        new BigDecimal("150.00"), BigDecimal.ZERO)));

        List<FinanceReportRepository.CategoryAgg> cats = new ArrayList<>();
        for (int i = 1; i <= 12; i++) {
            cats.add(new FinanceReportRepository.CategoryAgg(i, "分类" + i, null,
                    new BigDecimal(130 - i * 10), 1));
        }
        when(reportRepo.expenseCategoryAgg(eq(1L), any(), any(), eq(true))).thenReturn(cats);
        when(reportRepo.top10ExpenseIds(eq(1L), any(), any())).thenReturn(List.of(99L));
        when(txService.viewsByIds(1L, List.of(99L))).thenReturn(List.of(
                new TransactionView("99", "TX20261201000001", 1, "150.00", "1", "分类1", null, null,
                        "1", "A银行卡", null, null, "1", "微信", null, Instant.parse("2026-12-01T04:00:00Z"),
                        null, "午饭", 0, "0", null)));

        var panel = service.statsPanel("2026-12-01", "2026-12-03", "DAY", "PARENT");
        assertThat(panel.totalBalance()).isEqualTo("350.00");
        assertThat(panel.wallets()).hasSize(2);
        assertThat(panel.wallets().get(0).balance()).isEqualTo("-150.00");
        assertThat(panel.trend()).hasSize(3);
        assertThat(panel.trend().get(0).expense()).isEqualTo("150.00");
        assertThat(panel.trend().get(1).expense()).isEqualTo("0.00");
        assertThat(panel.expenseTop10Categories()).hasSize(10);
        assertThat(panel.expenseCategoryPie()).hasSize(12);
        assertThat(panel.top10Expenses()).hasSize(1);
    }
}
