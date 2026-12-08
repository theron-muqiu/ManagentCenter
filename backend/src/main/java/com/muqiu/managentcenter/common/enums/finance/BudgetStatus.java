package com.muqiu.managentcenter.common.enums.finance;

/** 预算使用状态，固定整型编码不可重排。 */
public enum BudgetStatus {
    /** 正常。 */ NORMAL(0, "正常"),
    /** 接近预算。 */ NEAR(1, "接近预算"),
    /** 超出预算。 */ EXCEEDED(2, "超出预算");

    /** 固定持久化与接口编码。 */
    private final int code;
    /** 中文展示名。 */
    private final String label;

    BudgetStatus(int code, String label) {
        this.code = code;
        this.label = label;
    }

    /** 返回固定编码。 */
    public int code() { return code; }

    /** 返回展示名，不得用于存储或业务判断。 */
    public String label() { return label; }

    /** 按编码解析，未知编码一律拒绝。 */
    public static BudgetStatus of(int code) {
        for (BudgetStatus value : values()) if (value.code == code) return value;
        throw new IllegalArgumentException("unknown enum code");
    }
}
