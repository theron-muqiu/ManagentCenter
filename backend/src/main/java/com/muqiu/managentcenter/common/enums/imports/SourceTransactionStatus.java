package com.muqiu.managentcenter.common.enums.imports;

/** 来源交易状态，固定整型编码不可重排。 */
public enum SourceTransactionStatus {
    /** 未识别。 */ UNKNOWN(0, "未识别"),
    /** 成功。 */ SUCCEEDED(1, "成功"),
    /** 已退款。 */ REFUNDED(2, "已退款"),
    /** 已关闭。 */ CLOSED(3, "已关闭"),
    /** 失败。 */ FAILED(4, "失败"),
    /** 待确认。 */ PENDING(5, "待确认"),
    /** 部分退款。 */ PARTIALLY_REFUNDED(6, "部分退款");

    /** 固定持久化与接口编码。 */
    private final int code;
    /** 中文展示名。 */
    private final String label;

    SourceTransactionStatus(int code, String label) {
        this.code = code;
        this.label = label;
    }

    /** 返回固定编码。 */
    public int code() { return code; }

    /** 返回展示名，不得用于存储或业务判断。 */
    public String label() { return label; }

    /** 按编码解析，未知编码一律拒绝。 */
    public static SourceTransactionStatus of(int code) {
        for (SourceTransactionStatus value : values()) if (value.code == code) return value;
        throw new IllegalArgumentException("unknown enum code");
    }
}
