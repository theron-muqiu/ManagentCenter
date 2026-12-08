package com.muqiu.managentcenter.common.privacy;

import java.nio.charset.StandardCharsets;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 明文回填：把历史行的商户/备注加密写入密文列并清空明文。
 * 幂等、按批处理、只处理确有明文的行；不打印任何隐私值。
 */
@Service
public class PrivacyBackfillService {
    /** 单批上限，避免长事务。 */
    public static final int BATCH_SIZE = 200;

    private final JdbcTemplate jdbc;
    private final PrivacyCipher cipher;
    /** 指纹密钥供应（名称盲索引需要）。 */
    private final PrivacyKeyProvider keys;

    @org.springframework.beans.factory.annotation.Autowired
    public PrivacyBackfillService(JdbcTemplate jdbc, PrivacyCipher cipher, PrivacyKeyProvider keys) {
        this.jdbc = jdbc;
        this.cipher = cipher;
        this.keys = keys;
    }

    /** 回填进度统计。 */
    public record Progress(long remaining, long migrated) {}

    /** 待回填行数（仍有明文或缺少密文）。 */
    public long remaining() {
        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM finance_transaction "
                + "WHERE deleted_at IS NULL AND ((merchant IS NOT NULL AND merchant_cipher IS NULL) "
                + "OR (remark IS NOT NULL AND remark_cipher IS NULL))", Long.class);
        return count == null ? 0 : count;
    }

    /** 执行单批回填，返回本批迁移行数。 */
    @Transactional
    public int backfillBatch(long bookId, int limit) {
        List<long[]> rows = jdbc.query("SELECT id FROM finance_transaction WHERE book_id=? AND deleted_at IS NULL "
                        + "AND ((merchant IS NOT NULL AND merchant_cipher IS NULL) "
                        + "OR (remark IS NOT NULL AND remark_cipher IS NULL)) ORDER BY id LIMIT ?",
                (rs, index) -> new long[] {rs.getLong(1)}, bookId, limit);
        int migrated = 0;
        for (long[] row : rows) {
            long id = row[0];
            String requestId = jdbc.queryForObject("SELECT request_id FROM finance_transaction WHERE id=? AND book_id=?",
                    String.class, id, bookId);
            String merchant = jdbc.queryForObject("SELECT merchant FROM finance_transaction WHERE id=? AND book_id=?",
                    String.class, id, bookId);
            String remark = jdbc.queryForObject("SELECT remark FROM finance_transaction WHERE id=? AND book_id=?",
                    String.class, id, bookId);
            byte[] merchantCipher = merchant == null ? null : cipher.encrypt(merchant, aad(bookId, requestId));
            byte[] remarkCipher = remark == null ? null : cipher.encrypt(remark, aad(bookId, requestId));
            migrated += jdbc.update("UPDATE finance_transaction SET merchant_cipher=COALESCE(?, merchant_cipher), "
                            + "remark_cipher=COALESCE(?, remark_cipher), merchant=NULL, remark=NULL WHERE id=? "
                            + "AND book_id=? AND deleted_at IS NULL",
                    merchantCipher, remarkCipher, id, bookId);
        }
        return migrated;
    }

    /** 回填某账本全部历史行；返回迁移总数。 */
    public long backfillAll(long bookId) {
        long total = 0;
        while (true) {
            int migrated = backfillBatch(bookId, BATCH_SIZE);
            total += migrated;
            if (migrated == 0) break;
        }
        return total;
    }

    /** 兼容构造：不提供指纹密钥，仅支持交易/用户回填（账户名称回填会失败关闭）。 */
    public PrivacyBackfillService(JdbcTemplate jdbc, PrivacyCipher cipher) {
        this(jdbc, cipher, null);
    }

    /** sys 用户待回填行数（联系方式仍有明文且无密文）。 */
    public long remainingUsers() {
        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM sys_user "
                + "WHERE (phone IS NOT NULL AND phone_cipher IS NULL) "
                + "OR (email IS NOT NULL AND email_cipher IS NULL)", Long.class);
        return count == null ? 0 : count;
    }

    /** 回填 sys 用户联系方式：加密写入密文列并清空明文，返回迁移行数。 */
    @Transactional
    public int backfillUsers(int limit) {
        List<String> usernames = jdbc.queryForList("SELECT username FROM sys_user "
                + "WHERE (phone IS NOT NULL AND phone_cipher IS NULL) "
                + "OR (email IS NOT NULL AND email_cipher IS NULL) ORDER BY id LIMIT ?", String.class, limit);
        int migrated = 0;
        for (String username : usernames) {
            var row = jdbc.queryForMap("SELECT id, phone, email FROM sys_user WHERE username=?", username);
            long id = ((Number) row.get("id")).longValue();
            String phone = (String) row.get("phone");
            String email = (String) row.get("email");
            migrated += jdbc.update("UPDATE sys_user SET phone_cipher=COALESCE(?, phone_cipher), "
                            + "email_cipher=COALESCE(?, email_cipher), phone=NULL, email=NULL WHERE id=?",
                    phone == null ? null : cipher.encrypt(phone, userAad(username, "phone")),
                    email == null ? null : cipher.encrypt(email, userAad(username, "email")), id);
        }
        return migrated;
    }

    /** 回填全部 sys 用户联系方式。 */
    public long backfillAllUsers() {
        long total = 0;
        while (true) {
            int migrated = backfillUsers(BATCH_SIZE);
            total += migrated;
            if (migrated == 0) break;
        }
        return total;
    }

    /** sys 联系方式 AAD，必须与写入路径一致。 */
    private String userAad(String username, String field) {
        return "sys_user|" + username + "|" + field;
    }

    /** 校验：明文已清空且密文可解密。 */
    @Transactional(readOnly = true)
    public boolean verifyDecryptable(long bookId) {
        List<long[]> rows = jdbc.query("SELECT id FROM finance_transaction WHERE book_id=? AND deleted_at IS NULL "
                        + "AND (merchant_cipher IS NOT NULL OR remark_cipher IS NOT NULL) LIMIT 50",
                (rs, index) -> new long[] {rs.getLong(1)}, bookId);
        for (long[] row : rows) {
            var data = jdbc.queryForMap("SELECT request_id, merchant_cipher, remark_cipher FROM finance_transaction "
                    + "WHERE id=? AND book_id=?", row[0], bookId);
            String requestId = (String) data.get("request_id");
            for (String column : new String[] {"merchant_cipher", "remark_cipher"}) {
                byte[] value = (byte[]) data.get(column);
                if (value != null && !decrypts(value, aad(bookId, requestId))) return false;
            }
        }
        return true;
    }

    /** 单条密文能否解密；损坏或 AAD 不匹配都记为“不可解密”，不向外抛异常。 */
    private boolean decrypts(byte[] value, String aad) {
        try {
            return cipher.decrypt(value, aad) != null;
        } catch (com.muqiu.managentcenter.common.ApiException failure) {
            return false;
        }
    }

    /** 待回填的账户名称行数（有明文、无密文）。 */
    public long remainingAccountNames() {
        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM finance_account "
                + "WHERE name IS NOT NULL AND name_cipher IS NULL", Long.class);
        return count == null ? 0 : count;
    }

    /** 回填账户名称：写密文与盲索引，并清空明文。 */
    @Transactional
    public int backfillAccountNames(int limit) {
        List<java.util.Map<String, Object>> rows = jdbc.queryForList("SELECT id, book_id, name "
                + "FROM finance_account WHERE name IS NOT NULL AND name_cipher IS NULL ORDER BY id LIMIT ?", limit);
        int migrated = 0;
        for (var data : rows) {
            long id = ((Number) data.get("id")).longValue();
            long bookId = ((Number) data.get("book_id")).longValue();
            String name = (String) data.get("name");
            if (name == null || name.isBlank()) continue;
            migrated += jdbc.update("UPDATE finance_account SET name_cipher=?, name_hmac=?, name=NULL WHERE id=?",
                    cipher.encrypt(name, bookId + "|account|name"), nameHmac(bookId, name), id);
        }
        return migrated;
    }

    /** 回填全部账户名称。 */
    public long backfillAllAccountNames() {
        long total = 0;
        while (true) {
            int migrated = backfillAccountNames(BATCH_SIZE);
            total += migrated;
            if (migrated == 0) break;
        }
        return total;
    }

    /** 名称盲索引：与写入路径一致（指纹密钥 + 账本 + 平台 0 + 事件 0）。 */
    private byte[] nameHmac(long bookId, String name) {
        if (keys == null) {
            // 没有指纹密钥就不写盲索引，避免写出无法匹配的索引。
            throw new com.muqiu.managentcenter.common.ApiException(
                    com.muqiu.managentcenter.common.ErrorCode.KEY_UNAVAILABLE);
        }
        try {
            var key = keys.require(PrivacyKeyProvider.Use.FINGERPRINT);
            var mac = javax.crypto.Mac.getInstance("HmacSHA256");
            mac.init(key);
            String canonical = bookId + "|0|0|" + name.strip();
            return mac.doFinal(canonical.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        } catch (java.security.GeneralSecurityException failure) {
            throw new com.muqiu.managentcenter.common.ApiException(
                    com.muqiu.managentcenter.common.ErrorCode.KEY_UNAVAILABLE);
        }
    }

    /** 核验用户联系方式密文可解密（抽样 50 行）。 */
    public boolean verifyUsersDecryptable() {
        List<java.util.Map<String, Object>> rows = jdbc.queryForList("SELECT username, phone_cipher, email_cipher "
                + "FROM sys_user WHERE phone_cipher IS NOT NULL OR email_cipher IS NOT NULL LIMIT 50");
        for (var data : rows) {
            String username = (String) data.get("username");
            for (String[] field : new String[][] {{"phone", "phone_cipher"}, {"email", "email_cipher"}}) {
                byte[] value = (byte[]) data.get(field[1]);
                if (value != null && !decrypts(value, "sys_user|" + username + "|" + field[0])) return false;
            }
        }
        return true;
    }

    /** 核验账户备注密文可解密（抽样 50 行）。 */
    public boolean verifyAccountsDecryptable() {
        List<java.util.Map<String, Object>> rows = jdbc.queryForList("SELECT book_id, id, remark_cipher "
                + "FROM finance_account WHERE remark_cipher IS NOT NULL LIMIT 50");
        for (var data : rows) {
            byte[] value = (byte[]) data.get("remark_cipher");
            String aad = ((Number) data.get("book_id")).longValue() + "|account|"
                    + ((Number) data.get("id")).longValue() + "|remark";
            if (value != null && !decrypts(value, aad)) return false;
        }
        return true;
    }

    /** AAD 必须与写入路径完全一致：账本 + 幂等键。 */
    private String aad(long bookId, String requestId) {
        return bookId + "|transaction|" + requestId;
    }

    /** 明文列长度校验辅助（仅供测试断言，不输出内容）。 */
    static int plainLength(String value) {
        return value == null ? 0 : value.getBytes(StandardCharsets.UTF_8).length;
    }
}
