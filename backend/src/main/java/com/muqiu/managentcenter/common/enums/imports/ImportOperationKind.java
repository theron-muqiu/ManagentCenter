package com.muqiu.managentcenter.common.enums.imports;

/** 导入操作类型，固定整型编码不可重排。 */
public enum ImportOperationKind {
    /** 上传。 */ UPLOAD(0, "上传"),
    /** 确认入账。 */ CONFIRM(1, "确认入账");

    /** 固定持久化与接口编码。 */
    private final int code;
    /** 中文展示名。 */
    private final String label;

    ImportOperationKind(int code, String label) {
        this.code = code;
        this.label = label;
    }

    /** 返回固定编码。 */
    public int code() { return code; }

    /** 返回展示名，不得用于存储或业务判断。 */
    public String label() { return label; }

    /** 按编码解析，未知编码一律拒绝。 */
    public static ImportOperationKind of(int code) {
        for (ImportOperationKind value : values()) if (value.code == code) return value;
        throw new IllegalArgumentException("unknown enum code");
    }
}
