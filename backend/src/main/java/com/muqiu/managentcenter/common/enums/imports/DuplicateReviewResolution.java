package com.muqiu.managentcenter.common.enums.imports;

/** 疑似重复核对结论，固定整型编码不可重排。 */
public enum DuplicateReviewResolution {
    /** 未核对。 */ UNREVIEWED(0, "未核对"),
    /** 核对为不同交易。 */ DISTINCT_CONFIRMED(1, "核对为不同交易");

    /** 固定持久化与接口编码。 */
    private final int code;
    /** 中文展示名。 */
    private final String label;

    DuplicateReviewResolution(int code, String label) {
        this.code = code;
        this.label = label;
    }

    /** 返回固定编码。 */
    public int code() { return code; }

    /** 返回展示名，不得用于存储或业务判断。 */
    public String label() { return label; }

    /** 按编码解析，未知编码一律拒绝。 */
    public static DuplicateReviewResolution of(int code) {
        for (DuplicateReviewResolution value : values()) if (value.code == code) return value;
        throw new IllegalArgumentException("unknown enum code");
    }
}
