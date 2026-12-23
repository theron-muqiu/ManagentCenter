package com.muqiu.managentcenter.common.crypto;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.muqiu.managentcenter.common.ApiExceptionHandler;
import com.muqiu.managentcenter.common.ApiResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.SecureRandom;
import java.security.spec.MGF1ParameterSpec;
import java.util.Base64;
import java.util.UUID;
import javax.crypto.Cipher;
import javax.crypto.spec.OAEPParameterSpec;
import javax.crypto.spec.PSource;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.bind.annotation.*;

@WebMvcTest(useDefaultFilters = false)
@AutoConfigureMockMvc(addFilters = false)
@Import({ApiCryptoMvcConfiguration.class, ApiCryptoRequestAdvice.class, NonceReplayGuard.class, ApiCryptoKeys.class,
        ApiExceptionHandler.class, ApiCryptoResponseAdvice.class, ApiCryptoMvcTest.TestController.class,
        com.muqiu.managentcenter.system.controller.AuthController.class})
class ApiCryptoMvcTest {
    @Autowired MockMvc mvc;
    @Autowired com.fasterxml.jackson.databind.ObjectMapper mapper;
    @org.springframework.test.context.bean.override.mockito.MockitoBean
    com.muqiu.managentcenter.system.service.AuthService auth;
    private static KeyPair pair;
    private static final String MEDIA = ApiCryptoInterceptor.MEDIA_TYPE;

    /** 使用临时 RSA 密钥，不提交测试私钥。 */
    @DynamicPropertySource
    static void key(DynamicPropertyRegistry registry) throws GeneralSecurityException {
        var generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        pair = generator.generateKeyPair();
        registry.add("api.crypto.private-key-pkcs8-base64", () -> Base64.getEncoder().encodeToString(pair.getPrivate().getEncoded()));
    }

