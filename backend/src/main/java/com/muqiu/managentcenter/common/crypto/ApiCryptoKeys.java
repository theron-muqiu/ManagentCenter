package com.muqiu.managentcenter.common.crypto;

import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.RSAPublicKeySpec;
import java.util.Arrays;
import java.util.Base64;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** 启动时从外部装载独立的报文加密密钥，应用不内置备用密钥。 */
@Component
public class ApiCryptoKeys {
    private final PrivateKey privateKey;
    private final String publicPem;

    /** 从同一私钥导出公钥，避免部署配置不匹配。 */
    public ApiCryptoKeys(@Value("${api.crypto.private-key-pkcs8-base64}") String encoded) {
        byte[] der = null;
        try {
            der = ApiCrypto.decodeBase64(encoded);
            KeyFactory rsa = KeyFactory.getInstance("RSA");
            if (!(rsa.generatePrivate(new PKCS8EncodedKeySpec(der)) instanceof RSAPrivateCrtKey key)
                    || key.getModulus().bitLength() != 2048) {
                throw new GeneralSecurityException("需要 RSA-2048 CRT 私钥");
            }
            privateKey = key;
            byte[] publicDer = rsa.generatePublic(new RSAPublicKeySpec(key.getModulus(), key.getPublicExponent())).getEncoded();
            publicPem = "-----BEGIN PUBLIC KEY-----\n" + Base64.getMimeEncoder(64, new byte[]{'\n'}).encodeToString(publicDer)
                    + "\n-----END PUBLIC KEY-----\n";
        } catch (GeneralSecurityException | IllegalArgumentException exception) {
            throw new IllegalStateException("报文加密私钥配置无效：需要 Base64 编码的 RSA-2048 PKCS#8 DER");
        } finally {
            if (der != null) Arrays.fill(der, (byte) 0);
        }
    }

    /** 私钥仅供同包入站解封使用。 */
    PrivateKey privateKey() { return privateKey; }

    /** 仅返回可公开的 SPKI PEM。 */
    String publicPem() { return publicPem; }
}
