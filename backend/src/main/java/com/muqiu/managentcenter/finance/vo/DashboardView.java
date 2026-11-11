package com.muqiu.managentcenter.finance.vo;

import java.util.List;

/** 财务总览，组合月度概览、资产、分类排行、预算与最近交易。 */
public record DashboardView(
        /** 统计月份。 */ String month,
        /** 月度收支概览。 */ MonthSummaryView summary,
        /** 全部账户当前余额之和。 */ String totalAssets,
        /** 账户余额与分布。 */ List<AccountView> accounts,
        /** 当月支出一级分类排行。 */ List<CategoryStatView> categoryRanking,
        /** 当月预算使用情况，未配置时 configured 为 false。 */ BudgetProgressView budget,
        /** 最近 10 笔有效交易。 */ List<TransactionView> recentTransactions) {}
