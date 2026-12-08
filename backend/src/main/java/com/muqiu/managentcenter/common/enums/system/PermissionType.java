package com.muqiu.managentcenter.common.enums.system;

/** 权限类型，固定整型编码不可重排。 */
public enum PermissionType {
    /** 菜单。 */ MENU(0, "菜单"),
    /** 页面。 */ PAGE(1, "页面"),
    /** 操作。 */ ACTION(2, "操作");

    /** 固定持久化与接口编码。 */
    private final int code;
    /** 中文展示名。 */
    private final String label;

    PermissionType(int code, String label) {
        this.code = code;
        this.label = label;
    }

    /** 返回固定编码。 */
    public int code() { return code; }

    /** 返回展示名，不得用于存储或业务判断。 */
    public String label() { return label; }

    /** 按编码解析，未知编码一律拒绝。 */
    public static PermissionType of(int code) {
        for (PermissionType value : values()) if (value.code == code) return value;
        throw new IllegalArgumentException("unknown enum code");
    }
}
