package com.muqiu.managentcenter.finance.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/** 分类排序请求，要求提交同级分类的完整集合。 */
public record SortCategoriesRequest(
        /** 分类类型 0 收入、1 支出。 */ @NotNull @Min(0) @Max(1) Integer type,
        /** 同级父分类，`0` 表示一级。 */ @NotNull @Size(max = 19) String parentId,
        /** 按新顺序排列的分类 ID 集合。 */ @NotEmpty @Size(max = 200) List<@Size(max = 19) String> orderedIds) {}
