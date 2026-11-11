package com.muqiu.managentcenter.finance.vo;

/** 分类预算配置项。 */
public record CategoryBudgetView(
        /** 一级支出分类 ID。 */ String categoryId,
        /** 分类名称。 */ String categoryName,
        /** 预算金额。 */ String amount) {}
