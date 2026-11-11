package com.muqiu.managentcenter.finance.enums;

/** 预算范围。 */
public enum BudgetScope {
    /** 月度总预算。 */
    TOTAL(0),
    /** 一级分类预算。 */
    CATEGORY(1);

    /** 固定持久化与接口编码。 */
    private final int code;

    /** 保存显式编码。 */
    BudgetScope(int code) { this.code = code; }

    /** 返回持久化与接口编码。 */
    public int code() { return code; }

    /** 按编码解析，未知编码视为参数错误。 */
    public static BudgetScope of(int code) {
        for (BudgetScope value : values()) if (value.code == code) return value;
        throw new IllegalArgumentException("unknown budget scope");
    }
}
