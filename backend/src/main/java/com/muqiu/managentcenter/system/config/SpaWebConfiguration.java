package com.muqiu.managentcenter.system.config;

import java.util.List;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** 将 Vue Router 的页面入口转发给打包后的静态首页。 */
@Configuration
public class SpaWebConfiguration implements WebMvcConfigurer {
    static final List<String> PAGE_ROUTES = List.of(
            "/", "/login", "/system/users", "/system/roles", "/audit/operations", "/audit/logins",
            "/finance", "/finance/stats", "/finance/imports", "/finance/details", "/poe2/tablets",
            "/unavailable", "/forbidden");

    @Override
    public void addViewControllers(ViewControllerRegistry registry) {
        for (String route : PAGE_ROUTES) {
            registry.addViewController(route).setViewName("forward:/index.html");
        }
        registry.addViewController("/public").setViewName("forward:/public/index.html");
        registry.addViewController("/public/").setViewName("forward:/public/index.html");
    }
}
