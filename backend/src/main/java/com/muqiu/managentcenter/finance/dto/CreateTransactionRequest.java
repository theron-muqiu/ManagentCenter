package com.muqiu.managentcenter.finance.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** 新增收入或支出请求。 */
public record CreateTransactionRequest(
        /** 幂等标识，同账本内唯一。 */ @NotBlank @Size(max = 64) String requestId,
        /** 交易类型 0 收入、1 支出。 */ @NotNull @Min(0) @Max(1) Integer type,
        /** 金额，两位小数。 */ @NotBlank @Size(max = 20) String amount,
        /** 分类 ID。 */ @NotBlank @Size(max = 19) String categoryId,
        /** 账户 ID，收入为转入账户、支出为转出账户。 */ @NotBlank @Size(max = 19) String accountId,
        /** 支付渠道 ID。 */ @NotBlank @Size(max = 19) String channelId,
        /** 交易时间，UTC ISO 8601。 */ @NotBlank @Size(max = 40) String occurredAt,
        /** 商户（非必填）。 */ @Size(max = 128) String merchant,
        /** 备注（非必填）。 */ @Size(max = 200) String remark) {}
