package com.muqiu.managentcenter.common.enums.finance;

/** 预算范围，固定整型编码不可重排。 */
public enum BudgetScope {
    /** 月度总预算。 */ TOTAL(0, "月度总预算"),
    /** 分类预算。 */ CATEGORY(1, "分类预算");

    /** 固定持久化与接口编码。 */
    private final int code;
    /** 中文展示名。 */
    private final String label;

    BudgetScope(int code, String label) {
        this.code = code;
        this.label = label;
    }

    /** 返回固定编码。 */
    public int code() { return code; }

    /** 返回展示名，不得用于存储或业务判断。 */
    public String label() { return label; }

    /** 按编码解析，未知编码一律拒绝。 */
    public static BudgetScope of(int code) {
        for (BudgetScope value : values()) if (value.code == code) return value;
        throw new IllegalArgumentException("unknown enum code");
    }
}
