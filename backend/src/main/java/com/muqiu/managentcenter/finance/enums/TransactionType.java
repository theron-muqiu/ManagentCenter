package com.muqiu.managentcenter.finance.enums;

/** 交易类型，固定编码不可重排。 */
public enum TransactionType {
    /** 资金进入账户。 */
    INCOME(0),
    /** 资金离开账户。 */
    EXPENSE(1),
    /** 账户之间转移资金。 */
    TRANSFER(2),
    /** 原支出产生退款。 */
    REFUND(3),
    /** 修正账户余额。 */
    ADJUSTMENT(4);

    /** 固定持久化与接口编码。 */
    private final int code;

    /** 保存显式编码。 */
    TransactionType(int code) { this.code = code; }

    /** 返回持久化与接口编码。 */
    public int code() { return code; }

    /** 按编码解析，未知编码视为参数错误。 */
    public static TransactionType of(int code) {
        for (TransactionType value : values()) if (value.code == code) return value;
        throw new IllegalArgumentException("unknown transaction type");
    }
}
