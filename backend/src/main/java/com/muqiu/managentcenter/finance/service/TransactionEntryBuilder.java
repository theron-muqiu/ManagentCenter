package com.muqiu.managentcenter.finance.service;

import com.muqiu.managentcenter.common.enums.finance.AdjustmentDirection;
import com.muqiu.managentcenter.common.enums.finance.EntryDirection;
import com.muqiu.managentcenter.finance.repository.FinanceEntryRepository.EntryDraft;

import java.math.BigDecimal;
import java.util.List;
import org.springframework.stereotype.Component;

/** 按交易类型构建账户流水，一笔交易可以影响多个账户。 */
@Component
public class TransactionEntryBuilder {
    /** 收入生成转入账户流入。 */
    public List<EntryDraft> forIncome(long toAccountId, BigDecimal amount) {
        return List.of(new EntryDraft(toAccountId, EntryDirection.IN.code(), amount));
    }

    /** 支出生成转出账户流出。 */
    public List<EntryDraft> forExpense(long fromAccountId, BigDecimal amount) {
        return List.of(new EntryDraft(fromAccountId, EntryDirection.OUT.code(), amount));
    }

    /** 转账生成一出一入两条流水。 */
    public List<EntryDraft> forTransfer(long fromAccountId, long toAccountId, BigDecimal amount) {
        return List.of(new EntryDraft(fromAccountId, EntryDirection.OUT.code(), amount),
                new EntryDraft(toAccountId, EntryDirection.IN.code(), amount));
    }

    /** 退款生成到账账户流入。 */
    public List<EntryDraft> forRefund(long toAccountId, BigDecimal amount) {
        return List.of(new EntryDraft(toAccountId, EntryDirection.IN.code(), amount));
    }

    /** 账户调整按方向生成单条流水。 */
    public List<EntryDraft> forAdjustment(long accountId, AdjustmentDirection direction, BigDecimal amount) {
        return List.of(new EntryDraft(accountId,
                direction == AdjustmentDirection.INCREASE ? EntryDirection.IN.code() : EntryDirection.OUT.code(), amount));
    }
}

