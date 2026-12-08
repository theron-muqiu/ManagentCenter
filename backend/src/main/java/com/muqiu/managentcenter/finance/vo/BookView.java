package com.muqiu.managentcenter.finance.vo;

/** 账本对外视图。 */
public record BookView(
        /** 账本 ID。 */ String id,
        /** 账本名称。 */ String name,
        /** 币种代码。 */ String currencyCode,
        /** 账本时区。 */ String timezone) {}
