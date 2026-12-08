package com.muqiu.managentcenter.common.enums.imports;

/** 导入条目决策，固定整型编码不可重排。 */
public enum ImportDecision {
    /** 新入账。 */ IMPORT(0, "新入账"),
    /** 关联已有记录。 */ LINK(1, "关联已有记录"),
    /** 跳过。 */ SKIP(2, "跳过");

    /** 固定持久化与接口编码。 */
    private final int code;
    /** 中文展示名。 */
    private final String label;

    ImportDecision(int code, String label) {
        this.code = code;
        this.label = label;
    }

    /** 返回固定编码。 */
    public int code() { return code; }

    /** 返回展示名，不得用于存储或业务判断。 */
    public String label() { return label; }

    /** 按编码解析，未知编码一律拒绝。 */
    public static ImportDecision of(int code) {
        for (ImportDecision value : values()) if (value.code == code) return value;
        throw new IllegalArgumentException("unknown enum code");
    }
}
