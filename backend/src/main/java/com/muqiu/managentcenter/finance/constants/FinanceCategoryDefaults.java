package com.muqiu.managentcenter.finance.constants;

import java.util.List;

/** 系统预设分类清单，仅在账本首次创建时写入，之后不覆盖用户改名结果。 */
public final class FinanceCategoryDefaults {
    /** 预设分类定义，子分类仅支出分类使用。 */
    public record DefaultCategory(
            /** 一级分类名称。 */ String name,
            /** 二级分类名称，可为空。 */ List<String> children) {}

    /** 支出预设分类。 */
    public static final List<DefaultCategory> EXPENSE = List.of(
            new DefaultCategory("餐饮", List.of("早餐", "午餐", "晚餐", "零食饮料")),
            new DefaultCategory("交通", List.of("公共交通", "打车", "加油", "停车")),
            new DefaultCategory("购物", List.of("日用品", "服饰", "数码产品")),
            new DefaultCategory("住房", List.of("房租", "水电", "物业")),
            new DefaultCategory("娱乐", List.of("游戏", "电影", "旅游")),
            new DefaultCategory("其他", List.of()));

    /** 收入预设分类，均为一级分类。 */
    public static final List<DefaultCategory> INCOME = List.of(
            new DefaultCategory("工资", List.of()),
            new DefaultCategory("奖金", List.of()),
            new DefaultCategory("兼职", List.of()),
            new DefaultCategory("投资收益", List.of()),
            new DefaultCategory("经营收入", List.of()),
            new DefaultCategory("其他收入", List.of()));

    /** 仅静态清单，不允许实例化。 */
    private FinanceCategoryDefaults() {}
}
