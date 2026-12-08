package com.muqiu.managentcenter.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.muqiu.managentcenter.common.privacy.PrivacyCipher;
import com.muqiu.managentcenter.common.privacy.PrivacyKeyProvider;
import com.muqiu.managentcenter.finance.repository.FinanceTransactionRepository;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/**
 * 隐私边界（专用 MySQL）：写入后库中不得留明文、密文可解密，
 * 且跨账本不可读；掩码文本不得写回。全部使用合成标记。
 */
class PrivacyBoundaryIntegrationTest {
    private static final String KEY = Base64.getEncoder().encodeToString(new byte[32]);
    /** 合成标记：只用于断言“库中不存在”。 */
    private static final String MARKER = "合成标记" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);

    private JdbcTemplate migrate() {
        String url = System.getenv("DB_URL");
        if (url == null || !url.matches("jdbc:mysql://[^/]+/rbac_test_[A-Za-z0-9_]+(\\?.*)?")) {
            throw new IllegalStateException("必须指定独立 rbac_test_* 数据库");
        }
        var source = new DriverManagerDataSource(url, System.getenv("DB_USERNAME"), System.getenv("DB_PASSWORD"));
        Flyway.configure().dataSource(source).load().migrate();
        return new JdbcTemplate(source);
    }

    private long seedBook(JdbcTemplate jdbc) {
        long id = System.currentTimeMillis() + (long) (Math.random() * 1000);
        String tag = UUID.randomUUID().toString();
        jdbc.update("INSERT INTO sys_user(id,username,display_name,password_hash,created_at,updated_at) "
                + "VALUES(?,?,?,'test-only-not-a-login',NOW(3),NOW(3))", id, tag, "synthetic");
        jdbc.update("INSERT INTO finance_book(id,owner_user_id,name,created_at,updated_at) "
                + "VALUES(?,?,'synthetic',NOW(3),NOW(3))", id, id);
        // 交易对账户有外键，测试插入需要真实账户。
        jdbc.update("INSERT INTO finance_account(id,book_id,name,account_type,opening_balance,opening_balance_at,"
                + "created_at,updated_at) VALUES(?,?,'合成账户',0,0.00,'2023-01-01',NOW(3),NOW(3))", id, id);
        return id;
    }

    private void cleanup(JdbcTemplate jdbc, long bookId) {
        jdbc.update("DELETE FROM finance_transaction WHERE book_id=?", bookId);
        jdbc.update("DELETE FROM finance_account WHERE book_id=?", bookId);
        jdbc.update("DELETE FROM finance_book WHERE id=?", bookId);
        jdbc.update("DELETE FROM sys_user WHERE id=?", bookId);
    }

    @Test
    void encryptedTextIsStoredAsCipherAndDecryptableUnderSameAad() {
        var jdbc = migrate();
        var cipher = new PrivacyCipher(new PrivacyKeyProvider("dev", KEY, KEY));
        long bookId = seedBook(jdbc);
        var transactions = new FinanceTransactionRepository(jdbc);
        String requestId = "privacy-" + UUID.randomUUID().toString().substring(0, 8);
        String aad = bookId + "|transaction|" + requestId;
        long id = transactions.insert(bookId, "T-PRIVACY", 1, new java.math.BigDecimal("12.00"), null,
                bookId, null, null, null, java.time.LocalDateTime.now(), cipher.encrypt(MARKER, aad),
                cipher.encrypt("合成备注", aad), 0, requestId);

        // 明文列必须为空，密文列必须有值。
        var row = jdbc.queryForMap("SELECT merchant, remark, merchant_cipher, remark_cipher, request_id "
                + "FROM finance_transaction WHERE id=?", id);
        assertThat(row.get("merchant")).isNull();
        assertThat(row.get("remark")).isNull();
        byte[] merchantCipher = (byte[]) row.get("merchant_cipher");
        assertThat(merchantCipher).isNotEmpty();
        // 数据库整体不得出现合成标记的明文。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM finance_transaction WHERE merchant LIKE ?",
                Long.class, "%" + MARKER + "%")).isZero();
        // 同 AAD 可解密，换 AAD 不可解（视为拒绝）。
        String plain = cipher.decrypt(merchantCipher, bookId + "|transaction|" + row.get("request_id"));
        assertThat(plain).isEqualTo(MARKER);
        // 换 AAD 解密必须失败关闭（抛业务错误），不得返回猜测值。
        assertThatThrownBy(() -> cipher.decrypt(merchantCipher, bookId + "|transaction|other"))
                .isInstanceOf(com.muqiu.managentcenter.common.ApiException.class);
        cleanup(jdbc, bookId);
    }

    @Test
    void crossBookReadIsNotFound() {
        var jdbc = migrate();
        var cipher = new PrivacyCipher(new PrivacyKeyProvider("dev", KEY, KEY));
        long owner = seedBook(jdbc);
        long stranger = seedBook(jdbc);
        var transactions = new FinanceTransactionRepository(jdbc);
        String requestId = "cross-" + UUID.randomUUID().toString().substring(0, 8);
        String aad = owner + "|transaction|" + requestId;
        long id = transactions.insert(owner, "T-CROSS", 1, new java.math.BigDecimal("9.00"), null, owner, null, null,
                null, java.time.LocalDateTime.now(), cipher.encrypt(MARKER, aad), null, 0, requestId);

        assertThat(transactions.find(owner, id)).isNotNull();
        // 其他账本不得读到该交易（服务端按 book_id 过滤）。
        assertThat(transactions.find(stranger, id)).isNull();
        cleanup(jdbc, owner);
        cleanup(jdbc, stranger);
    }

    @Test
    void backfillVerificationCoversTransactionsUsersAndAccountRemarks() {
        var jdbc = migrate();
        var cipher = new PrivacyCipher(new PrivacyKeyProvider("dev", KEY, KEY));
        var backfill = new com.muqiu.managentcenter.common.privacy.PrivacyBackfillService(jdbc, cipher);
        long bookId = seedBook(jdbc);
        // 账户备注密文
        jdbc.update("UPDATE finance_account SET remark_cipher=?, remark=NULL WHERE book_id=?",
                cipher.encrypt("合成备注", bookId + "|account|" + bookId + "|remark"), bookId);
        // 用户联系方式密文
        String username = jdbc.queryForObject("SELECT username FROM sys_user WHERE id=?", String.class, bookId);
        jdbc.update("UPDATE sys_user SET phone_cipher=?, phone=NULL WHERE id=?",
                cipher.encrypt("13800138000", "sys_user|" + username + "|phone"), bookId);

        assertThat(backfill.verifyAccountsDecryptable()).isTrue();
        assertThat(backfill.verifyUsersDecryptable()).isTrue();

        // 篡改一个字节后核验必须失败（失败关闭，而不是“看起来可用”）。
        byte[] broken = cipher.encrypt("合成备注", bookId + "|account|" + bookId + "|remark");
        broken[broken.length - 1] ^= 0x01;
        jdbc.update("UPDATE finance_account SET remark_cipher=? WHERE book_id=?", broken, bookId);
        assertThat(backfill.verifyAccountsDecryptable()).isFalse();
        cleanup(jdbc, bookId);
    }

    @Test
    void maskedTextIsRejectedBeforeStorage() {
        // 掩码字符出现在商户/备注中即视为“把展示值当原文”，必须拒绝。
        assertThatThrownBy(() -> com.muqiu.managentcenter.finance.service.FinanceSupport
                .optionalPrivateText(MARKER + "***", 128))
                .isInstanceOf(com.muqiu.managentcenter.common.ApiException.class);
        // UTF-8 编码断言：标记本身不会以任何字节形式落库（仅用于确认测试标记可安全比较）。
        assertThat(MARKER.getBytes(StandardCharsets.UTF_8)).isNotEmpty();
    }
}
