package com.muqiu.managentcenter.common.privacy;

import com.muqiu.managentcenter.common.ApiException;
import com.muqiu.managentcenter.common.ErrorCode;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Base64;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.SecretKey;
import org.springframework.stereotype.Component;

/** 来源事件盲索引：独立 HMAC 密钥，避免低熵编号被反推。 */
@Component
public class SourceFingerprint {
    /** 当前盲索引版本。 */
    public static final int VERSION = 1;
    /** 密钥供应。 */
    private final PrivacyKeyProvider keys;

    /** 注入密钥供应。 */
    public SourceFingerprint(PrivacyKeyProvider keys) {
        this.keys = keys;
    }

    /** 计算盲索引；无稳定编号返回 null。 */
    public byte[] of(long bookId, int platform, int eventKind, String sourceId) {
        if (sourceId == null || sourceId.isBlank()) return null;
        try {
            SecretKey key = keys.require(PrivacyKeyProvider.Use.FINGERPRINT);
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(key);
            String canonical = bookId + "|" + platform + "|" + eventKind + "|" + sourceId.strip();
            return mac.doFinal(canonical.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException failure) {
            throw new ApiException(ErrorCode.KEY_UNAVAILABLE);
        }
    }

    /** 指纹十六进制表示，仅用于测试与诊断。 */
    public String hex(byte[] bytes) {
        return bytes == null ? null : HexFormat.of().formatHex(bytes);
    }

    /** 指纹 Base64，仅用于本地调试。 */
    public String base64(byte[] bytes) {
        return bytes == null ? null : Base64.getEncoder().encodeToString(bytes);
    }
}
