package com.muqiu.managentcenter.common.dto;

import java.util.List;

/** 批量结果：外层成功不代表每条成功，必须按 counts 与逐项 outcome 判断。 */
public record BatchResult<T>(Counts counts, List<BatchItemResult<T>> items) {

    /** 批量计数。 */
    public record Counts(int total, int succeeded, int failed, int unprocessed) {
    }
}
