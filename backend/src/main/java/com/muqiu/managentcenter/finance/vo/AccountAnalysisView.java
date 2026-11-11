package com.muqiu.managentcenter.finance.vo;

/** 账户区间分析。 */
public record AccountAnalysisView(
        /** 账户 ID。 */ String accountId,
        /** 账户名称。 */ String accountName,
        /** 账户类型编码。 */ int accountType,
        /** 当前余额。 */ String currentBalance,
        /** 区间收入合计。 */ String income,
        /** 区间支出合计。 */ String expense,
        /** 区间退款合计。 */ String refund,
        /** 区间转入合计。 */ String transferIn,
        /** 区间转出合计。 */ String transferOut,
        /** 区间调整增加合计。 */ String adjustmentIn,
        /** 区间调整减少合计。 */ String adjustmentOut) {}
