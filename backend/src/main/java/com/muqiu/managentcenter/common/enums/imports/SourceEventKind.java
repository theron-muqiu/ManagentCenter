package com.muqiu.managentcenter.common.enums.imports;

/** 来源事件类型，固定整型编码不可重排。 */
public enum SourceEventKind {
    /** 未识别。 */ UNKNOWN(0, "未识别"),
    /** 支付。 */ PAYMENT(1, "支付"),
    /** 退款。 */ REFUND(2, "退款"),
    /** 转账。 */ TRANSFER(3, "转账");

    /** 固定持久化与接口编码。 */
    private final int code;
    /** 中文展示名。 */
    private final String label;

    SourceEventKind(int code, String label) {
        this.code = code;
        this.label = label;
    }

    /** 返回固定编码。 */
    public int code() { return code; }

    /** 返回展示名，不得用于存储或业务判断。 */
    public String label() { return label; }

    /** 按编码解析，未知编码一律拒绝。 */
    public static SourceEventKind of(int code) {
        for (SourceEventKind value : values()) if (value.code == code) return value;
        throw new IllegalArgumentException("unknown enum code");
    }
}
