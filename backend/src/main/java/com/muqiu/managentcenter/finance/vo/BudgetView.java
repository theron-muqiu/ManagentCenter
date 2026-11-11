package com.muqiu.managentcenter.finance.vo;

import java.util.List;

/** 月度预算配置。 */
public record BudgetView(
        /** 预算月份。 */ String month,
        /** 该月是否已配置预算。 */ boolean configured,
        /** 总预算金额，未配置时为 null。 */ String totalAmount,
        /** 分类预算列表。 */ List<CategoryBudgetView> categoryBudgets,
        /** 分类预算合计是否超过总预算；仅保存结果返回。 */ Boolean overTotalBudget) {}
