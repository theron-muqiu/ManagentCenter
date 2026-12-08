package com.muqiu.managentcenter.finance.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 新增转账请求。 */
public record CreateTransferRequest(
        /** 幂等标识，同账本内唯一。 */ @NotBlank @Size(max = 64) String requestId,
        /** 转账金额，两位小数。 */ @NotBlank @Size(max = 20) String amount,
        /** 转出账户 ID。 */ @NotBlank @Size(max = 19) String fromAccountId,
        /** 转入账户 ID，不得与转出账户相同。 */ @NotBlank @Size(max = 19) String toAccountId,
        /** 转账时间，UTC ISO 8601。 */ @NotBlank @Size(max = 40) String occurredAt,
        /** 备注。 */ @Size(max = 200) String remark) {}
