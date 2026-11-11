package com.muqiu.managentcenter.finance.vo;

import java.util.List;

/** 年度报告。 */
public record YearlyReportView(
        /** 统计年份。 */ int year,
        /** 全年收入合计。 */ String income,
        /** 全年支出合计。 */ String expense,
        /** 全年退款合计。 */ String refund,
        /** 全年结余。 */ String balance,
        /** 12 个月收支对比。 */ List<TrendPoint> months,
        /** 最大单笔支出，无支出时为 null。 */ MaxExpenseView maxExpense,
        /** 支出最高的月份，无支出时为 null。 */ String maxExpenseMonth,
        /** 全年支出一级分类排行。 */ List<CategoryStatView> categoryRanking) {}
