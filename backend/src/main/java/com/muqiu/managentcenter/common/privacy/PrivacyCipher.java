package com.muqiu.managentcenter.common.privacy;

import com.muqiu.managentcenter.common.ApiException;
import com.muqiu.managentcenter.common.ErrorCode;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import org.springframework.stereotype.Component;

/** AES-256-GCM 信封加密：版本号 + 12 字节随机 nonce + 密文与认证标签。 */
@Component
public class PrivacyCipher {
    /** 当前信封格式版本。 */
    private static final byte VERSION = 1;
    /** nonce 长度。 */
    private static final int NONCE = 12;
    /** GCM 认证标签位数。 */
    private static final int TAG_BITS = 128;
    /** 安全随机源。 */
    private static final SecureRandom RANDOM = new SecureRandom();
    /** 密钥供应。 */
    private final PrivacyKeyProvider keys;

    /** 注入密钥供应。 */
    public PrivacyCipher(PrivacyKeyProvider keys) {
        this.keys = keys;
    }

    /** 加密 UTF-8 文本；AAD 绑定字段与账本，禁止跨上下文解密。 */
    public byte[] encrypt(String plaintext, String aad) {
        if (plaintext == null) return null;
        try {
            byte[] nonce = new byte[NONCE];
            RANDOM.nextBytes(nonce);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, keys.require(PrivacyKeyProvider.Use.ENCRYPTION),
                    new GCMParameterSpec(TAG_BITS, nonce));
            cipher.updateAAD(aad.getBytes(StandardCharsets.UTF_8));
            byte[] sealed = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
            return ByteBuffer.allocate(2 + NONCE + sealed.length).put(VERSION).put((byte) 1)
                    .put(nonce).put(sealed).array();
        } catch (GeneralSecurityException failure) {
            throw new ApiException(ErrorCode.KEY_UNAVAILABLE);
        }
    }

    /** 解密 UTF-8 文本；密文损坏或 AAD 不匹配一律拒绝。 */
    public String decrypt(byte[] payload, String aad) {
        if (payload == null) return null;
        if (payload.length <= 2 + NONCE || payload[0] != VERSION) throw new ApiException(ErrorCode.KEY_UNAVAILABLE);
        // 密钥版本必须与可用版本一致：未知版本失败关闭，不尝试用当前密钥硬解。
        int keyVersion = payload[1] & 0xFF;
        if (keyVersion != PrivacyKeyProvider.CURRENT_KEY_VERSION) throw new ApiException(ErrorCode.KEY_UNAVAILABLE);
        try {
            byte[] nonce = new byte[NONCE];
            System.arraycopy(payload, 2, nonce, 0, NONCE);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, keys.require(PrivacyKeyProvider.Use.ENCRYPTION),
                    new GCMParameterSpec(TAG_BITS, nonce));
            cipher.updateAAD(aad.getBytes(StandardCharsets.UTF_8));
            byte[] plain = cipher.doFinal(payload, 2 + NONCE, payload.length - 2 - NONCE);
            return new String(plain, StandardCharsets.UTF_8);
        } catch (GeneralSecurityException failure) {
            throw new ApiException(ErrorCode.KEY_UNAVAILABLE);
        }
    }
}
