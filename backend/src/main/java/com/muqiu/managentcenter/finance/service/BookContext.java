package com.muqiu.managentcenter.finance.service;

import java.time.ZoneId;

/** 当前登录账号的账本上下文，账本一律由登录身份推导，不接受客户端标识。 */
public record BookContext(
        /** 账本 ID。 */ long id,
        /** 账本名称。 */ String name,
        /** 币种，首版固定 CNY。 */ String currencyCode,
        /** 账本时区原始值。 */ String timezone,
        /** 账本时区，用于“当天”“所属月份”换算。 */ ZoneId zone) {}
