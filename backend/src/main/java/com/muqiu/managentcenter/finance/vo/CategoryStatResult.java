package com.muqiu.managentcenter.finance.vo;

/** 分类统计结果。 */
public record CategoryStatResult(
        /** 统计月份。 */ String month,
        /** 统计方向，0 收入、1 支出。 */ int type,
        /** 该方向合计金额。 */ String total,
        /** 按金额降序的一级分类统计。 */ java.util.List<CategoryStatView> items) {}
