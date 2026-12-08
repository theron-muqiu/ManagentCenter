package com.muqiu.managentcenter.common.enums.finance;

/** 分类类型，固定整型编码不可重排。 */
public enum CategoryType {
    /** 收入分类。 */ INCOME(0, "收入分类"),
    /** 支出分类。 */ EXPENSE(1, "支出分类");

    /** 固定持久化与接口编码。 */
    private final int code;
    /** 中文展示名。 */
    private final String label;

    CategoryType(int code, String label) {
        this.code = code;
        this.label = label;
    }

    /** 返回固定编码。 */
    public int code() { return code; }

    /** 返回展示名，不得用于存储或业务判断。 */
    public String label() { return label; }

    /** 按编码解析，未知编码一律拒绝。 */
    public static CategoryType of(int code) {
        for (CategoryType value : values()) if (value.code == code) return value;
        throw new IllegalArgumentException("unknown enum code");
    }
}
