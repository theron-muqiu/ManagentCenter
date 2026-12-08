package com.muqiu.managentcenter.system.repository;

import com.muqiu.managentcenter.common.ApiException;
import com.muqiu.managentcenter.common.ErrorCode;
import com.muqiu.managentcenter.system.entity.UserAccount;
import com.muqiu.managentcenter.system.vo.RoleOption;
import com.muqiu.managentcenter.system.vo.UserView;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

/** 参数化用户数据访问，密码摘要只用于内部认证。 */
@Repository
public class UserRepository {
    /** 明确内部字段映射，不向接口直接序列化。 */
    private final RowMapper<UserAccount> ACCOUNT = this::mapAccount;
    /** 数据库组件。 */
    private final JdbcTemplate jdbc;
    /** 隐私解密：联系方式列有密文时优先解密。 */
    private final com.muqiu.managentcenter.common.privacy.PrivacyCipher cipher;

    /** 注入数据库组件与解密器。 */
    public UserRepository(JdbcTemplate jdbc, com.muqiu.managentcenter.common.privacy.PrivacyCipher cipher) {
        this.jdbc = jdbc;
        this.cipher = cipher;
    }

    /** 从 UTC 数据库列构造内部账号；联系方式优先解密密文列。 */
    private UserAccount mapAccount(ResultSet row, int index) throws SQLException {
        String username = row.getString("username");
        String phone = decrypt(username, "phone", row.getBytes("phone_cipher"), row.getString("phone"));
        String email = decrypt(username, "email", row.getBytes("email_cipher"), row.getString("email"));
        return new UserAccount(row.getLong("id"), username, row.getString("display_name"),
                row.getString("password_hash"), row.getInt("status"), row.getBoolean("is_super_admin"),
                phone, email, row.getLong("version"), row.getLong("auth_version"),
                row.getObject("created_at", LocalDateTime.class).toInstant(ZoneOffset.UTC),
                row.getObject("updated_at", LocalDateTime.class).toInstant(ZoneOffset.UTC));
    }

    /** 联系方式 AAD：绑定账号与字段，避免跨账号或跨字段复用。 */
    public static String aad(String username, String field) {
        return "sys_user|" + username + "|" + field;
    }

    /** 有密文先解密；否则回退历史明文。 */
    private String decrypt(String username, String field, byte[] cipherBytes, String legacyPlain) {
        if (cipherBytes == null || cipherBytes.length == 0) return legacyPlain;
        return cipher.decrypt(cipherBytes, aad(username, field));
    }

    /** 精确大小写敏感账号检索，不转换账号。 */
    public UserAccount findByUsername(String username) {
        List<UserAccount> users = jdbc.query("SELECT * FROM sys_user WHERE username=?", ACCOUNT, username);
        return users.isEmpty() ? null : users.getFirst();
    }

    /** 返回存在的用户，不存在则明确失败。 */
    public UserAccount findById(long id) {
        List<UserAccount> users = jdbc.query("SELECT * FROM sys_user WHERE id=?", ACCOUNT, id);
        if (users.isEmpty()) throw new ApiException(ErrorCode.NOT_FOUND);
        return users.getFirst();
    }

    /** 用户行锁供登录、改密、启停及授权串行化使用。 */
    public UserAccount lockById(long id) {
        List<UserAccount> users = jdbc.query("SELECT * FROM sys_user WHERE id=? FOR UPDATE", ACCOUNT, id);
        if (users.isEmpty()) throw new ApiException(ErrorCode.NOT_FOUND);
        return users.getFirst();
    }

    /** 返回仅含公开字段及角色摘要的 DTO。 */
    public UserView view(long id) {
        UserAccount user = findById(id);
        List<RoleOption> roles = jdbc.query("SELECT r.id,r.name FROM sys_role r JOIN sys_user_role ur ON ur.role_id=r.id WHERE ur.user_id=? ORDER BY r.id",
                (row, index) -> new RoleOption(Long.toString(row.getLong("id")), row.getString("name")), id);
        // 联系方式一律脱敏输出；库中明文问题由 T016/T017 的密文切换解决。
        return new UserView(Long.toString(user.id()), user.username(), user.displayName(),
                com.muqiu.managentcenter.common.privacy.PrivacyMask.phone(user.phone()),
                com.muqiu.managentcenter.common.privacy.PrivacyMask.email(user.email()),
                user.status(), user.superAdmin(), Long.toString(user.version()), user.createdAt(), user.updatedAt(), roles);
    }

    /** 调用方持有用户行锁，原子修改密码及资料和认证版本。 */
    public void updatePassword(long id, String passwordHash) {
        jdbc.update("UPDATE sys_user SET password_hash=?,version=version+1,auth_version=auth_version+1,updated_at=UTC_TIMESTAMP(3) WHERE id=?", passwordHash, id);
    }
}
