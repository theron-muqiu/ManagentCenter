package com.muqiu.managentcenter.finance.vo;

import java.time.Instant;

/** 账户流水条目，仅包含有效交易。 */
public record AccountEntryView(
        /** 交易 ID。 */ String transactionId,
        /** 交易编号。 */ String transactionNo,
        /** 交易类型编码。 */ int type,
        /** 交易时间。 */ Instant occurredAt,
        /** 流水方向编码。 */ int direction,
        /** 流水金额。 */ String amount,
        /** 分类名称。 */ String categoryName,
        /** 账户名称。 */ String accountName,
        /** 备注。 */ String remark) {}
