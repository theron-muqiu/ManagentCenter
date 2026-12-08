package com.muqiu.managentcenter.finance.repository;

import java.math.BigDecimal;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

/** 账户读写与余额聚合，余额不落库、不缓存。 */
@Repository
public class FinanceAccountRepository {
    /** 余额推导片段：仅统计未删除且不早于基准时间的流水。 */
    private static final String CURRENT_BALANCE = """
            a.opening_balance + COALESCE((SELECT SUM(CASE WHEN e.direction=0 THEN e.amount ELSE -e.amount END)
                FROM finance_transaction_entry e
                JOIN finance_transaction t ON t.id=e.transaction_id
                     AND t.deleted_at IS NULL AND t.occurred_at>=a.opening_balance_at
                WHERE e.account_id=a.id AND e.book_id=a.book_id),0) AS current_balance
            """;
    /** 账户行。 */
    private final JdbcTemplate jdbc;

    /** 注入数据库访问。 */
        /** 隐私解密；测试可直接用单参构造（仅读历史明文）。 */
    private final com.muqiu.managentcenter.common.privacy.PrivacyCipher cipher;

    /** 生产注入：解密密文备注。 */
    @org.springframework.beans.factory.annotation.Autowired
    public FinanceAccountRepository(JdbcTemplate jdbc,
            com.muqiu.managentcenter.common.privacy.PrivacyCipher cipher) {
        this.jdbc = jdbc;
        this.cipher = cipher;
    }

    /** 单参构造：不做解密（历史明文或无需备注的测试）。 */
    public FinanceAccountRepository(JdbcTemplate jdbc) {
        this(jdbc, null);
    }

    /** 名称 AAD：绑定账本，跨账本不可解。 */
    public static String nameAad(long bookId) {
        return bookId + "|account|name";
    }

    /** 读取名称：有密文先解密，否则回退历史明文。 */
    private String decryptName(java.sql.ResultSet row) throws java.sql.SQLException {
        byte[] cipherBytes = row.getBytes("name_cipher");
        if (cipher == null || cipherBytes == null || cipherBytes.length == 0) return row.getString("name");
        return cipher.decrypt(cipherBytes, nameAad(row.getLong("book_id")));
    }

    /** 备注 AAD：绑定账本与账户，跨账本不可解。 */
    public static String remarkAad(long bookId, long accountId) {
        return bookId + "|account|" + accountId + "|remark";
    }

    /** 读取备注：有密文先解密，否则回退明文；无解密器时只读明文。 */
    private String decryptRemark(java.sql.ResultSet row) throws java.sql.SQLException {
        String legacy = row.getString("remark");
        byte[] cipherBytes = row.getBytes("remark_cipher");
        if (cipher == null || cipherBytes == null || cipherBytes.length == 0) return legacy;
        return cipher.decrypt(cipherBytes, remarkAad(row.getLong("book_id"), row.getLong("id")));
    }

    /** 账户读取结果。 */
    public record AccountRow(long id, String name, int accountType, BigDecimal openingBalance,
            LocalDateTime openingBalanceAt, String icon, String color, int sortOrder, String remark,
            int status, long version, BigDecimal currentBalance) {}

    /** 分类型金额构成。 */
    public record Totals(BigDecimal income, BigDecimal expense, BigDecimal refund, BigDecimal transferIn,
            BigDecimal transferOut, BigDecimal adjustmentIn, BigDecimal adjustmentOut) {}

    /** 按账本查询账户，可只取启用账户。 */
    public List<AccountRow> listByBook(long bookId, Integer status) {
        String sql = "SELECT a.*, " + CURRENT_BALANCE + " FROM finance_account a WHERE a.book_id=?"
                + (status == null ? "" : " AND a.status=?") + " ORDER BY a.sort_order, a.id";
        Object[] args = status == null ? new Object[] {bookId} : new Object[] {bookId, status};
        return jdbc.query(sql, (row, index) -> map(row), args);
    }

    /** 按 ID 查询账户，不存在或不属于本账本时返回 null。 */
    public AccountRow find(long bookId, long id) {
        List<AccountRow> rows = jdbc.query(
                "SELECT a.*, " + CURRENT_BALANCE + " FROM finance_account a WHERE a.book_id=? AND a.id=?",
                (row, index) -> map(row), bookId, id);
        return rows.isEmpty() ? null : rows.getFirst();
    }

