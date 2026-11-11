package com.muqiu.managentcenter.finance.enums;

/** 分类类型，收入与支出各自独立成体系。 */
public enum CategoryType {
    /** 收入分类。 */
    INCOME(0),
    /** 支出分类。 */
    EXPENSE(1);

    /** 固定持久化与接口编码。 */
    private final int code;

    /** 保存显式编码。 */
    CategoryType(int code) { this.code = code; }

    /** 返回持久化与接口编码。 */
    public int code() { return code; }

    /** 按编码解析，未知编码视为参数错误。 */
    public static CategoryType of(int code) {
        for (CategoryType value : values()) if (value.code == code) return value;
        throw new IllegalArgumentException("unknown category type");
    }
}
