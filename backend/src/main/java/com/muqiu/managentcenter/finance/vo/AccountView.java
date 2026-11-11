package com.muqiu.managentcenter.finance.vo;

import java.time.Instant;

/** 账户对外视图，当前余额由流水实时推导。 */
public record AccountView(
        /** 账户 ID。 */ String id,
        /** 账户名称。 */ String name,
        /** 账户类型编码。 */ int accountType,
        /** 初始余额。 */ String openingBalance,
        /** 初始余额基准时间。 */ Instant openingBalanceAt,
        /** 当前余额。 */ String currentBalance,
        /** 图标标识。 */ String icon,
        /** 展示颜色。 */ String color,
        /** 排序值。 */ int sortOrder,
        /** 备注。 */ String remark,
        /** 启用状态。 */ int status,
        /** 并发修订号。 */ String version) {}
