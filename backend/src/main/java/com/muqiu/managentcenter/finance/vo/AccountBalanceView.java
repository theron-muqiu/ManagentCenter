package com.muqiu.managentcenter.finance.vo;

/** 账户余额与构成。 */
public record AccountBalanceView(
        /** 账户 ID。 */ String accountId,
        /** 账户名称。 */ String accountName,
        /** 初始余额。 */ String openingBalance,
        /** 收入总额。 */ String income,
        /** 支出总额。 */ String expense,
        /** 退款到账总额。 */ String refund,
        /** 转入总额。 */ String transferIn,
        /** 转出总额。 */ String transferOut,
        /** 调整增加总额。 */ String adjustmentIn,
        /** 调整减少总额。 */ String adjustmentOut,
        /** 当前余额。 */ String currentBalance) {}
