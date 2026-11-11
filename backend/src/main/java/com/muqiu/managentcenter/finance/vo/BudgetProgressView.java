package com.muqiu.managentcenter.finance.vo;

import java.util.List;

/** 预算使用情况。 */
public record BudgetProgressView(
        /** 预算月份。 */ String month,
        /** 该月是否已配置预算。 */ boolean configured,
        /** 总预算进度，未配置时为 null。 */ BudgetProgressItem total,
        /** 分类预算进度。 */ List<BudgetProgressItem> categories) {}
