package com.muqiu.managentcenter.finance.enums;

/** 交易来源，首版只支持手动录入。 */
public enum TransactionSource {
    /** 手动录入。 */
    MANUAL(0);

    /** 固定持久化与接口编码。 */
    private final int code;

    /** 保存显式编码。 */
    TransactionSource(int code) { this.code = code; }

    /** 返回持久化与接口编码。 */
    public int code() { return code; }

    /** 按编码解析，未知编码视为参数错误。 */
    public static TransactionSource of(int code) {
        for (TransactionSource value : values()) if (value.code == code) return value;
        throw new IllegalArgumentException("unknown transaction source");
    }
}
