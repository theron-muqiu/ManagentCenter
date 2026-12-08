package com.muqiu.managentcenter.finance.repository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** 统计聚合查询，统一排除已删除交易。 */
@Repository
public class FinanceReportRepository {
    /** 数据访问。 */
    private final JdbcTemplate jdbc;

    /** 注入数据库访问。 */
    public FinanceReportRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    /** 收支汇总结果。 */
    public record Totals(BigDecimal income, BigDecimal expense, BigDecimal refund, long transactionCount) {}

    /** 一级分类合计。 */
    public record CategoryTotal(long categoryId, String categoryName, BigDecimal amount) {}

    /** 按账本本地日期聚合的收支。 */
    public record DailyTotal(String day, BigDecimal income, BigDecimal expense, BigDecimal refund) {}

    /** 账户区间构成。 */
    public record AccountTotal(long accountId, String accountName, int accountType, BigDecimal income,
            BigDecimal expense, BigDecimal refund, BigDecimal transferIn, BigDecimal transferOut,
            BigDecimal adjustmentIn, BigDecimal adjustmentOut) {}

    /** 最大单笔支出。 */
    public record MaxExpense(long transactionId, BigDecimal amount, LocalDateTime occurredAt, String categoryName) {}

    /** 支出分类分布聚合行。 */
    public record CategoryAgg(long categoryId, String categoryName, String parentCategoryName,
            BigDecimal amount, long count) {}

    /** 收支汇总，可按分类与账户筛选。 */
    public Totals totals(long bookId, LocalDateTime from, LocalDateTime to, List<Long> categoryIds, Long accountId) {
        StringBuilder where = new StringBuilder(" WHERE t.book_id=? AND t.deleted_at IS NULL AND t.occurred_at>=? AND t.occurred_at<?");
        var args = new ArrayList<Object>();
        args.add(bookId);
        args.add(from);
        args.add(to);
        if (categoryIds != null && !categoryIds.isEmpty()) {
            where.append(" AND t.category_id IN (").append(String.join(",", categoryIds.stream().map(id -> "?").toList())).append(")");
            args.addAll(categoryIds);
        }
        if (accountId != null) {
            where.append(" AND (t.from_account_id=? OR t.to_account_id=?)");
            args.add(accountId);
            args.add(accountId);
        }
        return jdbc.queryForObject("""
                SELECT COALESCE(SUM(CASE WHEN t.transaction_type=0 THEN t.amount ELSE 0 END),0) AS income,
                       COALESCE(SUM(CASE WHEN t.transaction_type=1 THEN t.amount ELSE 0 END),0) AS expense,
                       COALESCE(SUM(CASE WHEN t.transaction_type=3 THEN t.amount ELSE 0 END),0) AS refund,
                       COUNT(*) AS transaction_count
                FROM finance_transaction t
                """ + where, (row, index) -> new Totals(row.getBigDecimal("income"), row.getBigDecimal("expense"),
                        row.getBigDecimal("refund"), row.getLong("transaction_count")), args.toArray());
    }

    /** 按一级分类聚合指定方向金额，二级分类归入父级。 */
    public List<CategoryTotal> categoryTotals(long bookId, LocalDateTime from, LocalDateTime to, int type) {
        return jdbc.query("""
                SELECT COALESCE(pc.id,c.id) AS top_id, COALESCE(pc.name,c.name) AS top_name, SUM(t.amount) AS amount
                FROM finance_transaction t
                LEFT JOIN finance_category c ON c.id=t.category_id
                LEFT JOIN finance_category pc ON pc.id=c.parent_id AND pc.parent_id=0
                WHERE t.book_id=? AND t.deleted_at IS NULL AND t.occurred_at>=? AND t.occurred_at<?
                      AND t.transaction_type=?
                GROUP BY top_id, top_name
                ORDER BY amount DESC, top_id
                """, (row, index) -> new CategoryTotal(row.getLong("top_id"), row.getString("top_name"),
                row.getBigDecimal("amount")), bookId, from, to, type);
    }

    /** 按账本本地日期聚合收支，偏移量用于把 UTC 存储时间换算为账本时区的日期。 */
    public List<DailyTotal> dailyTotals(long bookId, LocalDateTime from, LocalDateTime to, int offsetMinutes) {
        return jdbc.query("""
                SELECT DATE_FORMAT(DATE_ADD(t.occurred_at, INTERVAL ? MINUTE), '%Y-%m-%d') AS day,
                       COALESCE(SUM(CASE WHEN t.transaction_type=0 THEN t.amount ELSE 0 END),0) AS income,
                       COALESCE(SUM(CASE WHEN t.transaction_type=1 THEN t.amount ELSE 0 END),0) AS expense,
                       COALESCE(SUM(CASE WHEN t.transaction_type=3 THEN t.amount ELSE 0 END),0) AS refund
                FROM finance_transaction t
                WHERE t.book_id=? AND t.deleted_at IS NULL AND t.occurred_at>=? AND t.occurred_at<? AND t.transaction_type IN (0,1,3)
                GROUP BY day ORDER BY day
                """, (row, index) -> new DailyTotal(row.getString("day"), row.getBigDecimal("income"),
                row.getBigDecimal("expense"), row.getBigDecimal("refund")), offsetMinutes, bookId, from, to);
    }

