package com.muqiu.managentcenter.finance.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

/** 月度预算整月保存请求。 */
public record SaveBudgetRequest(
        /** 总预算金额，两位小数。 */ @NotBlank @Size(max = 20) String totalAmount,
        /** 分类预算列表，为空表示只设总预算。 */ @Valid @Size(max = 100) List<CategoryAmount> categoryBudgets) {

    /** 单条分类预算。 */
    public record CategoryAmount(
            /** 一级支出分类 ID。 */ @NotBlank @Size(max = 19) String categoryId,
            /** 预算金额，两位小数。 */ @NotBlank @Size(max = 20) String amount) {}
}
