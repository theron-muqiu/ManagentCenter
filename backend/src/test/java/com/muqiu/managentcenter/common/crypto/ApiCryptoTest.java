package com.muqiu.managentcenter.common.crypto;

import static org.junit.jupiter.api.Assertions.*;

import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPairGenerator;
import java.security.SecureRandom;
import java.security.spec.MGF1ParameterSpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.spec.OAEPParameterSpec;
import javax.crypto.spec.PSource;
import org.junit.jupiter.api.Test;

class ApiCryptoTest {
    /** 使用运行时生成的密钥验证公钥推导及显式 OAEP/MGF1 参数。 */
    @Test
    void matchesPublishedSpkiAndVerifiesGcm() throws Exception {
        var generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        var pair = generator.generateKeyPair();
        var keys = new ApiCryptoKeys(Base64.getEncoder().encodeToString(pair.getPrivate().getEncoded()));
        String spkiBase64 = keys.publicPem().replace("-----BEGIN PUBLIC KEY-----", "")
                .replace("-----END PUBLIC KEY-----", "");
        var publicKey = KeyFactory.getInstance("RSA").generatePublic(
                new X509EncodedKeySpec(Base64.getMimeDecoder().decode(spkiBase64)));
        assertArrayEquals(pair.getPublic().getEncoded(), publicKey.getEncoded());
        var wrapper = Cipher.getInstance("RSA/ECB/OAEPPadding");
        var random = new SecureRandom();
        byte[] aes = random.generateSeed(32);
        wrapper.init(Cipher.ENCRYPT_MODE, publicKey,
                new OAEPParameterSpec("SHA-256", "MGF1", MGF1ParameterSpec.SHA256, PSource.PSpecified.DEFAULT));
        var secret = ApiCrypto.unwrapAesKey(keys.privateKey(), wrapper.doFinal(aes));
        assertArrayEquals(aes, secret.getEncoded());
        assertThrows(GeneralSecurityException.class,
                () -> ApiCrypto.unwrapAesKey(keys.privateKey(), wrapper.doFinal(new byte[16])));
        byte[] iv = random.generateSeed(12);
        byte[] body = {3, 4};
        byte[] aad = {5};
        byte[] ciphertext = ApiCrypto.seal(secret, iv, aad, body);
        assertArrayEquals(body, ApiCrypto.open(secret, iv, aad, ciphertext));
        assertThrows(GeneralSecurityException.class, () -> ApiCrypto.open(secret, iv, new byte[]{6}, ciphertext));
        ciphertext[0] ^= 1;
        assertThrows(GeneralSecurityException.class, () -> ApiCrypto.open(secret, iv, aad, ciphertext));
    }

    /** 与浏览器测试共享公开固定向量，验证 Java 输出能由 Web Crypto 解密。 */
    @Test
    void matchesWebCryptoResponseVector() throws Exception {
        byte[] secret = new byte[32];
        for (int i = 0; i < secret.length; i++) secret[i] = (byte) i;
        byte[] iv = java.util.HexFormat.of().parseHex("800102030405060708090a0b");
        var metadata = new ApiCryptoInterceptor.Metadata("POST", "/api/auth/login", 1730000000000L,
                java.util.UUID.fromString("d8ae1c70-d751-4925-b526-f1f5c9d5875c"), "", true);
        byte[] plain = "{\"code\":0,\"message\":\"success\",\"data\":null}".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        byte[] encrypted = ApiCrypto.seal(new javax.crypto.spec.SecretKeySpec(secret, "AES"), iv, metadata.aad(200), plain);
        byte[] packet = java.nio.ByteBuffer.allocate(iv.length + encrypted.length).put(iv).put(encrypted).array();
        assertEquals("gAECAwQFBgcICQoLUqie96OXb+bqP8Xa6OKb0tBl5dy7maSIxABrGo8U87jHTbN69by+rBF6b/luaOq1LWMhOfgipDFweQ==",
                Base64.getEncoder().encodeToString(packet));
    }

    /** 无效、缺省或非 2048 位部署密钥不产生可用快照。 */
    @Test
    void rejectsInvalidDeploymentKeysAndNonCanonicalBase64() throws Exception {
        assertThrows(IllegalStateException.class, () -> new ApiCryptoKeys(""));
        assertThrows(IllegalStateException.class, () -> new ApiCryptoKeys("not-a-key"));
        var generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(1024);
        byte[] der = generator.generateKeyPair().getPrivate().getEncoded();
        assertThrows(IllegalStateException.class, () -> new ApiCryptoKeys(Base64.getEncoder().encodeToString(der)));
        assertThrows(IllegalArgumentException.class, () -> ApiCrypto.decodeBase64("Zg"));
        assertThrows(IllegalArgumentException.class, () -> ApiCrypto.decodeBase64("Zh=="));
    }
}