    /** 账户区间构成，含转账与调整，用于账户分析。 */
    public List<AccountTotal> accountTotals(long bookId, LocalDateTime from, LocalDateTime to) {
        return jdbc.query("""
                SELECT e.account_id, a.name AS account_name, a.account_type,
                       COALESCE(SUM(CASE WHEN t.transaction_type=0 AND e.direction=0 THEN e.amount ELSE 0 END),0) AS income,
                       COALESCE(SUM(CASE WHEN t.transaction_type=1 AND e.direction=1 THEN e.amount ELSE 0 END),0) AS expense,
                       COALESCE(SUM(CASE WHEN t.transaction_type=3 AND e.direction=0 THEN e.amount ELSE 0 END),0) AS refund,
                       COALESCE(SUM(CASE WHEN t.transaction_type=2 AND e.direction=0 THEN e.amount ELSE 0 END),0) AS transfer_in,
                       COALESCE(SUM(CASE WHEN t.transaction_type=2 AND e.direction=1 THEN e.amount ELSE 0 END),0) AS transfer_out,
                       COALESCE(SUM(CASE WHEN t.transaction_type=4 AND e.direction=0 THEN e.amount ELSE 0 END),0) AS adjustment_in,
                       COALESCE(SUM(CASE WHEN t.transaction_type=4 AND e.direction=1 THEN e.amount ELSE 0 END),0) AS adjustment_out
                FROM finance_transaction_entry e
                JOIN finance_transaction t ON t.id=e.transaction_id AND t.deleted_at IS NULL
                JOIN finance_account a ON a.id=e.account_id
                WHERE e.book_id=? AND t.occurred_at>=? AND t.occurred_at<?
                GROUP BY e.account_id, a.name, a.account_type
                ORDER BY e.account_id
                """, (row, index) -> new AccountTotal(row.getLong("account_id"), row.getString("account_name"),
                row.getInt("account_type"), row.getBigDecimal("income"), row.getBigDecimal("expense"),
                row.getBigDecimal("refund"), row.getBigDecimal("transfer_in"), row.getBigDecimal("transfer_out"),
                row.getBigDecimal("adjustment_in"), row.getBigDecimal("adjustment_out")), bookId, from, to);
    }

    /** 区间内最大单笔支出。 */
    public MaxExpense maxExpense(long bookId, LocalDateTime from, LocalDateTime to) {
        List<MaxExpense> rows = jdbc.query("""
                SELECT t.id, t.amount, t.occurred_at, c.name AS category_name
                FROM finance_transaction t LEFT JOIN finance_category c ON c.id=t.category_id
                WHERE t.book_id=? AND t.deleted_at IS NULL AND t.transaction_type=1 AND t.occurred_at>=? AND t.occurred_at<?
                ORDER BY t.amount DESC, t.id LIMIT 1
                """, (row, index) -> new MaxExpense(row.getLong("id"), row.getBigDecimal("amount"),
                row.getObject("occurred_at", LocalDateTime.class), row.getString("category_name")), bookId, from, to);
        return rows.isEmpty() ? null : rows.getFirst();
    }

    /** 聚合区间内支出分类（支持按一级归并或按实际记账分类）。 */
    public List<CategoryAgg> expenseCategoryAgg(long bookId, LocalDateTime from, LocalDateTime to, boolean parentLevel) {
        if (parentLevel) {
            return jdbc.query("""
                    SELECT COALESCE(pc.id, c.id, 0) AS cat_id,
                           COALESCE(pc.name, c.name, '未分类') AS cat_name,
                           NULL AS parent_name,
                           COALESCE(SUM(t.amount), 0) AS amount,
                           COUNT(*) AS cnt
                    FROM finance_transaction t
                    LEFT JOIN finance_category c ON c.id=t.category_id
                    LEFT JOIN finance_category pc ON pc.id=c.parent_id AND pc.parent_id=0
                    WHERE t.book_id=? AND t.deleted_at IS NULL AND t.transaction_type=1
                      AND t.occurred_at>=? AND t.occurred_at<?
                    GROUP BY cat_id, cat_name
                    ORDER BY amount DESC, cat_id ASC
                    """, (rs, i) -> new CategoryAgg(rs.getLong("cat_id"), rs.getString("cat_name"),
                    rs.getString("parent_name"), rs.getBigDecimal("amount"), rs.getLong("cnt")),
                    bookId, from, to);
        }
        return jdbc.query("""
                SELECT COALESCE(c.id, 0) AS cat_id,
                       COALESCE(c.name, '未分类') AS cat_name,
                       pc.name AS parent_name,
                       COALESCE(SUM(t.amount), 0) AS amount,
                       COUNT(*) AS cnt
                FROM finance_transaction t
                LEFT JOIN finance_category c ON c.id=t.category_id
                LEFT JOIN finance_category pc ON pc.id=c.parent_id AND pc.parent_id=0
                WHERE t.book_id=? AND t.deleted_at IS NULL AND t.transaction_type=1
                  AND t.occurred_at>=? AND t.occurred_at<?
                GROUP BY cat_id, cat_name, parent_name
                ORDER BY amount DESC, cat_id ASC
                """, (rs, i) -> new CategoryAgg(rs.getLong("cat_id"), rs.getString("cat_name"),
                rs.getString("parent_name"), rs.getBigDecimal("amount"), rs.getLong("cnt")),
                bookId, from, to);
    }

    /** 查询区间内消费金额最高的前 10 笔支出交易 ID。 */
    public List<Long> top10ExpenseIds(long bookId, LocalDateTime from, LocalDateTime to) {
        return jdbc.queryForList("""
                SELECT id FROM finance_transaction
                WHERE book_id=? AND deleted_at IS NULL AND transaction_type=1
                  AND occurred_at>=? AND occurred_at<?
                ORDER BY amount DESC, occurred_at DESC, id DESC
                LIMIT 10
                """, Long.class, bookId, from, to);
    }
}
