package com.muqiu.managentcenter.common.enums.imports;

/** 导入条目处理状态，固定整型编码不可重排。 */
public enum ImportProcessingState {
    /** 待处理。 */ PENDING(0, "待处理"),
    /** 已入账。 */ CREATED(1, "已入账"),
    /** 已关联。 */ LINKED(2, "已关联"),
    /** 已跳过。 */ SKIPPED(3, "已跳过"),
    /** 失败。 */ FAILED(4, "失败");

    /** 固定持久化与接口编码。 */
    private final int code;
    /** 中文展示名。 */
    private final String label;

    ImportProcessingState(int code, String label) {
        this.code = code;
        this.label = label;
    }

    /** 返回固定编码。 */
    public int code() { return code; }

    /** 返回展示名，不得用于存储或业务判断。 */
    public String label() { return label; }

    /** 按编码解析，未知编码一律拒绝。 */
    public static ImportProcessingState of(int code) {
        for (ImportProcessingState value : values()) if (value.code == code) return value;
        throw new IllegalArgumentException("unknown enum code");
    }
}
