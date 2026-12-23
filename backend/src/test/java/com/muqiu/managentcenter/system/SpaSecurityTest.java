package com.muqiu.managentcenter.system;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.muqiu.managentcenter.common.ApiExceptionHandler;
import com.muqiu.managentcenter.poe2.config.Poe2Properties;
import com.muqiu.managentcenter.system.config.SecurityConfiguration;
import com.muqiu.managentcenter.system.config.SpaWebConfiguration;
import com.muqiu.managentcenter.system.repository.PermissionRepository;
import com.muqiu.managentcenter.system.repository.UserRepository;
import com.muqiu.managentcenter.system.security.RedisTokenStore;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(useDefaultFilters = false)
@Import({SecurityConfiguration.class, SpaWebConfiguration.class, ApiExceptionHandler.class})
class SpaSecurityTest {
    @Autowired MockMvc mvc;
    @MockitoBean RedisTokenStore tokens;
    @MockitoBean UserRepository users;
    @MockitoBean PermissionRepository permissions;
    @MockitoBean Poe2Properties poe2Properties;

    @Test
    void anonymousBrowserCanLoadSpaRoutes() throws Exception {
        mvc.perform(get("/")).andExpect(status().isOk()).andExpect(forwardedUrl("/index.html"));
        mvc.perform(get("/finance/details")).andExpect(status().isOk()).andExpect(forwardedUrl("/index.html"));
        mvc.perform(get("/public")).andExpect(status().isOk()).andExpect(forwardedUrl("/public/index.html"));
        mvc.perform(get("/public/")).andExpect(status().isOk()).andExpect(forwardedUrl("/public/index.html"));
    }

    @Test
    void missingStaticAssetKeepsNotFoundStatus() throws Exception {
        mvc.perform(get("/assets/missing.js")).andExpect(status().isNotFound());
        mvc.perform(get("/favicon.ico")).andExpect(status().isNotFound());
        mvc.perform(get("/public/assets/missing.js")).andExpect(status().isNotFound());
    }

    @Test
    void anonymousApiRequestsStillRequireAuthentication() throws Exception {
        mvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value(40101));
    }
}
