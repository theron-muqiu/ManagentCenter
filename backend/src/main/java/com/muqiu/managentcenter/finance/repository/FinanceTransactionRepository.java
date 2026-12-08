package com.muqiu.managentcenter.finance.repository;

import java.math.BigDecimal;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

/** 交易读写、行锁、幂等查询与回收站维护。 */
@Repository
public class FinanceTransactionRepository {
    /** 交易读取片段，统一装配分类、账户与支付渠道名称。 */
    private static final String SELECT = """
            SELECT t.id,t.book_id,t.transaction_no,t.transaction_type,t.amount,t.category_id,t.from_account_id,
                   t.to_account_id,t.channel_id,t.related_transaction_id,t.occurred_at,t.merchant,t.remark,t.source,t.version,
                   t.deleted_at,t.request_id,t.merchant_cipher,t.remark_cipher,
                   c.name AS category_name, c.parent_id AS parent_category_id, pc.name AS parent_category_name,
                   fa.name AS from_account_name, ta.name AS to_account_name, ch.name AS channel_name
            FROM finance_transaction t
            LEFT JOIN finance_category c ON c.id=t.category_id
            LEFT JOIN finance_category pc ON pc.id=c.parent_id
            LEFT JOIN finance_account fa ON fa.id=t.from_account_id
            LEFT JOIN finance_account ta ON ta.id=t.to_account_id
            LEFT JOIN finance_payment_channel ch ON ch.id=t.channel_id
            """;
    /** 数据访问。 */
    private final JdbcTemplate jdbc;

    /** 注入数据库访问。 */
    public FinanceTransactionRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    /** 交易读取结果。 */
    public record Row(long id, long bookId, String transactionNo, int transactionType, BigDecimal amount,
            Long categoryId, Long fromAccountId, Long toAccountId, Long channelId, Long relatedTransactionId,
            LocalDateTime occurredAt, String merchant, String remark, int source, long version, LocalDateTime deletedAt,
            String categoryName, Long parentCategoryId, String parentCategoryName,
            String fromAccountName, String toAccountName, String channelName, String requestId, byte[] merchantCipher,
            byte[] remarkCipher) {}

