package com.muqiu.managentcenter.finance.vo;

/** 趋势点位。 */
public record TrendPoint(
        /** 期间标识，如 2026-11、2026-11-10 或 2026-W45。 */ String period,
        /** 收入合计。 */ String income,
        /** 支出合计。 */ String expense,
        /** 退款合计。 */ String refund,
        /** 结余。 */ String balance) {}
