package com.muqiu.managentcenter.finance.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 修改分类请求，不允许修改类型与父级。 */
public record UpdateCategoryRequest(
        /** 并发修订号。 */ @NotBlank @Size(max = 19) String version,
        /** 分类名称，同类型同父级唯一。 */ @NotBlank @Size(max = 64) String name,
        /** 图标标识。 */ @Size(max = 64) String icon,
        /** 展示颜色。 */ @Size(max = 20) String color,
        /** 同级排序值。 */ Integer sortOrder) {}