    /** 新增交易，返回主键。 */
    public long insert(long bookId, String transactionNo, int type, BigDecimal amount, Long categoryId,
            Long fromAccountId, Long toAccountId, Long channelId, Long relatedTransactionId, LocalDateTime occurredAt,
            byte[] merchantCipher, byte[] remarkCipher, int source, String requestId) {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        GeneratedKeyHolder key = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            var statement = connection.prepareStatement("""
                    INSERT INTO finance_transaction(book_id,transaction_no,transaction_type,amount,category_id,from_account_id,
                        to_account_id,channel_id,related_transaction_id,occurred_at,merchant,remark,source,request_id,version,
                        created_at,updated_at,merchant_cipher,remark_cipher)
                    VALUES(?,?,?,?,?,?,?,?,?,?,NULL,NULL,?,?,0,?,?,?,?)
                    """, Statement.RETURN_GENERATED_KEYS);
            statement.setLong(1, bookId);
            statement.setString(2, transactionNo);
            statement.setInt(3, type);
            statement.setBigDecimal(4, amount);
            statement.setObject(5, categoryId);
            statement.setObject(6, fromAccountId);
            statement.setObject(7, toAccountId);
            statement.setObject(8, channelId);
            statement.setObject(9, relatedTransactionId);
            statement.setObject(10, occurredAt);
            statement.setInt(11, source);
            statement.setString(12, requestId);
            statement.setObject(13, now);
            statement.setObject(14, now);
            statement.setBytes(15, merchantCipher);
            statement.setBytes(16, remarkCipher);
            return statement;
        }, key);
        return java.util.Objects.requireNonNull(key.getKey()).longValue();
    }

    /** 按 ID 查询有效交易。 */
    public Row find(long bookId, long id) {
        List<Row> rows = jdbc.query(SELECT + " WHERE t.book_id=? AND t.id=? AND t.deleted_at IS NULL",
                (row, index) -> map(row), bookId, id);
        return rows.isEmpty() ? null : rows.getFirst();
    }

    /** 按幂等标识查询交易，含已删除交易。 */
    public Row findByRequestId(long bookId, String requestId) {
        List<Row> rows = jdbc.query(SELECT + " WHERE t.book_id=? AND t.request_id=?", (row, index) -> map(row), bookId, requestId);
        return rows.isEmpty() ? null : rows.getFirst();
    }

    /** 按 ID 查询交易，可包含已删除交易。 */
    public Row findIncludingDeleted(long bookId, long id) {
        List<Row> rows = jdbc.query(SELECT + " WHERE t.book_id=? AND t.id=?", (row, index) -> map(row), bookId, id);
        return rows.isEmpty() ? null : rows.getFirst();
    }

    /** 锁定有效交易行，返回当前版本号；不存在时返回 null。 */
    public Long lockVersion(long bookId, long id) {
        List<Long> rows = jdbc.queryForList(
                "SELECT version FROM finance_transaction WHERE book_id=? AND id=? AND deleted_at IS NULL FOR UPDATE",
                Long.class, bookId, id);
        return rows.isEmpty() ? null : rows.getFirst();
    }

    /** 统计原支出的有效退款合计金额。 */
    public BigDecimal sumRefunds(long bookId, long originalId) {
        // 加锁读并且**在 Java 侧求和**：聚合函数配 FOR UPDATE 仍是快照读，
        // 会漏掉并发事务刚提交的退款，导致放行超退。
        var amounts = jdbc.queryForList("SELECT amount FROM finance_transaction WHERE book_id=? "
                + "AND related_transaction_id=? AND deleted_at IS NULL AND transaction_type=3 FOR UPDATE",
                BigDecimal.class, bookId, originalId);
        return amounts.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** 统计原支出的有效退款合计金额，可排除指定交易自身（修改退款时使用）。 */
    public BigDecimal sumRefundsExcluding(long bookId, long originalId, long excludeId) {
        var amounts = jdbc.queryForList("SELECT amount FROM finance_transaction WHERE book_id=? "
                + "AND related_transaction_id=? AND deleted_at IS NULL AND transaction_type=3 AND id<>? FOR UPDATE",
                BigDecimal.class, bookId, originalId, excludeId);
        return amounts.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** 统计原支出的有效退款笔数，可排除指定交易自身（修改退款时使用）。 */
    public long countRefunds(long bookId, long originalId) {        Long count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM finance_transaction
                WHERE book_id=? AND related_transaction_id=? AND deleted_at IS NULL AND transaction_type=3
                """, Long.class, bookId, originalId);
        return count == null ? 0 : count;
    }

    /** 带版本条件更新交易业务字段，返回影响行数。 */
    public int updateWithVersion(long bookId, long id, long version, int type, BigDecimal amount, Long categoryId,
            Long fromAccountId, Long toAccountId, Long channelId, Long relatedTransactionId, LocalDateTime occurredAt,
            byte[] merchantCipher, byte[] remarkCipher) {
        return jdbc.update("""
                UPDATE finance_transaction SET transaction_type=?,amount=?,category_id=?,from_account_id=?,to_account_id=?,
                    channel_id=?,related_transaction_id=?,occurred_at=?,merchant=NULL,remark=NULL,
                    merchant_cipher=?,remark_cipher=?,version=version+1,updated_at=?
                WHERE book_id=? AND id=? AND version=? AND deleted_at IS NULL
                """, type, amount, categoryId, fromAccountId, toAccountId, channelId, relatedTransactionId, occurredAt,
                merchantCipher, remarkCipher, LocalDateTime.now(ZoneOffset.UTC), bookId, id, version);
    }

    /** 软删除交易，返回影响行数。 */
    @org.springframework.transaction.annotation.Transactional
    public int softDelete(long bookId, long id, long version) {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        return jdbc.update("UPDATE finance_transaction SET deleted_at=?,version=version+1,updated_at=?"
                + " WHERE book_id=? AND id=? AND version=? AND deleted_at IS NULL", now, now, bookId, id, version);
    }

    /** 恢复已删除交易，返回影响行数。 */
    @org.springframework.transaction.annotation.Transactional
    public int restore(long bookId, long id) {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        return jdbc.update("UPDATE finance_transaction SET deleted_at=NULL,version=version+1,updated_at=?"
                + " WHERE book_id=? AND id=? AND deleted_at IS NOT NULL", now, bookId, id);
    }

    /** 生成当日下一笔交易编号，调用前必须先锁定账本行。 */
    public String nextTransactionNo(long bookId, String prefix) {
        // 加锁读：REPEATABLE READ 下普通 SELECT 用的是事务开始时的快照，
        // 看不到刚提交的序号，会导致并发撞号；这里必须用当前读。
        List<String> latest = jdbc.queryForList(
                "SELECT transaction_no FROM finance_transaction WHERE book_id=? AND transaction_no LIKE ?"
                        + " ORDER BY transaction_no DESC LIMIT 1 FOR UPDATE", String.class, bookId, prefix + "%");
        int sequence = 1;
        if (!latest.isEmpty()) {
            String value = latest.getFirst();
            try {
                sequence = Integer.parseInt(value.substring(prefix.length())) + 1;
            } catch (NumberFormatException | IndexOutOfBoundsException ignored) {
                sequence = 1;
            }
        }
        return prefix + String.format("%06d", sequence);
    }

    /** 按筛选条件分页查询有效交易 ID。 */
    public List<Long> pageIds(long bookId, LocalDateTime from, LocalDateTime to, Long type, List<Long> categoryIds,
            Long accountId, Long channelId, String keyword, int page, int size) {
        var condition = buildCondition(bookId, from, to, type, categoryIds, accountId, channelId, keyword);
        condition.args.add(size);
        condition.args.add((long) (page - 1) * size);
        return jdbc.queryForList("SELECT t.id FROM finance_transaction t"
                + condition.where + " ORDER BY t.occurred_at DESC, t.id DESC LIMIT ? OFFSET ?",
                Long.class, condition.args.toArray());
    }

    /** 按筛选条件统计有效交易总数。 */
    public long count(long bookId, LocalDateTime from, LocalDateTime to, Long type, List<Long> categoryIds,
            Long accountId, Long channelId, String keyword) {
        var condition = buildCondition(bookId, from, to, type, categoryIds, accountId, channelId, keyword);
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM finance_transaction t" + condition.where,
                Long.class, condition.args.toArray());
        return total == null ? 0 : total;
    }

    /** 分页查询回收站中未过期的交易。 */
    public List<Row> pageRecycleBin(long bookId, LocalDateTime notBefore, int page, int size) {
        return jdbc.query(SELECT + " WHERE t.book_id=? AND t.deleted_at IS NOT NULL AND t.deleted_at>?"
                + " ORDER BY t.deleted_at DESC, t.id DESC LIMIT ? OFFSET ?",
                (row, index) -> map(row), bookId, notBefore, size, (long) (page - 1) * size);
    }

    /** 统计回收站中未过期的交易总数。 */
    public long countRecycleBin(long bookId, LocalDateTime notBefore) {
        Long total = jdbc.queryForObject(
                "SELECT COUNT(*) FROM finance_transaction WHERE book_id=? AND deleted_at IS NOT NULL AND deleted_at>?",
                Long.class, bookId, notBefore);
        return total == null ? 0 : total;
    }

    /** 查询已过保留期的交易 ID，供定时清理使用。 */
    public List<Long> expiredIds(LocalDateTime expiredBefore, int limit) {
        return jdbc.queryForList("SELECT id FROM finance_transaction WHERE deleted_at IS NOT NULL AND deleted_at<=?"
                + " ORDER BY deleted_at LIMIT ?", Long.class, expiredBefore, limit);
    }

    /** 物理删除指定交易的全部流水。 */
    public int deleteEntries(List<Long> transactionIds) {
        if (transactionIds.isEmpty()) return 0;
        String placeholders = String.join(",", transactionIds.stream().map(id -> "?").toList());
        return jdbc.update("DELETE FROM finance_transaction_entry WHERE transaction_id IN (" + placeholders + ")",
                transactionIds.toArray());
    }

    /** 物理删除指定交易。 */
    @org.springframework.transaction.annotation.Transactional
    public int deleteByIds(List<Long> transactionIds) {
        if (transactionIds.isEmpty()) return 0;
        String placeholders = String.join(",", transactionIds.stream().map(id -> "?").toList());
        return jdbc.update("DELETE FROM finance_transaction WHERE id IN (" + placeholders + ")", transactionIds.toArray());
    }

    /** 统计账户是否被任意交易引用，含已删除交易。 */
    public long countByAccount(long bookId, long accountId) {
        Long count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM finance_transaction
                WHERE book_id=? AND (from_account_id=? OR to_account_id=?)
                """, Long.class, bookId, accountId, accountId);
        return count == null ? 0 : count;
    }

    /** 显式检索候选：只按非敏感条件取行（不含关键字），由服务端解密后匹配。 */
    public List<Row> listCandidates(long bookId, LocalDateTime from, LocalDateTime to, Long type,
            List<Long> categoryIds, Long accountId, Long channelId, int limit) {
        var condition = buildCondition(bookId, from, to, type, categoryIds, accountId, channelId, null);
        condition.args.add(limit);
        return jdbc.query(SELECT + condition.where + " ORDER BY t.occurred_at DESC, t.id DESC LIMIT ?",
                (row, index) -> map(row), condition.args.toArray());
    }

    /** 拼接列表筛选条件，账户筛选同时匹配转出与转入。 */
    private Condition buildCondition(long bookId, LocalDateTime from, LocalDateTime to, Long type,
            List<Long> categoryIds, Long accountId, Long channelId, String keyword) {
        StringBuilder where = new StringBuilder(" WHERE t.book_id=? AND t.deleted_at IS NULL");
        var args = new ArrayList<Object>();
        args.add(bookId);
        if (from != null) { where.append(" AND t.occurred_at>=?"); args.add(from); }
        if (to != null) { where.append(" AND t.occurred_at<?"); args.add(to); }
        if (type != null) { where.append(" AND t.transaction_type=?"); args.add(type); }
        if (categoryIds != null && !categoryIds.isEmpty()) {
            where.append(" AND t.category_id IN (").append(String.join(",", categoryIds.stream().map(id -> "?").toList())).append(")");
            args.addAll(categoryIds);
        }
        if (accountId != null) { where.append(" AND (t.from_account_id=? OR t.to_account_id=?)"); args.add(accountId); args.add(accountId); }
        if (channelId != null) { where.append(" AND t.channel_id=?"); args.add(channelId); }
        if (keyword != null && !keyword.isEmpty()) {
            // 商户/备注已改为密文列，明文 LIKE 不再可靠：改为失败关闭，待显式检索通道上线。
            throw new com.muqiu.managentcenter.common.ApiException(
                    com.muqiu.managentcenter.common.ErrorCode.INVALID_INPUT);
        }
        return new Condition(where.toString(), args);
    }

    /** 筛选条件片段。 */
    private record Condition(String where, List<Object> args) {}

    /** 映射交易行。 */
    private Row map(java.sql.ResultSet row) throws java.sql.SQLException {
        long parentId = row.getLong("parent_category_id");
        Long parent = row.wasNull() ? null : parentId;
        return new Row(row.getLong("id"), row.getLong("book_id"), row.getString("transaction_no"),
                row.getInt("transaction_type"), row.getBigDecimal("amount"),
                nullableLong(row, "category_id"), nullableLong(row, "from_account_id"),
                nullableLong(row, "to_account_id"), nullableLong(row, "channel_id"),
                nullableLong(row, "related_transaction_id"),
                row.getObject("occurred_at", LocalDateTime.class), row.getString("merchant"), row.getString("remark"),
                row.getInt("source"), row.getLong("version"), row.getObject("deleted_at", LocalDateTime.class),
                row.getString("category_name"), parent, row.getString("parent_category_name"),
                row.getString("from_account_name"), row.getString("to_account_name"),
                row.getString("channel_name"), row.getString("request_id"),
                row.getBytes("merchant_cipher"), row.getBytes("remark_cipher"));
    }

    /** 读取可空 BIGINT 列。 */
    private Long nullableLong(java.sql.ResultSet row, String column) throws java.sql.SQLException {
        long value = row.getLong(column);
        return row.wasNull() ? null : value;
    }
}
