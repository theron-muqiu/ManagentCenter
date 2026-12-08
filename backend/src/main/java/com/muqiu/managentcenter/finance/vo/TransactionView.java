package com.muqiu.managentcenter.finance.vo;

import java.time.Instant;

/** 交易对外视图，创建与修改结果附带负余额提示。 */
public record TransactionView(
        /** 交易 ID。 */ String id,
        /** 交易编号。 */ String transactionNo,
        /** 交易类型编码。 */ int type,
        /** 金额。 */ String amount,
        /** 分类 ID，转账与调整为 null。 */ String categoryId,
        /** 分类名称。 */ String categoryName,
        /** 一级分类 ID。 */ String parentCategoryId,
        /** 一级分类名称。 */ String parentCategoryName,
        /** 转出账户 ID。 */ String fromAccountId,
        /** 转出账户名称。 */ String fromAccountName,
        /** 转入账户 ID。 */ String toAccountId,
        /** 转入账户名称。 */ String toAccountName,
        /** 支付渠道 ID，转账与调整为 null。 */ String channelId,
        /** 支付渠道名称。 */ String channelName,
        /** 退款关联的原支出 ID。 */ String relatedTransactionId,
        /** 交易时间。 */ Instant occurredAt,
        /** 商户。 */ String merchant,
        /** 备注。 */ String remark,
        /** 交易来源编码。 */ int source,
        /** 并发修订号。 */ String version,
        /** 本次保存是否使账户余额为负，仅创建与修改返回。 */ Boolean negativeBalanceWarning) {}
