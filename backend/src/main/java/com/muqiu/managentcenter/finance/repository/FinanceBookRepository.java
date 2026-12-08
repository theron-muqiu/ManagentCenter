package com.muqiu.managentcenter.finance.repository;

import java.sql.Statement;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

/** 账本读写，余额与统计均按账本隔离。 */
@Repository
public class FinanceBookRepository {
    /** 数据访问。 */
    private final JdbcTemplate jdbc;

    /** 注入数据库访问。 */
    public FinanceBookRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    /** 账本行，仅服务层内部使用。 */
    public record BookRow(long id, String name, String currencyCode, String timezone) {}

    /** 按归属账号查询账本，首版一个账号最多一本。 */
    public BookRow findByOwner(long ownerId) {
        List<BookRow> rows = jdbc.query(
                "SELECT id,name,currency_code,timezone FROM finance_book WHERE owner_user_id=?",
                (row, index) -> new BookRow(row.getLong("id"), row.getString("name"),
                        row.getString("currency_code"), row.getString("timezone")), ownerId);
        return rows.isEmpty() ? null : rows.getFirst();
    }

    /** 按主键查询账本，供后台任务在不依赖登录上下文时定位账本。 */
    public BookRow findById(long bookId) {
        List<BookRow> rows = jdbc.query(
                "SELECT id,name,currency_code,timezone FROM finance_book WHERE id=?",
                (row, index) -> new BookRow(row.getLong("id"), row.getString("name"),
                        row.getString("currency_code"), row.getString("timezone")), bookId);
        return rows.isEmpty() ? null : rows.getFirst();
    }

    /** 新建账本并返回主键；并发重复由唯一索引兜底。 */
    public long insert(long ownerId, String name, String currencyCode, String timezone) {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        GeneratedKeyHolder key = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            var statement = connection.prepareStatement(
                    "INSERT INTO finance_book(owner_user_id,name,currency_code,timezone,created_at,updated_at) VALUES(?,?,?,?,?,?)",
                    Statement.RETURN_GENERATED_KEYS);
            statement.setLong(1, ownerId);
            statement.setString(2, name);
            statement.setString(3, currencyCode);
            statement.setString(4, timezone);
            statement.setObject(5, now);
            statement.setObject(6, now);
            return statement;
        }, key);
        return java.util.Objects.requireNonNull(key.getKey()).longValue();
    }

    /** 锁定账本行，用于当日交易序号串行生成。 */
    public void lockById(long bookId) {
        jdbc.queryForList("SELECT id FROM finance_book WHERE id=? FOR UPDATE", Long.class, bookId);
    }
}
