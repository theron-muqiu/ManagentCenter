package com.muqiu.managentcenter.finance.vo;

import java.util.List;

/** 统计面板统一聚合视图：走马灯钱包、多粒度折线、支出分类 TOP10 条形图与全类型饼图、高额 TOP10 记录。 */
public record StatsPanelView(
        /** 统计起始日期 YYYY-MM-DD。 */ String from,
        /** 统计结束日期 YYYY-MM-DD。 */ String to,
        /** 折线图粒度（DAY / WEEK / MONTH / YEAR）。 */ String granularity,
        /** 当前全部启用钱包实时总余额（净资产）。 */ String totalBalance,
        /** 所选区间总支出。 */ String periodExpense,
        /** 所选区间总收入。 */ String periodIncome,
        /** 所选区间净结余。 */ String periodNet,
        /** 多钱包走马灯数据。 */ List<WalletStat> wallets,
        /** 折线图时间桶序列。 */ List<TrendSeriesPoint> trend,
        /** 支出分类 TOP10 横向条形图数据。 */ List<CategoryShareStat> expenseTop10Categories,
        /** 支出分类全类型饼图数据。 */ List<CategoryShareStat> expenseCategoryPie,
        /** 消费最高 TOP10 记录列表。 */ List<TransactionView> top10Expenses) {

    /** 钱包走马灯单项数据。 */
    public record WalletStat(
            /** 钱包 ID。 */ String id,
            /** 钱包名称。 */ String name,
            /** 钱包类型编码。 */ int accountType,
            /** 图标标识。 */ String icon,
            /** 颜色标识。 */ String color,
            /** 实时余额（允许为负）。 */ String balance,
            /** 区间收入。 */ String periodIncome,
            /** 区间支出。 */ String periodExpense,
            /** 区间转入。 */ String periodTransferIn,
            /** 区间转出。 */ String periodTransferOut) {
    }

    /** 折线图单桶数据。 */
    public record TrendSeriesPoint(
            /** 桶标识（如 2026-12-01 / 2026-W49 / 2026-12 / 2026）。 */ String bucket,
            /** 展示标签。 */ String label,
            /** 支出。 */ String expense,
            /** 收入。 */ String income,
            /** 净结余。 */ String net) {
    }

    /** 支出分类分布单项数据。 */
    public record CategoryShareStat(
            /** 分类 ID。 */ String categoryId,
            /** 分类名称。 */ String categoryName,
            /** 父级分类名称（一级汇总或本身为一级时为 null）。 */ String parentCategoryName,
            /** 支出金额。 */ String amount,
            /** 占比（0~1，保留四位小数字符串）。 */ String ratio,
            /** 笔数。 */ long count) {
    }
}
