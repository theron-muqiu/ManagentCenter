package com.muqiu.managentcenter.finance.enums;

/** 预算使用状态，按使用率阈值判定。 */
public enum BudgetStatus {
    /** 使用率小于 80%。 */
    NORMAL(0),
    /** 使用率 80% 至 99.99%。 */
    NEAR(1),
    /** 使用率达到 100%。 */
    EXCEEDED(2);

    /** 固定接口编码。 */
    private final int code;

    /** 保存显式编码。 */
    BudgetStatus(int code) { this.code = code; }

    /** 返回接口编码。 */
    public int code() { return code; }
}
