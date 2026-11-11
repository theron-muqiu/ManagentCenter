package com.muqiu.managentcenter.finance.enums;

/** 账户与分类的启用状态。 */
public enum EnableStatus {
    /** 停用，不可用于新增交易与预算。 */
    DISABLED(0),
    /** 启用。 */
    ENABLED(1);

    /** 固定持久化与接口编码。 */
    private final int code;

    /** 保存显式编码。 */
    EnableStatus(int code) { this.code = code; }

    /** 返回持久化与接口编码。 */
    public int code() { return code; }

    /** 按编码解析，未知编码视为参数错误。 */
    public static EnableStatus of(int code) {
        for (EnableStatus value : values()) if (value.code == code) return value;
        throw new IllegalArgumentException("unknown enable status");
    }
}
