package com.muqiu.managentcenter.finance.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 新增支付渠道请求。 */
public record CreateChannelRequest(
        /** 渠道名称。 */
        @NotBlank @Size(max = 32) String name,
        /** 图标标识。 */
        @Size(max = 64) String icon,
        /** 颜色标识。 */
        @Size(max = 20) String color,
        /** 排序号。 */
        @Min(0) @Max(9999) Integer sortOrder) {
}
