package com.muqiu.managentcenter.common.enums.imports;

/** 导入条目校验状态，固定整型编码不可重排。 */
public enum ImportValidationState {
    /** 可处理。 */ READY(0, "可处理"),
    /** 待补充。 */ NEEDS_INPUT(1, "待补充"),
    /** 已处理。 */ DUPLICATE(2, "已处理"),
    /** 无效。 */ INVALID(3, "无效");

    /** 固定持久化与接口编码。 */
    private final int code;
    /** 中文展示名。 */
    private final String label;

    ImportValidationState(int code, String label) {
        this.code = code;
        this.label = label;
    }

    /** 返回固定编码。 */
    public int code() { return code; }

    /** 返回展示名，不得用于存储或业务判断。 */
    public String label() { return label; }

    /** 按编码解析，未知编码一律拒绝。 */
    public static ImportValidationState of(int code) {
        for (ImportValidationState value : values()) if (value.code == code) return value;
        throw new IllegalArgumentException("unknown enum code");
    }
}
