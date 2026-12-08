package com.muqiu.managentcenter.finance.repository;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

/** 支付渠道数据访问。 */
@Repository
public class FinanceChannelRepository {
    /** 数据源。 */
    private final JdbcTemplate jdbc;

    /** 注入 JDBC 模板。 */
    public FinanceChannelRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** 支付渠道存储行。 */
    public record ChannelRow(
            long id,
            long bookId,
            String name,
            String icon,
            String color,
            int sortOrder,
            boolean isSystem,
            int status,
            long version) {
    }

    /** 查询账本下支付渠道列表。 */
    public List<ChannelRow> listByBook(long bookId, Integer status) {
        StringBuilder sql = new StringBuilder("""
                SELECT id, book_id, name, icon, color, sort_order, is_system, status, version
                FROM finance_payment_channel
                WHERE book_id=?
                """);
        if (status != null) {
            sql.append(" AND status=?");
        }
        sql.append(" ORDER BY sort_order ASC, id ASC");
        return status != null
                ? jdbc.query(sql.toString(), this::mapRow, bookId, status)
                : jdbc.query(sql.toString(), this::mapRow, bookId);
    }

    /** 查询指定渠道。 */
    public ChannelRow find(long bookId, long id) {
        List<ChannelRow> rows = jdbc.query("""
                SELECT id, book_id, name, icon, color, sort_order, is_system, status, version
                FROM finance_payment_channel
                WHERE book_id=? AND id=?
                """, this::mapRow, bookId, id);
        return rows.isEmpty() ? null : rows.get(0);
    }

    /** 账本首次初始化默认支付渠道（微信、支付宝、线下）。 */
    public void insertDefaults(long bookId) {
        Long count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM finance_payment_channel WHERE book_id=?", Long.class, bookId);
        if (count != null && count > 0) {
            return;
        }
        Timestamp now = Timestamp.from(Instant.now());
        insertInternal(bookId, "微信", "wechat", "#22C55E", 10, true, now);
        insertInternal(bookId, "支付宝", "alipay", "#3B82F6", 20, true, now);
        insertInternal(bookId, "线下", "wallet", "#F59E0B", 30, true, now);
    }

    /** 新增自定义支付渠道。 */
    public long insert(long bookId, String name, String icon, String color, int sortOrder) {
        return insertInternal(bookId, name, icon, color, sortOrder, false, Timestamp.from(Instant.now()));
    }

    /** 修改支付渠道资料（乐观锁）。 */
    public int update(long bookId, long id, String name, String icon, String color, int sortOrder, long version) {
        return jdbc.update("""
                UPDATE finance_payment_channel
                SET name=?, icon=?, color=?, sort_order=?, version=version+1, updated_at=?
                WHERE book_id=? AND id=? AND version=?
                """, name, icon, color, sortOrder, Timestamp.from(Instant.now()), bookId, id, version);
    }

    /** 修改支付渠道启用状态（乐观锁）。 */
    public int updateStatus(long bookId, long id, int status, long version) {
        return jdbc.update("""
                UPDATE finance_payment_channel
                SET status=?, version=version+1, updated_at=?
                WHERE book_id=? AND id=? AND version=?
                """, status, Timestamp.from(Instant.now()), bookId, id, version);
    }

    private long insertInternal(long bookId, String name, String icon, String color,
            int sortOrder, boolean isSystem, Timestamp now) {
        GeneratedKeyHolder keys = new GeneratedKeyHolder();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement("""
                    INSERT INTO finance_payment_channel
                    (book_id, name, icon, color, sort_order, is_system, status, version, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, 1, 0, ?, ?)
                    """, PreparedStatement.RETURN_GENERATED_KEYS);
            ps.setLong(1, bookId);
            ps.setString(2, name);
            ps.setString(3, icon);
            ps.setString(4, color);
            ps.setInt(5, sortOrder);
            ps.setInt(6, isSystem ? 1 : 0);
            ps.setTimestamp(7, now);
            ps.setTimestamp(8, now);
            return ps;
        }, keys);
        Number key = keys.getKey();
        if (key == null) {
            throw new IllegalStateException("写入支付渠道未返回主键");
        }
        return key.longValue();
    }

    private ChannelRow mapRow(ResultSet rs, int rowNum) throws SQLException {
        return new ChannelRow(
                rs.getLong("id"),
                rs.getLong("book_id"),
                rs.getString("name"),
                rs.getString("icon"),
                rs.getString("color"),
                rs.getInt("sort_order"),
                rs.getInt("is_system") == 1,
                rs.getInt("status"),
                rs.getLong("version"));
    }
}
