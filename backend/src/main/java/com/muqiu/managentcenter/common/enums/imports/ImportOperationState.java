package com.muqiu.managentcenter.common.enums.imports;

/** 导入操作状态，固定整型编码不可重排。 */
public enum ImportOperationState {
    /** 排队。 */ QUEUED(0, "排队"),
    /** 执行中。 */ RUNNING(1, "执行中"),
    /** 成功。 */ SUCCEEDED(2, "成功"),
    /** 部分成功。 */ PARTIAL(3, "部分成功"),
    /** 失败。 */ FAILED(4, "失败");

    /** 固定持久化与接口编码。 */
    private final int code;
    /** 中文展示名。 */
    private final String label;

    ImportOperationState(int code, String label) {
        this.code = code;
        this.label = label;
    }

    /** 返回固定编码。 */
    public int code() { return code; }

    /** 返回展示名，不得用于存储或业务判断。 */
    public String label() { return label; }

    /** 按编码解析，未知编码一律拒绝。 */
    public static ImportOperationState of(int code) {
        for (ImportOperationState value : values()) if (value.code == code) return value;
        throw new IllegalArgumentException("unknown enum code");
    }
}
