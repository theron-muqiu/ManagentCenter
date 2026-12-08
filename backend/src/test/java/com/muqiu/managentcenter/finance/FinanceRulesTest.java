package com.muqiu.managentcenter.finance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.muqiu.managentcenter.common.ApiException;
import com.muqiu.managentcenter.common.ErrorCode;
import com.muqiu.managentcenter.common.enums.finance.AccountType;
import com.muqiu.managentcenter.common.enums.finance.BudgetStatus;
import com.muqiu.managentcenter.common.enums.finance.TransactionType;
import com.muqiu.managentcenter.finance.service.FinanceSupport;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;

/** 记账金额、时间与月份换算口径的离线契约测试，不依赖数据库。 */
class FinanceRulesTest {
    /** 账本时区。 */
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");

    /** 金额必须两位小数、大于 0 且不超过上限。 */
    @Test
    void validatesAmount() {
        assertThat(FinanceSupport.requireAmount("35").toPlainString()).isEqualTo("35.00");
        assertThat(FinanceSupport.requireAmount("999999.99").toPlainString()).isEqualTo("999999.99");
        assertThatThrownBy(() -> FinanceSupport.requireAmount("0")).isInstanceOf(ApiException.class)
                .extracting(error -> ((ApiException) error).error()).isEqualTo(ErrorCode.AMOUNT_INVALID);
        assertThatThrownBy(() -> FinanceSupport.requireAmount("-1")).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> FinanceSupport.requireAmount("1.001")).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> FinanceSupport.requireAmount("1000000.00")).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> FinanceSupport.requireAmount("abc")).isInstanceOf(ApiException.class);
    }

    /** 初始余额允许为 0 或负数，仅在超过绝对值上限时拒绝。 */
    @Test
    void validatesOpeningBalance() {
        assertThat(FinanceSupport.requireOpeningBalance("0").toPlainString()).isEqualTo("0.00");
        assertThat(FinanceSupport.requireOpeningBalance("-0.01").toPlainString()).isEqualTo("-0.01");
        assertThatThrownBy(() -> FinanceSupport.requireOpeningBalance("-100000000.00")).isInstanceOf(ApiException.class);
    }

    /** 金额输出固定两位小数，空值按 0 输出。 */
    @Test
    void formatsMoney() {
        assertThat(FinanceSupport.money(new BigDecimal("1.5"))).isEqualTo("1.50");
        assertThat(FinanceSupport.money(null)).isEqualTo("0.00");
    }

    /** 月份在账本时区换算为左闭右开的 UTC 区间。 */
    @Test
    void convertsMonthRange() {
        FinanceSupport.MonthRange range = FinanceSupport.monthRange(YearMonth.of(2026, 11), ZONE);
        assertThat(range.from()).isEqualTo(LocalDateTime.of(2026, 10, 31, 16, 0));
        assertThat(range.toExclusive()).isEqualTo(LocalDateTime.of(2026, 11, 30, 16, 0));
    }

    /** ISO 8601 允许 Z 与显式偏移，统一换算为 UTC。 */
    @Test
    void parsesInstant() {
        assertThat(FinanceSupport.toUtc(FinanceSupport.requireInstant("2026-11-10T04:30:00.000Z")))
                .isEqualTo(LocalDateTime.of(2026, 11, 10, 4, 30));
        assertThat(FinanceSupport.toUtc(FinanceSupport.requireInstant("2026-11-10T12:30:00+08:00")))
                .isEqualTo(LocalDateTime.of(2026, 11, 10, 4, 30));
        assertThatThrownBy(() -> FinanceSupport.requireInstant("2026-11-10 12:30:00")).isInstanceOf(ApiException.class);
        assertThat(FinanceSupport.toInstant(LocalDateTime.of(2026, 11, 10, 4, 30)))
                .isEqualTo(Instant.parse("2026-11-10T04:30:00Z"));
    }

    /** 预算状态阈值：80 以下正常、80 至不足 100 接近、100 及以上超出。 */
    @Test
    void judgesBudgetStatus() {
        assertThat(FinanceSupport.budgetStatus(new BigDecimal("79.99"))).isEqualTo(BudgetStatus.NORMAL.code());
        assertThat(FinanceSupport.budgetStatus(new BigDecimal("80.00"))).isEqualTo(BudgetStatus.NEAR.code());
        assertThat(FinanceSupport.budgetStatus(new BigDecimal("99.99"))).isEqualTo(BudgetStatus.NEAR.code());
        assertThat(FinanceSupport.budgetStatus(new BigDecimal("100.00"))).isEqualTo(BudgetStatus.EXCEEDED.code());
        assertThat(FinanceSupport.usageRate(new BigDecimal("1600.00"), new BigDecimal("2000.00")).toPlainString())
                .isEqualTo("80.00");
        assertThat(FinanceSupport.usageRate(new BigDecimal("100.00"), BigDecimal.ZERO)).isNull();
    }

    /** 文本长度按 Unicode 码点计数，空文本归一为 null。 */
    @Test
    void trimsText() {
        assertThat(FinanceSupport.optionalText("  ", 10)).isNull();
        assertThat(FinanceSupport.optionalText(" 午餐 ", 10)).isEqualTo("午餐");
        assertThatThrownBy(() -> FinanceSupport.optionalText("好好好", 2)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> FinanceSupport.requireName("   ", 10)).isInstanceOf(ApiException.class);
    }

    /** 固定枚举编码不可重排。 */
    @Test
    void keepsStableCodes() {
        assertThat(TransactionType.INCOME.code()).isZero();
        assertThat(TransactionType.EXPENSE.code()).isEqualTo(1);
        assertThat(TransactionType.TRANSFER.code()).isEqualTo(2);
        assertThat(TransactionType.REFUND.code()).isEqualTo(3);
        assertThat(TransactionType.ADJUSTMENT.code()).isEqualTo(4);
        assertThat(AccountType.BANK.code()).isEqualTo(1);
        assertThat(TransactionType.of(3)).isEqualTo(TransactionType.REFUND);
        assertThatThrownBy(() -> TransactionType.of(9)).isInstanceOf(IllegalArgumentException.class);
    }
}

