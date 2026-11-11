package com.muqiu.managentcenter.finance.vo;

/** 单个预算的使用进度。 */
public record BudgetProgressItem(
        /** 预算范围，0 总预算、1 分类预算。 */ int scope,
        /** 分类 ID，总预算为 "0"。 */ String categoryId,
        /** 分类名称，总预算为 null。 */ String categoryName,
        /** 预算金额。 */ String budgetAmount,
        /** 实际使用金额 = 支出 − 退款。 */ String usedAmount,
        /** 使用率百分比，两位小数。 */ String usageRate,
        /** 0 正常、1 接近预算、2 超出预算。 */ int status) {}
