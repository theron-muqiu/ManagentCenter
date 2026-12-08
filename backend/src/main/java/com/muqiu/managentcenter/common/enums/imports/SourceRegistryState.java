package com.muqiu.managentcenter.common.enums.imports;

/** 来源登记状态，固定整型编码不可重排。 */
public enum SourceRegistryState {
    /** 有效。 */ ACTIVE(0, "有效"),
    /** 软删除。 */ SOFT_DELETED(1, "软删除"),
    /** 墓碑。 */ TOMBSTONE(2, "墓碑");

    /** 固定持久化与接口编码。 */
    private final int code;
    /** 中文展示名。 */
    private final String label;

    SourceRegistryState(int code, String label) {
        this.code = code;
        this.label = label;
    }

    /** 返回固定编码。 */
    public int code() { return code; }

    /** 返回展示名，不得用于存储或业务判断。 */
    public String label() { return label; }

    /** 按编码解析，未知编码一律拒绝。 */
    public static SourceRegistryState of(int code) {
        for (SourceRegistryState value : values()) if (value.code == code) return value;
        throw new IllegalArgumentException("unknown enum code");
    }
}
