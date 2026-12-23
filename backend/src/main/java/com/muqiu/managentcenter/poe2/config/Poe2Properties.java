package com.muqiu.managentcenter.poe2.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** PoE2 远程展示与数据中心配置。 */
@ConfigurationProperties(prefix = "poe2")
public record Poe2Properties(
        String ingestToken,
        String currencyRateUrl,
        long rateCacheTtlMinutes) {

    public Poe2Properties {
        if (currencyRateUrl == null || currencyRateUrl.isBlank()) {
            currencyRateUrl = "https://poecurrency.top/api/summary?version=2";
        }
        if (rateCacheTtlMinutes <= 0) {
            rateCacheTtlMinutes = 60L;
        }
    }
}
