package com.muqiu.managentcenter.common.enums.finance;

/** 流水方向，固定整型编码不可重排。 */
public enum EntryDirection {
    /** 流入。 */ IN(0, "流入"),
    /** 流出。 */ OUT(1, "流出");

    /** 固定持久化与接口编码。 */
    private final int code;
    /** 中文展示名。 */
    private final String label;

    EntryDirection(int code, String label) {
        this.code = code;
        this.label = label;
    }

    /** 返回固定编码。 */
    public int code() { return code; }

    /** 返回展示名，不得用于存储或业务判断。 */
    public String label() { return label; }

    /** 按编码解析，未知编码一律拒绝。 */
    public static EntryDirection of(int code) {
        for (EntryDirection value : values()) if (value.code == code) return value;
        throw new IllegalArgumentException("unknown enum code");
    }
}
