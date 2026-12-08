package com.muqiu.managentcenter.system;

import static org.assertj.core.api.Assertions.assertThat;

import com.muqiu.managentcenter.common.privacy.PrivacyMask;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/**
 * 用户联系方式默认脱敏（专用 MySQL）：接口视图不得出现完整手机号/邮箱，
 * 同时库中仍保存原值供本人维护（密文切换属 T016/T017）。
 */
class UserContactMaskingTest {
    /** 合成密钥（32 字节 Base64）。 */
    private static final String KEY = java.util.Base64.getEncoder().encodeToString(new byte[32]);

    private JdbcTemplate migrate() {
        String url = System.getenv("DB_URL");
        if (url == null || !url.matches("jdbc:mysql://[^/]+/rbac_test_[A-Za-z0-9_]+(\\?.*)?")) {
            throw new IllegalStateException("必须指定独立 rbac_test_* 数据库");
        }
        var source = new DriverManagerDataSource(url, System.getenv("DB_USERNAME"), System.getenv("DB_PASSWORD"));
        Flyway.configure().dataSource(source).load().migrate();
        return new JdbcTemplate(source);
    }

    @Test
    void userViewNeverReturnsFullContact() {
        var jdbc = migrate();
        String tag = UUID.randomUUID().toString();
        jdbc.update("INSERT INTO sys_user(username,display_name,password_hash,phone,email,created_at,updated_at) "
                + "VALUES(?,?,'test-only-not-a-login','13800138000','someone@example.com',NOW(3),NOW(3))",
                "mask-" + tag, "合成用户");
        Long id = jdbc.queryForObject("SELECT id FROM sys_user WHERE username=?", Long.class, "mask-" + tag);
        var cipher = new com.muqiu.managentcenter.common.privacy.PrivacyCipher(
                new com.muqiu.managentcenter.common.privacy.PrivacyKeyProvider("dev", KEY, KEY));
        var repository = new com.muqiu.managentcenter.system.repository.UserRepository(jdbc, cipher);

        var view = repository.view(id);
        assertThat(view.phone()).doesNotContain("13800138000");
        assertThat(view.phone()).contains("*");
        assertThat(view.email()).doesNotContain("someone@");
        assertThat(view.email()).contains("***@example.com");
        // 库中仍是原值（后续由密文切换解决）。
        assertThat(jdbc.queryForObject("SELECT phone FROM sys_user WHERE id=?", String.class, id))
                .isEqualTo("13800138000");

        jdbc.update("DELETE FROM sys_user WHERE id=?", id);
    }

    @Test
    void contactIsStoredAsCipherAndReadBackDecrypted() {
        var jdbc = migrate();
        var cipher = new com.muqiu.managentcenter.common.privacy.PrivacyCipher(
                new com.muqiu.managentcenter.common.privacy.PrivacyKeyProvider("dev", KEY, KEY));
        var repository = new com.muqiu.managentcenter.system.repository.UserRepository(jdbc, cipher);
        jdbc.update("INSERT INTO sys_user(id,username,display_name,password_hash,created_at,updated_at) "
                + "VALUES(?,?,?,'test-only-not-a-login',NOW(3),NOW(3))",
                chronoId(), "cipher-user", "合成用户");
        long id = jdbc.queryForObject("SELECT id FROM sys_user WHERE username='cipher-user'", Long.class);
        String aad = com.muqiu.managentcenter.system.repository.UserRepository.aad("cipher-user", "phone");
        jdbc.update("UPDATE sys_user SET phone_cipher=? WHERE id=?", cipher.encrypt("13800138000", aad), id);

        // 库中只有密文，明文列为空。
        assertThat(jdbc.queryForObject("SELECT phone FROM sys_user WHERE id=?", String.class, id)).isNull();
        assertThat(jdbc.queryForObject("SELECT phone_cipher FROM sys_user WHERE id=?", byte[].class, id)).isNotEmpty();
        // 仓储读出的是解密后的原值（对外再由视图脱敏）。
        assertThat(repository.findById(id).phone()).isEqualTo("13800138000");
        assertThat(repository.view(id).phone()).isEqualTo("138****00");
        jdbc.update("DELETE FROM sys_user WHERE id=?", id);
    }

    private static long chronoId() {
        return System.currentTimeMillis() + java.util.concurrent.ThreadLocalRandom.current().nextInt(1000);
    }

    @Test
    void legacyPlaintextContactsAreBackfilledIdempotently() {
        var jdbc = migrate();
        var cipher = new com.muqiu.managentcenter.common.privacy.PrivacyCipher(
                new com.muqiu.managentcenter.common.privacy.PrivacyKeyProvider("dev", KEY, KEY));
        var backfill = new com.muqiu.managentcenter.common.privacy.PrivacyBackfillService(jdbc, cipher);
        long id = chronoId();
        jdbc.update("INSERT INTO sys_user(id,username,display_name,password_hash,phone,email,created_at,updated_at) "
                + "VALUES(?,?,?,'test-only-not-a-login','13900139000','legacy@example.com',NOW(3),NOW(3))",
                id, "legacy-user", "合成用户");

        assertThat(backfill.remainingUsers()).isGreaterThanOrEqualTo(1);
        long migrated = backfill.backfillAllUsers();
        assertThat(migrated).isGreaterThanOrEqualTo(1);
        // 明文清空、密文齐全，再执行一次不再迁移。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_user WHERE id=? AND (phone IS NOT NULL "
                + "OR email IS NOT NULL)", Long.class, id)).isZero();
        assertThat(jdbc.queryForObject("SELECT phone_cipher IS NOT NULL AND email_cipher IS NOT NULL "
                + "FROM sys_user WHERE id=?", Boolean.class, id)).isTrue();
        assertThat(backfill.backfillAllUsers()).isZero();
        // 解后可读回原值。
        var repository = new com.muqiu.managentcenter.system.repository.UserRepository(jdbc, cipher);
        assertThat(repository.findById(id).phone()).isEqualTo("13900139000");
        jdbc.update("DELETE FROM sys_user WHERE id=?", id);
    }

    @Test
    void maskHelpersKeepShapeWithoutLeakingContent() {
        assertThat(PrivacyMask.phone("13800138000")).isEqualTo("138****00");
        assertThat(PrivacyMask.phone("12345")).isEqualTo("1***");
        assertThat(PrivacyMask.email("someone@example.com")).isEqualTo("s***@example.com");
        assertThat(PrivacyMask.email("no-at-sign-here")).startsWith("no-a").contains("****");
        assertThat(PrivacyMask.phone(null)).isNull();
        assertThat(PrivacyMask.email("  ")).isNull();
    }
}
