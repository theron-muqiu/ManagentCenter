package com.muqiu.managentcenter.common.enums.finance;

/** 交易来源，固定整型编码不可重排。 */
public enum TransactionSource {
    /** 手工录入。 */ MANUAL(0, "手工录入"),
    /** 微信。 */ WECHAT(1, "微信"),
    /** 支付宝。 */ ALIPAY(2, "支付宝"),
    /** 邮储银行。 */ PSBC(3, "邮储银行"),
    /** 中信信用卡。 */ CITIC_CREDIT(4, "中信信用卡");

    /** 固定持久化与接口编码。 */
    private final int code;
    /** 中文展示名。 */
    private final String label;

    TransactionSource(int code, String label) {
        this.code = code;
        this.label = label;
    }

    /** 返回固定编码。 */
    public int code() { return code; }

    /** 返回展示名，不得用于存储或业务判断。 */
    public String label() { return label; }

    /** 按编码解析，未知编码一律拒绝。 */
    public static TransactionSource of(int code) {
        for (TransactionSource value : values()) if (value.code == code) return value;
        throw new IllegalArgumentException("unknown enum code");
    }
}
