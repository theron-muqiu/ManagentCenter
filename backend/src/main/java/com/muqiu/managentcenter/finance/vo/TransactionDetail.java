package com.muqiu.managentcenter.finance.vo;

import java.time.Instant;
import java.util.List;

/** 交易详情，含账户流水与原支出可退金额。 */
public record TransactionDetail(
        /** 交易 ID。 */ String id,
        /** 交易编号。 */ String transactionNo,
        /** 交易类型编码。 */ int type,
        /** 金额。 */ String amount,
        /** 分类 ID。 */ String categoryId,
        /** 分类名称。 */ String categoryName,
        /** 一级分类 ID。 */ String parentCategoryId,
        /** 一级分类名称。 */ String parentCategoryName,
        /** 转出账户 ID。 */ String fromAccountId,
        /** 转出账户名称。 */ String fromAccountName,
        /** 转入账户 ID。 */ String toAccountId,
        /** 转入账户名称。 */ String toAccountName,
        /** 支付渠道 ID。 */ String channelId,
        /** 支付渠道名称。 */ String channelName,
        /** 退款关联的原支出 ID。 */ String relatedTransactionId,
        /** 交易时间。 */ Instant occurredAt,
        /** 商户。 */ String merchant,
        /** 备注。 */ String remark,
        /** 交易来源编码。 */ int source,
        /** 并发修订号。 */ String version,
        /** 账户流水明细。 */ List<TransactionEntryView> entries,
        /** 原支出已退款累计金额，非支出为 0。 */ String refundedAmount,
        /** 原支出剩余可退金额，非支出为 0。 */ String refundableAmount) {

    /** 由交易视图与流水装配详情。 */
    public static TransactionDetail of(TransactionView view, List<TransactionEntryView> entries,
            String refundedAmount, String refundableAmount) {
        return new TransactionDetail(view.id(), view.transactionNo(), view.type(), view.amount(), view.categoryId(),
                view.categoryName(), view.parentCategoryId(), view.parentCategoryName(), view.fromAccountId(),
                view.fromAccountName(), view.toAccountId(), view.toAccountName(), view.channelId(),
                view.channelName(), view.relatedTransactionId(),
                view.occurredAt(), view.merchant(), view.remark(), view.source(), view.version(), entries,
                refundedAmount, refundableAmount);
    }
}
