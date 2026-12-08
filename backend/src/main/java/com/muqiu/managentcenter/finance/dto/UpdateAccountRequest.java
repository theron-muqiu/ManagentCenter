package com.muqiu.managentcenter.finance.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** 修改账户请求，整体替换可编辑资料。 */
public record UpdateAccountRequest(
        /** 并发修订号。 */ @NotBlank @Size(max = 19) String version,
        /** 账户名称，同账本内唯一。 */ @NotBlank @Size(max = 64) String name,
        /** 账户类型编码 0～3。 */ @NotNull @Min(0) @Max(3) Integer accountType,
        /** 初始余额，两位小数且不小于 0。 */ @NotBlank @Size(max = 20) String openingBalance,
        /** 初始余额基准时间，UTC ISO 8601。 */ @NotBlank @Size(max = 40) String openingBalanceAt,
        /** 图标标识。 */ @Size(max = 64) String icon,
        /** 展示颜色。 */ @Size(max = 20) String color,
        /** 排序值。 */ Integer sortOrder,
        /** 备注。 */ @Size(max = 255) String remark) {}