    /** 合法 POST 和 PUT 按原 DTO 绑定，重复请求不再进入业务。 */
    @Test
    void bindsAndRejectsReplay() throws Exception {
        Packet post = packet("POST", "/api/test", "{\"value\":\"正常\"}");
        mvc.perform(post.request()).andExpect(status().isOk()).andExpect(jsonPath("$.data").value("正常"));
        mvc.perform(post.request()).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value(40924));
        mvc.perform(packet("PUT", "/api/test", "{\"value\":\"updated\"}").request())
                .andExpect(status().isOk()).andExpect(jsonPath("$.data").value("updated"));
    }

    /** 未通过 AAD 校验的密文不占用 nonce；已受理的非法 JSON 不释放 nonce。 */
    @Test
    void bindsMetadataAndConsumesAuthenticatedInvalidJson() throws Exception {
        Packet valid = packet("POST", "/api/test", "{\"value\":\"demo\"}");
        mvc.perform(valid.request().with(request -> {
            request.removeHeader("nonce"); request.addHeader("nonce", UUID.randomUUID().toString()); return request;
        })).andExpect(status().isBadRequest());
        mvc.perform(valid.request()).andExpect(status().isOk());
        for (String text : new String[]{"{\"unexpected\":1}", "{\"value\":\"a\",\"value\":\"b\"}",
                "{\"value\":\"demo\"} {}", "{\"value\":\"\"}", "[]"}) {
            Packet invalid = packet("POST", "/api/test", text);
            mvc.perform(invalid.request()).andExpect(status().isBadRequest());
            mvc.perform(invalid.request()).andExpect(status().isConflict());
        }
    }

    /** 不接受降级、超限、重复头或向未标记接口发送加密请求。 */
    @Test
    void rejectsMalformedProtocolWithoutChangingOrdinaryRoute() throws Exception {
        mvc.perform(post("/api/test").contentType("application/json").content("{\"value\":\"demo\"}"))
                .andExpect(status().isBadRequest());
        Packet valid = packet("POST", "/api/test", "{\"value\":\"demo\"}");
        mvc.perform(valid.request().content("")).andExpect(status().isBadRequest());
        mvc.perform(valid.request().content("A".repeat(16_385))).andExpect(status().isPayloadTooLarge());
        mvc.perform(valid.request().header("timestamp", valid.timestamp())).andExpect(status().isBadRequest());
        mvc.perform(post("/api/ordinary").contentType(MEDIA).content(valid.body())).andExpect(status().isBadRequest());
        mvc.perform(post("/api/ordinary").contentType("application/json").content("{\"value\":\"demo\"}"))
                .andExpect(status().isOk());
    }

    /** 正式登录及业务错误都使用本次请求密钥，拒绝类错误保持安全明文。 */
    @Test
    void protectsLoginSuccessAndErrors() throws Exception {
        var user = new com.muqiu.managentcenter.system.vo.UserView("1", "demo", "Demo", null, null,
                1, false, "1", java.time.Instant.EPOCH, java.time.Instant.EPOCH, java.util.List.of());
        org.mockito.Mockito.when(auth.login(org.mockito.ArgumentMatchers.any()))
                .thenReturn(new com.muqiu.managentcenter.system.vo.LoginData(user, java.time.Instant.EPOCH, "fixture-only", "Bearer"))
                .thenThrow(new com.muqiu.managentcenter.common.ApiException(com.muqiu.managentcenter.common.ErrorCode.LOGIN_FAILED));
        String login = "{\"username\":\"demo\",\"password\":\"fixture\"}";
        for (int status : new int[]{200, 401, 400}) {
            Packet packet = packet("POST", "/api/auth/login", status == 400 ? "{}" : login);
            var result = mvc.perform(packet.request()).andExpect(status().is(status))
                    .andExpect(header().doesNotExist("encrypt-key")).andExpect(header().string("Cache-Control", "no-store"))
                    .andReturn().getResponse();
            byte[] reply = Base64.getDecoder().decode(mapper.readTree(result.getContentAsByteArray()).path("ciphertext").asText());
            byte[] iv = java.util.Arrays.copyOf(reply, 12);
            org.junit.jupiter.api.Assertions.assertEquals(0x80, (iv[0] ^ Base64.getDecoder().decode(packet.body())[0]) & 0x80);
            byte[] aad = String.join("\n", "MC-API-CRYPTO-V1", "RES", packet.method(), packet.path(), "" + packet.timestamp(),
                    packet.nonce().toString(), "" + status).getBytes(StandardCharsets.UTF_8);
            var plain = mapper.readTree(ApiCrypto.open(packet.key(), iv, aad, java.util.Arrays.copyOfRange(reply, 12, reply.length)));
            org.junit.jupiter.api.Assertions.assertEquals(status == 200 ? 0 : status == 401 ? 40102 : 40001, plain.path("code").asInt());
            if (status == 200) org.junit.jupiter.api.Assertions.assertEquals("fixture-only", plain.at("/data/token").asText());
            mvc.perform(packet.request()).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value(40924));
        }
    }

    /** 序列化失败时只返回通用安全错误，不尝试写业务对象。 */
    @Test
    void failsClosedIfBusinessResponseCannotBeSerialized() throws Exception {
        mvc.perform(packet("POST", "/api/broken", "{\"value\":\"demo\"}").request())
                .andExpect(status().isInternalServerError()).andExpect(jsonPath("$.code").value(50000))
                .andExpect(jsonPath("$.ciphertext").doesNotExist()).andExpect(jsonPath("$.data.issues").isEmpty());
    }

    /** 模拟 v1 客户端构造独立的请求报文。 */
    private static Packet packet(String method, String path, String text) throws Exception {
        var random = new SecureRandom();
        byte[] raw = random.generateSeed(32);
        byte[] iv = random.generateSeed(12);
        long timestamp = System.currentTimeMillis();
        var nonce = UUID.randomUUID();
        var rsa = Cipher.getInstance("RSA/ECB/OAEPPadding");
        rsa.init(Cipher.ENCRYPT_MODE, pair.getPublic(),
                new OAEPParameterSpec("SHA-256", "MGF1", MGF1ParameterSpec.SHA256, PSource.PSpecified.DEFAULT));
        var base64 = Base64.getEncoder();
        String wrapped = base64.encodeToString(rsa.doFinal(raw));
        byte[] aad = String.join("\n", "MC-API-CRYPTO-V1", "REQ", method, path, "" + timestamp, nonce.toString())
                .getBytes(StandardCharsets.UTF_8);
        byte[] cipher = ApiCrypto.seal(new SecretKeySpec(raw, "AES"), iv, aad, text.getBytes(StandardCharsets.UTF_8));
        byte[] joined = java.nio.ByteBuffer.allocate(iv.length + cipher.length).put(iv).put(cipher).array();
        return new Packet(method, path, timestamp, nonce, wrapped, base64.encodeToString(joined), new SecretKeySpec(raw, "AES"));
    }

    private record Packet(String method, String path, long timestamp, UUID nonce, String wrapped, String body, SecretKeySpec key) {
        /** 构造可独立使用的 MockMvc 请求。 */
        MockHttpServletRequestBuilder request() {
            return org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                    .request(org.springframework.http.HttpMethod.valueOf(method), path).contentType(MEDIA)
                    .accept("application/json").header("timestamp", timestamp).header("nonce", nonce.toString())
                    .header("encrypt-key", wrapped).content(body);
        }
    }

    @RestController
    static class TestController {
        /** 提供独立 POST/PUT 测试入口。 */
        @ApiEncrypt
        @RequestMapping(path = "/api/test", method = {RequestMethod.POST, RequestMethod.PUT})
        ApiResponse<String> protectedBody(@Valid @RequestBody TestBody body) { return ApiResponse.success(body.value()); }

        /** 模拟业务 JSON 无法序列化。 */
        @ApiEncrypt(response = true)
        @PostMapping("/api/broken")
        ApiResponse<Object> broken(@Valid @RequestBody TestBody body) {
            return ApiResponse.success(new Object() {
                public String getValue() { throw new IllegalStateException("fixture serialization failure"); }
            });
        }

        /** 普通 JSON 路由不改变协议。 */
        @PostMapping("/api/ordinary")
        ApiResponse<String> ordinary(@Valid @RequestBody TestBody body) { return ApiResponse.success(body.value()); }
    }

    record TestBody(/** 用于验证已有校验链的值。 */ @NotBlank String value) {}
}
