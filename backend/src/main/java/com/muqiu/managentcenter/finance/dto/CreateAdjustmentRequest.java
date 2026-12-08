package com.muqiu.managentcenter.finance.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** 新增账户调整请求，账户由路径指定。 */
public record CreateAdjustmentRequest(
        /** 幂等标识，同账本内唯一。 */ @NotBlank @Size(max = 64) String requestId,
        /** 调整方向 0 增加、1 减少。 */ @NotNull @Min(0) @Max(1) Integer direction,
        /** 调整金额，两位小数。 */ @NotBlank @Size(max = 20) String amount,
        /** 调整时间，UTC ISO 8601。 */ @NotBlank @Size(max = 40) String occurredAt,
        /** 调整原因。 */ @Size(max = 200) String remark) {}
