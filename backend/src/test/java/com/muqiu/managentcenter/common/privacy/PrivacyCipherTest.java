package com.muqiu.managentcenter.common.privacy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.muqiu.managentcenter.common.ApiException;
import com.muqiu.managentcenter.common.ErrorCode;
import java.security.SecureRandom;
import java.util.Base64;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** 开发密钥供应下的加密、AAD 绑定与篡改拒绝，密钥随机生成且不落盘。 */
class PrivacyCipherTest {
    /** 独立加密密钥（合成）。 */
    private static final String ENC_KEY = Base64.getEncoder().encodeToString(new byte[32]);
    /** 独立 HMAC 密钥（合成，全零便于区分用途）。 */
    private static final String HMAC_KEY = Base64.getEncoder().encodeToString(java.util.Arrays.copyOf(
            new byte[] {(byte) 0xFF}, 32));
    private PrivacyCipher cipher;
    private SourceFingerprint fingerprints;

    @BeforeEach
    void setUp() {
        SecureRandom random = new SecureRandom();
        byte[] encryption = new byte[32];
        byte[] hmac = new byte[32];
        random.nextBytes(encryption);
        random.nextBytes(hmac);
        PrivacyKeyProvider keys = new PrivacyKeyProvider("dev", Base64.getEncoder().encodeToString(encryption),
                Base64.getEncoder().encodeToString(hmac));
        cipher = new PrivacyCipher(keys);
        fingerprints = new SourceFingerprint(keys);
    }

    @Test
    void roundTripAndAadBinding() {
        byte[] sealed = cipher.encrypt("样例商户", "1|2|3|merchant");
        assertNotEquals("样例商户", new String(sealed, java.nio.charset.StandardCharsets.UTF_8));
        assertEquals("样例商户", cipher.decrypt(sealed, "1|2|3|merchant"));
        assertThrows(ApiException.class, () -> cipher.decrypt(sealed, "1|2|4|merchant"));
    }

    @Test
    void tamperedCiphertextIsRejected() {
        byte[] sealed = cipher.encrypt("备注", "aad");
        sealed[sealed.length - 1] ^= 1;
        ApiException failure = assertThrows(ApiException.class, () -> cipher.decrypt(sealed, "aad"));
        assertEquals(ErrorCode.KEY_UNAVAILABLE.code(), failure.error().code());
    }

    @Test
    void envelopeVersionAndKeyVersionAreRecordedAndChecked() {
        byte[] payload = cipher.encrypt("合成内容", "aad-1");
        // 两个字节信封头：格式版本 + 密钥版本。
        assertThat(payload[0]).isNotZero();
        assertThat(payload[1]).isEqualTo((byte) 1);
        // 信封版本被篡改必须拒绝，而不是尝试解密。
        payload[0] = (byte) (payload[0] + 1);
        assertThatThrownBy(() -> cipher.decrypt(payload, "aad-1")).isInstanceOf(ApiException.class)
                .extracting(error -> ((ApiException) error).error())
                .isEqualTo(ErrorCode.KEY_UNAVAILABLE);
    }

    @Test
    void unknownKeyVersionFailsClosedInsteadOfDecrypting() {
        byte[] payload = cipher.encrypt("合成内容", "aad-ver");
        // 把密钥版本改成 2：当前实现只有 v1，必须失败关闭而不是用错密钥硬解。
        payload[1] = (byte) 2;
        assertThatThrownBy(() -> cipher.decrypt(payload, "aad-ver")).isInstanceOf(ApiException.class)
                .extracting(error -> ((ApiException) error).error())
                .isEqualTo(ErrorCode.KEY_UNAVAILABLE);
        // 供应商层同样拒绝未知版本。
        var keys = new PrivacyKeyProvider("dev", ENC_KEY, HMAC_KEY);
        assertThatThrownBy(() -> keys.require(PrivacyKeyProvider.Use.ENCRYPTION, 2))
                .isInstanceOf(ApiException.class);
        assertThat(keys.require(PrivacyKeyProvider.Use.ENCRYPTION, 1)).isNotNull();
    }

    @Test
    void wrongLengthKeyIsRejectedNotTruncated() {
        var weak = new PrivacyCipher(new PrivacyKeyProvider("dev",
                java.util.Base64.getEncoder().encodeToString(new byte[16]),
                java.util.Base64.getEncoder().encodeToString(new byte[32])));
        assertThatThrownBy(() -> weak.encrypt("合成内容", "aad"))
                .isInstanceOf(ApiException.class)
                .extracting(error -> ((ApiException) error).error())
                .isEqualTo(ErrorCode.KEY_UNAVAILABLE);
    }

    @Test
    void unknownProviderIsRejected() {
        var kms = new PrivacyCipher(new PrivacyKeyProvider("aws-kms", "inline-key", "inline-hmac"));
        assertThatThrownBy(() -> kms.encrypt("合成内容", "aad"))
                .isInstanceOf(ApiException.class)
                .extracting(error -> ((ApiException) error).error())
                .isEqualTo(ErrorCode.KEY_UNAVAILABLE);
    }

    @Test
    void separatePurposeKeysAreNotInterchangeable() {
        // 用 HMAC 用途的密钥当作加密密钥必须失败：用途隔离不靠命名约定。
        var swapped = new PrivacyCipher(new PrivacyKeyProvider("dev", HMAC_KEY, HMAC_KEY));
        byte[] payload = swapped.encrypt("合成内容", "aad");
        var other = new PrivacyCipher(new PrivacyKeyProvider("dev", ENC_KEY, ENC_KEY));
        assertThatThrownBy(() -> other.decrypt(payload, "aad")).isInstanceOf(ApiException.class);
    }

    @Test
    void fingerprintIsDeterministicAndKeyed() {
        byte[] first = fingerprints.of(1, 1, 1, "SYN-1");
        byte[] second = fingerprints.of(1, 1, 1, "SYN-1");
        assertEquals(fingerprints.hex(first), fingerprints.hex(second));
        assertNotEquals(fingerprints.hex(first), fingerprints.hex(fingerprints.of(2, 1, 1, "SYN-1")));
        assertEquals(null, fingerprints.of(1, 1, 1, " "));
    }

    @Test
    void missingKeyFailsClosed() {
        PrivacyKeyProvider empty = new PrivacyKeyProvider("dev", "", "");
        PrivacyCipher broken = new PrivacyCipher(empty);
        ApiException failure = assertThrows(ApiException.class, () -> broken.encrypt("x", "aad"));
        assertEquals(ErrorCode.KEY_UNAVAILABLE.code(), failure.error().code());
    }
}
