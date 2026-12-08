package com.muqiu.managentcenter.finance.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** 修改支付渠道请求。 */
public record UpdateChannelRequest(
        /** 渠道名称。 */
        @NotBlank @Size(max = 32) String name,
        /** 图标标识。 */
        @Size(max = 64) String icon,
        /** 颜色标识。 */
        @Size(max = 20) String color,
        /** 排序号。 */
        @NotNull @Min(0) @Max(9999) Integer sortOrder,
        /** 乐观锁版本号。 */
        @NotBlank @Pattern(regexp = "0|[1-9][0-9]*") @Size(max = 19) String version) {
}
