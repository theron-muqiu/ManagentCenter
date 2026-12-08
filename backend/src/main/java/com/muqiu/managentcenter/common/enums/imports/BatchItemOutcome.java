package com.muqiu.managentcenter.common.enums.imports;

/** 批量条目结果，固定整型编码不可重排。 */
public enum BatchItemOutcome {
    /** 成功。 */ SUCCEEDED(0, "成功"),
    /** 失败。 */ FAILED(1, "失败"),
    /** 尚未处理。 */ UNPROCESSED(2, "尚未处理");

    /** 固定持久化与接口编码。 */
    private final int code;
    /** 中文展示名。 */
    private final String label;

    BatchItemOutcome(int code, String label) {
        this.code = code;
        this.label = label;
    }

    /** 返回固定编码。 */
    public int code() { return code; }

    /** 返回展示名，不得用于存储或业务判断。 */
    public String label() { return label; }

    /** 按编码解析，未知编码一律拒绝。 */
    public static BatchItemOutcome of(int code) {
        for (BatchItemOutcome value : values()) if (value.code == code) return value;
        throw new IllegalArgumentException("unknown enum code");
    }
}
