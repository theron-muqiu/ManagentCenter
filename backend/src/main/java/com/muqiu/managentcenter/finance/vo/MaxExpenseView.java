package com.muqiu.managentcenter.finance.vo;

import java.time.Instant;

/** 年度最大单笔支出。 */
public record MaxExpenseView(
        /** 交易 ID。 */ String transactionId,
        /** 金额。 */ String amount,
        /** 交易时间。 */ Instant occurredAt,
        /** 分类名称。 */ String categoryName) {}
