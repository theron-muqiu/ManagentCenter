package com.muqiu.managentcenter.finance.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** 新增分类请求。 */
public record CreateCategoryRequest(
        /** 分类类型 0 收入、1 支出。 */ @NotNull @Min(0) @Max(1) Integer type,
        /** 父分类 ID，缺省为一级分类。 */ @Size(max = 19) String parentId,
        /** 分类名称，同类型同父级唯一。 */ @NotBlank @Size(max = 64) String name,
        /** 图标标识。 */ @Size(max = 64) String icon,
        /** 展示颜色。 */ @Size(max = 20) String color,
        /** 同级排序值。 */ Integer sortOrder) {}
