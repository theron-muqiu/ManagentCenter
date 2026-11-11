package com.muqiu.managentcenter.finance.enums;

/** 账户调整方向。 */
public enum AdjustmentDirection {
    /** 增加余额。 */
    INCREASE(0),
    /** 减少余额。 */
    DECREASE(1);

    /** 固定持久化与接口编码。 */
    private final int code;

    /** 保存显式编码。 */
    AdjustmentDirection(int code) { this.code = code; }

    /** 返回持久化与接口编码。 */
    public int code() { return code; }

    /** 按编码解析，未知编码视为参数错误。 */
    public static AdjustmentDirection of(int code) {
        for (AdjustmentDirection value : values()) if (value.code == code) return value;
        throw new IllegalArgumentException("unknown adjustment direction");
    }
}
