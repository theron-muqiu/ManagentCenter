package com.muqiu.managentcenter.finance.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 新增退款请求，原支出由路径指定。 */
public record CreateRefundRequest(
        /** 幂等标识，同账本内唯一。 */ @NotBlank @Size(max = 64) String requestId,
        /** 退款金额，不得超过剩余可退金额。 */ @NotBlank @Size(max = 20) String amount,
        /** 退款到账账户 ID。 */ @NotBlank @Size(max = 19) String toAccountId,
        /** 退款时间，UTC ISO 8601。 */ @NotBlank @Size(max = 40) String occurredAt,
        /** 备注。 */ @Size(max = 200) String remark) {}
