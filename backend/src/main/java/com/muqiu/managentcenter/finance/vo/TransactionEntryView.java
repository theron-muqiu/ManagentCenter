package com.muqiu.managentcenter.finance.vo;

/** 交易账户流水明细。 */
public record TransactionEntryView(
        /** 流水 ID。 */ String id,
        /** 账户 ID。 */ String accountId,
        /** 账户名称。 */ String accountName,
        /** 流水方向编码。 */ int direction,
        /** 流水金额。 */ String amount) {}
