package com.muqiu.managentcenter.finance.enums;

/** 账户类型，固定编码不可重排。 */
public enum AccountType {
    /** 现金。 */
    CASH(0),
    /** 储蓄卡、银行卡。 */
    BANK(1),
    /** 微信、支付宝等电子钱包。 */
    E_WALLET(2),
    /** 其他资产账户。 */
    OTHER(3);

    /** 固定持久化与接口编码。 */
    private final int code;

    /** 保存显式编码。 */
    AccountType(int code) { this.code = code; }

    /** 返回持久化与接口编码。 */
    public int code() { return code; }

    /** 按编码解析，未知编码视为参数错误。 */
    public static AccountType of(int code) {
        for (AccountType value : values()) if (value.code == code) return value;
        throw new IllegalArgumentException("unknown account type");
    }
}
