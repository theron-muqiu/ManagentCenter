package com.muqiu.managentcenter.finance.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** 启用状态变更请求。 */
public record StatusRequest(
        /** 并发修订号。 */ @NotBlank @Size(max = 19) String version,
        /** 目标状态，0 停用、1 启用。 */ @NotNull @Min(0) @Max(1) Integer status) {}
