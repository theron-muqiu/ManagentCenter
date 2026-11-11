package com.muqiu.managentcenter.finance.vo;

import java.time.Instant;

/** 回收站中的已删除交易。 */
public record RecycleBinItemView(
        /** 交易 ID。 */ String id,
        /** 交易编号。 */ String transactionNo,
        /** 交易类型编码。 */ int type,
        /** 金额。 */ String amount,
        /** 分类名称。 */ String categoryName,
        /** 主要账户名称。 */ String accountName,
        /** 交易时间。 */ Instant occurredAt,
        /** 删除时间。 */ Instant deletedAt,
        /** 距自动清除的剩余天数。 */ int remainingDays) {}
