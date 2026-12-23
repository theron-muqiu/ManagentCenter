package com.muqiu.managentcenter.system.config;

import com.muqiu.managentcenter.common.ApiErrorWriter;
import com.muqiu.managentcenter.common.ErrorCode;
import com.muqiu.managentcenter.poe2.config.Poe2Properties;
import com.muqiu.managentcenter.system.repository.PermissionRepository;
import com.muqiu.managentcenter.system.repository.UserRepository;
import com.muqiu.managentcenter.system.security.RbacAuthorizationManager;
import com.muqiu.managentcenter.system.security.RedisTokenStore;
import com.muqiu.managentcenter.system.security.TokenAuthenticationFilter;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.DispatcherType;
import org.springframework.context.annotation.*;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;

/** 显式无状态 Bearer 安全链；认证/权限错误与业务错误共用同一响应契约。 */
@Configuration
public class SecurityConfiguration {
    /** 定义认证、默认拒绝和统一错误响应，禁用浏览器自动认证方式。 */
    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, RedisTokenStore tokens, UserRepository users,
            PermissionRepository permissions, ObjectMapper mapper, Poe2Properties poe2Properties) throws Exception {
        String[] pageRoutes = SpaWebConfiguration.PAGE_ROUTES.toArray(String[]::new);
        http.csrf(csrf -> csrf.disable()).formLogin(form -> form.disable()).httpBasic(basic -> basic.disable())
                .logout(logout -> logout.disable()).requestCache(cache -> cache.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .headers(headers -> headers
                    .referrerPolicy(policy -> policy.policy(ReferrerPolicy.NO_REFERRER))
                    .contentSecurityPolicy(policy -> policy.policyDirectives(
                        "default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; "
                        + "img-src 'self' data:; font-src 'self' data:; connect-src 'self'; "
                        + "frame-ancestors 'none'; base-uri 'self'; form-action 'self'")))
                .authorizeHttpRequests(auth -> auth
                    .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                    .requestMatchers(HttpMethod.GET, pageRoutes).permitAll()
                    .requestMatchers(HttpMethod.HEAD, pageRoutes).permitAll()
                    .requestMatchers(HttpMethod.GET, "/index.html", "/favicon.ico", "/assets/**").permitAll()
                    .requestMatchers(HttpMethod.HEAD, "/index.html", "/favicon.ico", "/assets/**").permitAll()
                    .requestMatchers(HttpMethod.GET, "/public", "/public/", "/public/index.html", "/public/assets/**").permitAll()
                    .requestMatchers(HttpMethod.HEAD, "/public", "/public/", "/public/index.html", "/public/assets/**").permitAll()
                    .anyRequest().access(new RbacAuthorizationManager()))
                .exceptionHandling(errors -> errors
                    .authenticationEntryPoint((request, response, exception) ->
                        ApiErrorWriter.write(mapper, request, response, ErrorCode.UNAUTHENTICATED))
                    .accessDeniedHandler((request, response, exception) ->
                        ApiErrorWriter.write(mapper, request, response, ErrorCode.FORBIDDEN)))
                .addFilterBefore(new TokenAuthenticationFilter(tokens, users, permissions, mapper, poe2Properties.ingestToken()), UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }
}
