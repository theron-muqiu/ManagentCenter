package com.muqiu.managentcenter.finance.enums;

/** 账户流水方向。 */
public enum EntryDirection {
    /** 资金流入账户。 */
    IN(0),
    /** 资金流出账户。 */
    OUT(1);

    /** 固定持久化编码。 */
    private final int code;

    /** 保存显式编码。 */
    EntryDirection(int code) { this.code = code; }

    /** 返回持久化编码。 */
    public int code() { return code; }

    /** 按编码解析，未知编码视为数据异常。 */
    public static EntryDirection of(int code) {
        for (EntryDirection value : values()) if (value.code == code) return value;
        throw new IllegalArgumentException("unknown entry direction");
    }
}
