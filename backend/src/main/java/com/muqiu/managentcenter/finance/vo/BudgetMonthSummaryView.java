package com.muqiu.managentcenter.finance.vo;

/** 历史月份预算概要。 */
public record BudgetMonthSummaryView(
        /** 预算月份。 */ String month,
        /** 总预算金额。 */ String totalAmount,
        /** 当月实际使用金额。 */ String usedAmount,
        /** 使用率百分比。 */ String usageRate,
        /** 0 正常、1 接近预算、2 超出预算。 */ int status) {}
