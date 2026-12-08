package com.muqiu.managentcenter.common.privacy;

import com.muqiu.managentcenter.common.ApiException;
import com.muqiu.managentcenter.common.ErrorCode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 隐私密钥供应。开发环境从 docker secret 文件读取，文件不进入仓库/配置/数据库；
 * 生产必须替换为外部 KMS 工作负载身份实现。缺失、不可读或长度不符时按 KEY_UNAVAILABLE 失败关闭。
 */
@Component
public class PrivacyKeyProvider {
    /** 密钥用途。 */
    public enum Use { ENCRYPTION, FINGERPRINT }

    /** 当前供应方式，仅 dev 可用。 */
    private final String provider;
    /** 加密密钥引用（文件路径或测试内联值）。 */
    private final String encryptionRef;
    /** 盲索引密钥引用。 */
    private final String fingerprintRef;
    /** 轮换目标指纹密钥引用（可选）。 */
    private final String nextFingerprintRef;

    /** 注入开发环境配置。显式标注注入点：本类另有测试构造器。 */
    @org.springframework.beans.factory.annotation.Autowired
    public PrivacyKeyProvider(@Value("${privacy.provider:dev}") String provider,
            @Value("${privacy.dev-key-file:}") String encryptionRef,
            @Value("${privacy.dev-hmac-key-file:}") String fingerprintRef) {
        this(provider, encryptionRef, fingerprintRef, null);
    }

    /** 指定轮换目标密钥的构造（测试与发布流程使用）。 */
    public PrivacyKeyProvider(String provider, String encryptionRef, String fingerprintRef, String nextFingerprintRef) {
        this.provider = provider;
        this.encryptionRef = encryptionRef;
        this.fingerprintRef = fingerprintRef;
        this.nextFingerprintRef = nextFingerprintRef;
    }

    /** 当前可用密钥版本；多版本并存解密尚未实现。 */
    public static final int CURRENT_KEY_VERSION = 1;

    /** 返回指定用途的当前密钥；不可用即失败关闭。 */
    public SecretKey require(Use use) {
        return require(use, CURRENT_KEY_VERSION);
    }

    /** 按版本取密钥：未知版本失败关闭，避免拿错密钥硬解。 */
    public SecretKey require(Use use, int keyVersion) {
        if (keyVersion != CURRENT_KEY_VERSION) throw new ApiException(ErrorCode.KEY_UNAVAILABLE);
        if (!"dev".equalsIgnoreCase(provider)) throw new ApiException(ErrorCode.KEY_UNAVAILABLE);
        String ref = use == Use.ENCRYPTION ? encryptionRef : fingerprintRef;
        String cacheKey = use + "|" + keyVersion + "|" + ref;
        SecretKey cached = cache.get(cacheKey);
        if (cached != null) return cached;
        try {
            byte[] raw = Base64.getDecoder().decode(resolve(ref));
            if (raw.length != 32) throw new IllegalArgumentException("key length");
            SecretKey key = new SecretKeySpec(raw, use == Use.ENCRYPTION ? "AES" : "HmacSHA256");
            // 缓存只保留内存中的 SecretKey，不保留原始字节。
            cache.put(cacheKey, key);
            return key;
        } catch (RuntimeException invalid) {
            throw new ApiException(ErrorCode.KEY_UNAVAILABLE);
        }
    }

    /** 文件引用必须可读；测试内联值视为 Base64。 */
    private String resolve(String ref) {
        if (ref == null || ref.isBlank()) throw new IllegalArgumentException("key missing");
        if (ref.startsWith("file:")) {
            try {
                return Files.readString(Path.of(ref.substring("file:".length()))).strip();
            } catch (java.io.IOException unreadable) {
                throw new IllegalArgumentException("key unreadable", unreadable);
            }
        }
        return ref;
    }

    /** 已解析密钥缓存：Base64 解码与 SecretKeySpec 构造在逐行加密时成本可观。 */
    private final java.util.Map<String, SecretKey> cache = new java.util.concurrent.ConcurrentHashMap<>();

    /** 轮换目标指纹密钥；未配置或不可用时返回 null。 */
    public SecretKey requireNextFingerprint() {
        if (!"dev".equalsIgnoreCase(provider)) throw new ApiException(ErrorCode.KEY_UNAVAILABLE);
        try {
            byte[] raw = Base64.getDecoder().decode(resolve(nextFingerprintRef));
            if (raw.length != 32) throw new IllegalArgumentException("key length");
            return new SecretKeySpec(raw, "HmacSHA256");
        } catch (RuntimeException invalid) {
            return null;
        }
    }

    /** 当前是否为开发环境供应。 */
    public boolean isDev() {
        return "dev".equalsIgnoreCase(provider);
    }
}
