package com.muqiu.managentcenter.finance.vo;

/** 一级分类统计行。 */
public record CategoryStatView(
        /** 一级分类 ID。 */ String categoryId,
        /** 一级分类名称。 */ String categoryName,
        /** 合计金额。 */ String amount,
        /** 占比百分比，两位小数。 */ String ratio) {}
