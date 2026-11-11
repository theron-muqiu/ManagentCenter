package com.muqiu.managentcenter.finance.repository;

import com.muqiu.managentcenter.common.PageData;
import com.muqiu.managentcenter.finance.service.FinanceSupport;
import com.muqiu.managentcenter.finance.vo.AccountEntryView;
import com.muqiu.managentcenter.finance.vo.TransactionEntryView;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** 账户流水维护与查询。 */
@Repository
public class FinanceEntryRepository {
    /** 数据访问。 */
    private final JdbcTemplate jdbc;

    /** 注入数据库访问。 */
    public FinanceEntryRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    /** 待写入的流水草稿。 */
    public record EntryDraft(long accountId, int direction, BigDecimal amount) {}

    /** 批量写入一笔交易的账户流水。 */
    public void insertBatch(long bookId, long transactionId, List<EntryDraft> entries) {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        for (EntryDraft entry : entries) {
            jdbc.update("""
                    INSERT INTO finance_transaction_entry(book_id,transaction_id,account_id,direction,amount,created_at)
                    VALUES(?,?,?,?,?,?)
                    """, bookId, transactionId, entry.accountId(), entry.direction(), entry.amount(), now);
        }
    }

    /** 删除指定交易的全部流水，用于修改时重建。 */
    public void deleteByTransaction(long transactionId) {
        jdbc.update("DELETE FROM finance_transaction_entry WHERE transaction_id=?", transactionId);
    }

    /** 查询指定交易的流水明细。 */
    public List<TransactionEntryView> listByTransaction(long bookId, long transactionId) {
        return jdbc.query("""
                SELECT e.id,e.account_id,a.name AS account_name,e.direction,e.amount
                FROM finance_transaction_entry e JOIN finance_account a ON a.id=e.account_id
                WHERE e.book_id=? AND e.transaction_id=? ORDER BY e.direction,e.id
                """, (row, index) -> new TransactionEntryView(Long.toString(row.getLong("id")),
                        Long.toString(row.getLong("account_id")), row.getString("account_name"),
                        row.getInt("direction"), FinanceSupport.money(row.getBigDecimal("amount"))),
                bookId, transactionId);
    }

    /** 分页查询账户有效流水。 */
    public PageData<AccountEntryView> pageByAccount(long bookId, long accountId, int page, int size) {
        Long total = jdbc.queryForObject("""
                SELECT COUNT(*) FROM finance_transaction_entry e
                JOIN finance_transaction t ON t.id=e.transaction_id AND t.deleted_at IS NULL
                WHERE e.book_id=? AND e.account_id=?
                """, Long.class, bookId, accountId);
        long offset = (long) (page - 1) * size;
        List<AccountEntryView> items = jdbc.query("""
                SELECT t.id,t.transaction_no,t.transaction_type,t.occurred_at,t.remark,e.direction,e.amount,
                       c.name AS category_name,a.name AS account_name
                FROM finance_transaction_entry e
                JOIN finance_transaction t ON t.id=e.transaction_id AND t.deleted_at IS NULL
                JOIN finance_account a ON a.id=e.account_id
                LEFT JOIN finance_category c ON c.id=t.category_id
                WHERE e.book_id=? AND e.account_id=?
                ORDER BY t.occurred_at DESC, t.id DESC LIMIT ? OFFSET ?
                """, (row, index) -> new AccountEntryView(Long.toString(row.getLong("id")), row.getString("transaction_no"),
                        row.getInt("transaction_type"), FinanceSupport.toInstant(row.getObject("occurred_at", LocalDateTime.class)),
                        row.getInt("direction"), FinanceSupport.money(row.getBigDecimal("amount")),
                        row.getString("category_name"), row.getString("account_name"), row.getString("remark")),
                bookId, accountId, size, offset);
        return new PageData<>(items, total == null ? 0 : total, page, size);
    }
}
