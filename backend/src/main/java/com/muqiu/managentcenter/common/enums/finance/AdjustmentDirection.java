package com.muqiu.managentcenter.common.enums.finance;

/** 调整方向，固定整型编码不可重排。 */
public enum AdjustmentDirection {
    /** 增加。 */ INCREASE(0, "增加"),
    /** 减少。 */ DECREASE(1, "减少");

    /** 固定持久化与接口编码。 */
    private final int code;
    /** 中文展示名。 */
    private final String label;

    AdjustmentDirection(int code, String label) {
        this.code = code;
        this.label = label;
    }

    /** 返回固定编码。 */
    public int code() { return code; }

    /** 返回展示名，不得用于存储或业务判断。 */
    public String label() { return label; }

    /** 按编码解析，未知编码一律拒绝。 */
    public static AdjustmentDirection of(int code) {
        for (AdjustmentDirection value : values()) if (value.code == code) return value;
        throw new IllegalArgumentException("unknown enum code");
    }
}
