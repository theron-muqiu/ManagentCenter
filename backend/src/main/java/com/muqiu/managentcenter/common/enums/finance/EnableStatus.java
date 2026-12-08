package com.muqiu.managentcenter.common.enums.finance;

/** 启用状态，固定整型编码不可重排。 */
public enum EnableStatus {
    /** 停用。 */ DISABLED(0, "停用"),
    /** 启用。 */ ENABLED(1, "启用");

    /** 固定持久化与接口编码。 */
    private final int code;
    /** 中文展示名。 */
    private final String label;

    EnableStatus(int code, String label) {
        this.code = code;
        this.label = label;
    }

    /** 返回固定编码。 */
    public int code() { return code; }

    /** 返回展示名，不得用于存储或业务判断。 */
    public String label() { return label; }

    /** 按编码解析，未知编码一律拒绝。 */
    public static EnableStatus of(int code) {
        for (EnableStatus value : values()) if (value.code == code) return value;
        throw new IllegalArgumentException("unknown enum code");
    }
}
