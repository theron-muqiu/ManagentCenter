package com.muqiu.managentcenter.finance.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** 修改交易请求，允许变更交易类型。 */
public record UpdateTransactionRequest(
        /** 并发修订号。 */ @NotBlank @Size(max = 19) String version,
        /** 目标交易类型 0～4。 */ @NotNull @Min(0) @Max(4) Integer type,
        /** 金额，两位小数。 */ @NotBlank @Size(max = 20) String amount,
        /** 分类 ID，收入与支出必填。 */ @Size(max = 19) String categoryId,
        /** 转出账户 ID。 */ @Size(max = 19) String fromAccountId,
        /** 转入账户 ID。 */ @Size(max = 19) String toAccountId,
        /** 支付渠道 ID，收入与支出必填。 */ @Size(max = 19) String channelId,
        /** 退款关联的原支出 ID。 */ @Size(max = 19) String relatedTransactionId,
        /** 交易时间，UTC ISO 8601。 */ @NotBlank @Size(max = 40) String occurredAt,
        /** 商户。 */ @Size(max = 128) String merchant,
        /** 备注。 */ @Size(max = 200) String remark) {}
