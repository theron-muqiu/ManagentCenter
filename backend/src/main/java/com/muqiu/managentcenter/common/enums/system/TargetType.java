package com.muqiu.managentcenter.common.enums.system;

/** 操作目标类型，固定整型编码不可重排。 */
public enum TargetType {
    /** 用户。 */ USER(0, "用户"),
    /** 角色。 */ ROLE(1, "角色"),
    /** 导入批次。 */ IMPORT_BATCH(2, "导入批次");

    /** 固定持久化与接口编码。 */
    private final int code;
    /** 中文展示名。 */
    private final String label;

    TargetType(int code, String label) {
        this.code = code;
        this.label = label;
    }

    /** 返回固定编码。 */
    public int code() { return code; }

    /** 返回展示名，不得用于存储或业务判断。 */
    public String label() { return label; }

    /** 按编码解析，未知编码一律拒绝。 */
    public static TargetType of(int code) {
        for (TargetType value : values()) if (value.code == code) return value;
        throw new IllegalArgumentException("unknown enum code");
    }
}
