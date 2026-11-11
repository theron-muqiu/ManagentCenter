package com.muqiu.managentcenter.finance.repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** 月度预算读写，整月配置以先删后插方式保存。 */
@Repository
public class FinanceBudgetRepository {
    /** 数据访问。 */
    private final JdbcTemplate jdbc;

    /** 注入数据库访问。 */
    public FinanceBudgetRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    /** 预算行。 */
    public record BudgetRow(int scope, long categoryId, BigDecimal amount) {}

    /** 查询指定月份的预算配置。 */
    public List<BudgetRow> listByMonth(long bookId, LocalDate month) {
        return jdbc.query("""
                SELECT budget_scope, category_id, amount FROM finance_budget
                WHERE book_id=? AND budget_month=? ORDER BY budget_scope, category_id
                """, (row, index) -> new BudgetRow(row.getInt("budget_scope"), row.getLong("category_id"),
                row.getBigDecimal("amount")), bookId, month);
    }

    /** 整月覆盖保存：先删除该月配置再写入新配置。 */
    public void replaceMonth(long bookId, LocalDate month, Map<Long, BigDecimal> categoryBudgets, BigDecimal totalAmount) {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        jdbc.update("DELETE FROM finance_budget WHERE book_id=? AND budget_month=?", bookId, month);
        jdbc.update("""
                INSERT INTO finance_budget(book_id,budget_month,budget_scope,category_id,amount,version,created_at,updated_at)
                VALUES(?,?,0,0,?,0,?,?)
                """, bookId, month, totalAmount, now, now);
        for (Map.Entry<Long, BigDecimal> entry : categoryBudgets.entrySet()) {
            jdbc.update("""
                    INSERT INTO finance_budget(book_id,budget_month,budget_scope,category_id,amount,version,created_at,updated_at)
                    VALUES(?,?,1,?,?,0,?,?)
                    """, bookId, month, entry.getKey(), entry.getValue(), now, now);
        }
    }

    /** 分页查询已配置预算的月份，按月份倒序。 */
    public List<LocalDate> pageMonths(long bookId, int page, int size) {
        return jdbc.queryForList("""
                SELECT DISTINCT budget_month FROM finance_budget WHERE book_id=?
                ORDER BY budget_month DESC LIMIT ? OFFSET ?
                """, LocalDate.class, bookId, size, (long) (page - 1) * size);
    }

    /** 统计已配置预算的月份数。 */
    public long countMonths(long bookId) {
        Long total = jdbc.queryForObject("SELECT COUNT(DISTINCT budget_month) FROM finance_budget WHERE book_id=?",
                Long.class, bookId);
        return total == null ? 0 : total;
    }

    /** 读取月份配置为键值映射，便于装配视图。 */
    public Map<Long, BigDecimal> categoryAmounts(long bookId, LocalDate month) {
        Map<Long, BigDecimal> amounts = new LinkedHashMap<>();
        for (BudgetRow row : listByMonth(bookId, month)) {
            if (row.scope() == 1) amounts.put(row.categoryId(), row.amount());
        }
        return amounts;
    }
}
