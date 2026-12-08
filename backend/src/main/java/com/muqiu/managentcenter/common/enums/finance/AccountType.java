package com.muqiu.managentcenter.common.enums.finance;

/** 账户类型，固定整型编码不可重排。 */
public enum AccountType {
    /** 现金。 */ CASH(0, "现金"),
    /** 银行卡。 */ BANK(1, "银行卡"),
    /** 电子钱包。 */ E_WALLET(2, "电子钱包"),
    /** 其他。 */ OTHER(3, "其他");

    /** 固定持久化与接口编码。 */
    private final int code;
    /** 中文展示名。 */
    private final String label;

    AccountType(int code, String label) {
        this.code = code;
        this.label = label;
    }

    /** 返回固定编码。 */
    public int code() { return code; }

    /** 返回展示名，不得用于存储或业务判断。 */
    public String label() { return label; }

    /** 按编码解析，未知编码一律拒绝。 */
    public static AccountType of(int code) {
        for (AccountType value : values()) if (value.code == code) return value;
        throw new IllegalArgumentException("unknown enum code");
    }
}
