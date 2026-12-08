package com.muqiu.managentcenter.common.enums.finance;

/** 交易类型，固定整型编码不可重排。 */
public enum TransactionType {
    /** 收入。 */ INCOME(0, "收入"),
    /** 支出。 */ EXPENSE(1, "支出"),
    /** 转账。 */ TRANSFER(2, "转账"),
    /** 退款。 */ REFUND(3, "退款"),
    /** 账户调整。 */ ADJUSTMENT(4, "账户调整");

    /** 固定持久化与接口编码。 */
    private final int code;
    /** 中文展示名。 */
    private final String label;

    TransactionType(int code, String label) {
        this.code = code;
        this.label = label;
    }

    /** 返回固定编码。 */
    public int code() { return code; }

    /** 返回展示名，不得用于存储或业务判断。 */
    public String label() { return label; }

    /** 按编码解析，未知编码一律拒绝。 */
    public static TransactionType of(int code) {
        for (TransactionType value : values()) if (value.code == code) return value;
        throw new IllegalArgumentException("unknown enum code");
    }
}
