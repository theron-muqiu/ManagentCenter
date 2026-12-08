package com.muqiu.managentcenter.finance.service;

import com.muqiu.managentcenter.common.enums.finance.TransactionType;
import com.muqiu.managentcenter.finance.repository.FinanceEntryRepository.EntryDraft;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 统一入账命令：手工记账与导入入账共用同一结构，
 * 让“校验 → 锁序 → 写交易与流水”只有一条路径。
 */
public record PostingCommand(
        /** 目标交易类型。 */ TransactionType type,
        /** 金额。 */ BigDecimal amount,
        /** 分类，转账/退款/调整按规则为空或继承。 */ Long categoryId,
        /** 转出账户。 */ Long fromAccountId,
        /** 转入账户。 */ Long toAccountId,
        /** 支付渠道，转账/调整为 null。 */ Long channelId,
        /** 关联的原支出（退款）。 */ Long relatedTransactionId,
        /** 交易时间。 */ LocalDateTime occurredAt,
        /** 商户明文（写库前加密）。 */ String merchant,
        /** 备注明文（写库前加密）。 */ String remark,
        /** 幂等键。 */ String requestId,
        /** 交易来源编码。 */ int source,
        /** 待写入流水。 */ List<EntryDraft> drafts) {
}
