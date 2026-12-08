package com.muqiu.managentcenter.finance.dto;

/** 交易列表与汇总的查询条件。 */
public record TransactionQuery(
        /** 月份 YYYY-MM，缺省为当前月。 */ String month,
        /** 交易时间下界，UTC ISO 8601。 */ String from,
        /** 交易时间上界（不含），UTC ISO 8601。 */ String to,
        /** 交易类型编码。 */ Integer type,
        /** 分类 ID，一级分类包含其二级分类。 */ String categoryId,
        /** 账户 ID，匹配转出或转入。 */ String accountId,
        /** 支付渠道 ID。 */ String channelId,
        /** 关键词，匹配商户与备注。 */ String keyword,
        /** 页码。 */ int page,
        /** 每页容量。 */ int size) {}
