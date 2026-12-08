package com.muqiu.managentcenter.finance.vo;

import java.time.Instant;

/** 账户详情，含分类型金额构成。 */
public record AccountDetail(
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
        /** 并发修订号。 */ String version,
        /** 收入总额。 */ String incomeTotal,
        /** 支出总额。 */ String expenseTotal,
        /** 转入总额。 */ String transferInTotal,
        /** 转出总额。 */ String transferOutTotal,
        /** 退款到账总额。 */ String refundTotal,
        /** 调整增加总额。 */ String adjustmentInTotal,
        /** 调整减少总额。 */ String adjustmentOutTotal) {

    /** 提取账户基础视图，供列表与变更结果复用。 */
    public AccountView toView() {
        return new AccountView(id, name, accountType, openingBalance, openingBalanceAt, currentBalance,
                icon, color, sortOrder, remark, status, version);
    }
}