    /** 新增账户并返回主键。 */
    public long insert(long bookId, byte[] nameCipher, byte[] nameHmac, int accountType, BigDecimal openingBalance,
            LocalDateTime openingBalanceAt,
            String icon, String color, int sortOrder, byte[] remarkCipher) {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        GeneratedKeyHolder key = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            var statement = connection.prepareStatement("""
                    INSERT INTO finance_account(book_id,name,name_cipher,name_hmac,account_type,opening_balance,
                        opening_balance_at,icon,color,
                        sort_order,remark,status,version,created_at,updated_at,remark_cipher)
                    VALUES(?,NULL,?,?,?,?,?,?,?,?,NULL,1,0,?,?,?)
                    """, Statement.RETURN_GENERATED_KEYS);
            statement.setLong(1, bookId);
            statement.setBytes(2, nameCipher);
            statement.setBytes(3, nameHmac);
            statement.setInt(4, accountType);
            statement.setBigDecimal(5, openingBalance);
            statement.setObject(6, openingBalanceAt);
            statement.setString(7, icon);
            statement.setString(8, color);
            statement.setInt(9, sortOrder);
            statement.setObject(10, now);
            statement.setObject(11, now);
            statement.setBytes(12, remarkCipher);
            return statement;
        }, key);
        return java.util.Objects.requireNonNull(key.getKey()).longValue();
    }

    /** 带版本条件更新账户资料，返回影响行数。 */
    public int updateWithVersion(long bookId, long id, long version, byte[] nameCipher, byte[] nameHmac,
            int accountType,
            BigDecimal openingBalance, LocalDateTime openingBalanceAt, String icon, String color, int sortOrder,
            byte[] remarkCipher) {
        return jdbc.update("""
                UPDATE finance_account SET name=NULL,name_cipher=?,name_hmac=?,account_type=?,opening_balance=?,
                    opening_balance_at=?,icon=?,color=?,sort_order=?,remark=NULL,remark_cipher=?,
                    version=version+1,updated_at=?
                WHERE book_id=? AND id=? AND version=?
                """, nameCipher, nameHmac, accountType, openingBalance, openingBalanceAt, icon, color, sortOrder,
                remarkCipher,
                LocalDateTime.now(ZoneOffset.UTC), bookId, id, version);
    }

    /** 带版本条件更新启用状态，返回影响行数。 */
    public int updateStatusWithVersion(long bookId, long id, long version, int status) {
        return jdbc.update("UPDATE finance_account SET status=?,version=version+1,updated_at=? WHERE book_id=? AND id=? AND version=?",
                status, LocalDateTime.now(ZoneOffset.UTC), bookId, id, version);
    }

    /** 带版本条件删除账户，返回影响行数。 */
    public int deleteWithVersion(long bookId, long id, long version) {
        return jdbc.update("DELETE FROM finance_account WHERE book_id=? AND id=? AND version=?", bookId, id, version);
    }

    /** 统计账户被引用的交易条数，包含已软删除交易。 */
    public long countReferencedTransactions(long bookId, long accountId) {
        Long count = jdbc.queryForObject("""
                SELECT COUNT(DISTINCT e.transaction_id) FROM finance_transaction_entry e
                WHERE e.book_id=? AND e.account_id=?
                """, Long.class, bookId, accountId);
        return count == null ? 0 : count;
    }

    /** 统计早于指定时间的有效交易条数，用于初始余额基准时间校验。 */
    public long countTransactionsBefore(long bookId, long accountId, LocalDateTime instant) {
        Long count = jdbc.queryForObject("""
                SELECT COUNT(DISTINCT e.transaction_id) FROM finance_transaction_entry e
                JOIN finance_transaction t ON t.id=e.transaction_id AND t.deleted_at IS NULL
                WHERE e.book_id=? AND e.account_id=? AND t.occurred_at<?
                """, Long.class, bookId, accountId, instant);
        return count == null ? 0 : count;
    }

    /** 汇总账户分类型金额构成，仅统计有效且不早于基准时间的流水。 */
    public Totals totals(long bookId, long accountId, LocalDateTime since) {
        return jdbc.queryForObject("""
                SELECT
                  COALESCE(SUM(CASE WHEN t.transaction_type=0 AND e.direction=0 THEN e.amount ELSE 0 END),0) AS income,
                  COALESCE(SUM(CASE WHEN t.transaction_type=1 AND e.direction=1 THEN e.amount ELSE 0 END),0) AS expense,
                  COALESCE(SUM(CASE WHEN t.transaction_type=3 AND e.direction=0 THEN e.amount ELSE 0 END),0) AS refund,
                  COALESCE(SUM(CASE WHEN t.transaction_type=2 AND e.direction=0 THEN e.amount ELSE 0 END),0) AS transfer_in,
                  COALESCE(SUM(CASE WHEN t.transaction_type=2 AND e.direction=1 THEN e.amount ELSE 0 END),0) AS transfer_out,
                  COALESCE(SUM(CASE WHEN t.transaction_type=4 AND e.direction=0 THEN e.amount ELSE 0 END),0) AS adjustment_in,
                  COALESCE(SUM(CASE WHEN t.transaction_type=4 AND e.direction=1 THEN e.amount ELSE 0 END),0) AS adjustment_out
                FROM finance_transaction_entry e
                JOIN finance_transaction t ON t.id=e.transaction_id AND t.deleted_at IS NULL AND t.occurred_at>=?
                WHERE e.book_id=? AND e.account_id=?
                """, (row, index) -> new Totals(row.getBigDecimal("income"), row.getBigDecimal("expense"),
                        row.getBigDecimal("refund"), row.getBigDecimal("transfer_in"), row.getBigDecimal("transfer_out"),
                        row.getBigDecimal("adjustment_in"), row.getBigDecimal("adjustment_out")),
                since, bookId, accountId);
    }

    /** 插入后补写备注密文（AAD 依赖账户 ID）。 */
    public int updateRemarkCipher(long bookId, long accountId, byte[] remarkCipher) {
        return jdbc.update("UPDATE finance_account SET remark_cipher=? WHERE book_id=? AND id=?",
                remarkCipher, bookId, accountId);
    }

    /** 按当前值为账户加行锁，返回版本号；不存在时返回 null。 */
    public Long lockVersion(long bookId, long id) {
        List<Long> rows = jdbc.queryForList(
                "SELECT version FROM finance_account WHERE book_id=? AND id=? FOR UPDATE", Long.class, bookId, id);
        return rows.isEmpty() ? null : rows.getFirst();
    }

    /** 映射账户行。 */
    private AccountRow map(java.sql.ResultSet row) throws java.sql.SQLException {
        return new AccountRow(row.getLong("id"), decryptName(row), row.getInt("account_type"),
                row.getBigDecimal("opening_balance"), row.getObject("opening_balance_at", LocalDateTime.class),
                row.getString("icon"), row.getString("color"), row.getInt("sort_order"),
                decryptRemark(row),
                row.getInt("status"), row.getLong("version"), row.getBigDecimal("current_balance"));
    }
}
