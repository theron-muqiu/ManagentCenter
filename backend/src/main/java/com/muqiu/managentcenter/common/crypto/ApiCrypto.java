package com.muqiu.managentcenter.common.crypto;

import java.security.GeneralSecurityException;
import java.security.PrivateKey;
import java.security.spec.MGF1ParameterSpec;
import java.util.Arrays;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.OAEPParameterSpec;
import javax.crypto.spec.PSource;
import javax.crypto.spec.SecretKeySpec;

/** 应用层密码学工具；密码学异常由调用层映射为固定错误，不对外暴露细节。 */
public final class ApiCrypto {
    static final int IV_BYTES = 12;
    static final int TAG_BYTES = 16;
    private static final int AES_BYTES = 32;
    private static final OAEPParameterSpec OAEP = new OAEPParameterSpec(
            "SHA-256", "MGF1", MGF1ParameterSpec.SHA256, PSource.PSpecified.DEFAULT);

    private ApiCrypto() {}

    /** 限定标准 Base64 的唯一表示，拒绝缺失填充及非规范尾位。 */
    static byte[] decodeBase64(String text) {
        byte[] bytes = Base64.getDecoder().decode(text);
        if (!Base64.getEncoder().encodeToString(bytes).equals(text)) {
            Arrays.fill(bytes, (byte) 0);
            throw new IllegalArgumentException("Base64 格式不合法");
        }
        return bytes;
    }

    /** 使用明确的 OAEP 参数解封 32 字节 AES 密钥，擦除临时原始字节。 */
    static SecretKey unwrapAesKey(PrivateKey privateKey, byte[] wrapped) throws GeneralSecurityException {
        if (wrapped.length != 256) throw new GeneralSecurityException("RSA 密文长度不合法");
        Cipher cipher = Cipher.getInstance("RSA/ECB/OAEPWithSHA-256AndMGF1Padding");
        cipher.init(Cipher.DECRYPT_MODE, privateKey, OAEP);
        byte[] raw = cipher.doFinal(wrapped);
        try {
            if (raw.length != AES_BYTES) throw new GeneralSecurityException("AES 密钥长度不合法");
            return new SecretKeySpec(raw, "AES");
        } finally {
            Arrays.fill(raw, (byte) 0);
        }
    }

    /** 验证 GCM 标签后返回业务明文字节。 */
    static byte[] open(SecretKey key, byte[] iv, byte[] aad, byte[] encrypted) throws GeneralSecurityException {
        if (encrypted.length < TAG_BYTES) throw new GeneralSecurityException("GCM 密文长度不合法");
        return gcm(Cipher.DECRYPT_MODE, key, iv, aad).doFinal(encrypted);
    }

    /** 加密业务明文字节，输出密文及附加的 128 位标签。 */
    static byte[] seal(SecretKey key, byte[] iv, byte[] aad, byte[] plaintext) throws GeneralSecurityException {
        return gcm(Cipher.ENCRYPT_MODE, key, iv, aad).doFinal(plaintext);
    }

    /** 每次操作创建独立 Cipher，并在处理负载前绑定认证元数据。 */
    private static Cipher gcm(int mode, SecretKey key, byte[] iv, byte[] aad) throws GeneralSecurityException {
        if (iv.length != IV_BYTES) throw new GeneralSecurityException("GCM IV 长度不合法");
        byte[] raw = key.getEncoded();
        try {
            if (!"AES".equals(key.getAlgorithm()) || raw == null || raw.length != AES_BYTES) {
                throw new GeneralSecurityException("AES 密钥不合法");
            }
        } finally {
            if (raw != null) Arrays.fill(raw, (byte) 0);
        }
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(mode, key, new GCMParameterSpec(128, iv));
        cipher.updateAAD(aad);
        return cipher;
    }
}
