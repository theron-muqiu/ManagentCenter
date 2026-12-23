package com.muqiu.managentcenter.common.crypto;

import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.muqiu.managentcenter.common.ApiExceptionHandler;
import com.muqiu.managentcenter.poe2.config.Poe2Properties;
import com.muqiu.managentcenter.system.config.SecurityConfiguration;
import com.muqiu.managentcenter.system.repository.PermissionRepository;
import com.muqiu.managentcenter.system.repository.UserRepository;
import com.muqiu.managentcenter.system.security.RedisTokenStore;
import java.security.GeneralSecurityException;
import java.security.KeyPairGenerator;
import java.util.Base64;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(useDefaultFilters = false)
@Import({SecurityConfiguration.class, PublicKeyController.class, ApiCryptoKeys.class, ApiExceptionHandler.class})
class PublicKeySecurityTest {
    @Autowired MockMvc mvc;
    @MockitoBean RedisTokenStore tokens;
    @MockitoBean UserRepository users;
    @MockitoBean PermissionRepository permissions;
    @MockitoBean Poe2Properties poe2Properties;

    /** 只注入运行时生成的测试私钥。 */
    @DynamicPropertySource
    static void key(DynamicPropertyRegistry registry) throws GeneralSecurityException {
        var generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        String privateKey = Base64.getEncoder().encodeToString(generator.generateKeyPair().getPrivate().getEncoded());
        registry.add("api.crypto.private-key-pkcs8-base64", () -> privateKey);
    }

    /** 只有精确 GET 匿名可用，且不回显请求或密钥配置。 */
    @Test
    void allowsOnlyExactGetAndPublishesPublicPem() throws Exception {
        mvc.perform(get("/api/public-key"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(content().contentTypeCompatibleWith("application/x-pem-file"))
                .andExpect(content().string(startsWith("-----BEGIN PUBLIC KEY-----\n")));
        mvc.perform(head("/api/public-key")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/public-key")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/public-key?filter=value")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/public-key").content("not-allowed")).andExpect(status().isBadRequest());
        mvc.perform(put("/api/auth/password").contentType(ApiCryptoInterceptor.MEDIA_TYPE).content("AAAA"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value(40101));
    }
}
