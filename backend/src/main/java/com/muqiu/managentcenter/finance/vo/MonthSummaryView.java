package com.muqiu.managentcenter.finance.vo;

/** 月度收支汇总。 */
public record MonthSummaryView(
        /** 统计月份。 */ String month,
        /** 收入合计。 */ String income,
        /** 支出合计。 */ String expense,
        /** 退款合计。 */ String refund,
        /** 净支出 = 支出 − 退款。 */ String netExpense,
        /** 结余 = 收入 + 退款 − 支出。 */ String balance,
        /** 储蓄率百分比，收入为 0 时为 null。 */ String savingsRate,
        /** 当月有效交易笔数，含转账与调整。 */ long transactionCount) {}
