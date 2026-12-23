package com.muqiu.managentcenter.system;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.SecureRandom;
import java.security.spec.MGF1ParameterSpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Arrays;
import java.util.Base64;
import java.util.UUID;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.OAEPParameterSpec;
import javax.crypto.spec.PSource;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/** 完整集成测试通过线上公钥和协议登录，保留原业务断言。 */
final class EncryptedLoginFixture {
    private static final String PATH = "/api/auth/login";
    private static final SecureRandom RANDOM = new SecureRandom();

    private EncryptedLoginFixture() {}

    /** 使用真实 MVC 获取公钥并完成一次独立的加密交换。 */
    static Reply login(MockMvc mvc, ObjectMapper mapper, String body, int expectedStatus) throws Exception {
        String pem = mvc.perform(get("/api/public-key")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        byte[] spki = Base64.getMimeDecoder().decode(pem.replace("-----BEGIN PUBLIC KEY-----", "").replace("-----END PUBLIC KEY-----", ""));
        var publicKey = KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(spki));
        byte[] raw = new byte[32];
        byte[] iv = new byte[12];
        RANDOM.nextBytes(raw);
        RANDOM.nextBytes(iv);
        try {
            var key = new SecretKeySpec(raw, "AES");
            var rsa = Cipher.getInstance("RSA/ECB/OAEPPadding");
            rsa.init(Cipher.ENCRYPT_MODE, publicKey,
                    new OAEPParameterSpec("SHA-256", "MGF1", MGF1ParameterSpec.SHA256, PSource.PSpecified.DEFAULT));
            String wrapped = Base64.getEncoder().encodeToString(rsa.doFinal(raw));
            long timestamp = System.currentTimeMillis();
            String nonce = UUID.randomUUID().toString();
            String metadata = "\nPOST\n" + PATH + "\n" + timestamp + "\n" + nonce;
            var gcm = Cipher.getInstance("AES/GCM/NoPadding");
            gcm.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(128, iv));
            gcm.updateAAD(("MC-API-CRYPTO-V1\nREQ" + metadata).getBytes(StandardCharsets.UTF_8));
            byte[] cipher = gcm.doFinal(body.getBytes(StandardCharsets.UTF_8));
            String packet = Base64.getEncoder().encodeToString(ByteBuffer.allocate(12 + cipher.length).put(iv).put(cipher).array());
            var result = mvc.perform(post(PATH).accept("application/json")
                    .contentType("application/vnd.managementcenter.crypto-v1").header("timestamp", timestamp)
                    .header("nonce", nonce).header("encrypt-key", wrapped).content(packet)).andExpect(status().is(expectedStatus)).andReturn();
            byte[] reply = Base64.getDecoder().decode(mapper.readTree(result.getResponse().getContentAsByteArray()).required("ciphertext").asText());
            gcm.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, Arrays.copyOf(reply, 12)));
            gcm.updateAAD(("MC-API-CRYPTO-V1\nRES" + metadata + "\n" + expectedStatus).getBytes(StandardCharsets.UTF_8));
            return new Reply(result, mapper.readTree(gcm.doFinal(reply, 12, reply.length - 12)));
        } finally {
            Arrays.fill(raw, (byte) 0);
        }
    }

    record Reply(/** 原响应及审计标识。 */ MvcResult wire, /** 验证完整性后的业务响应。 */ JsonNode body) {}
}
