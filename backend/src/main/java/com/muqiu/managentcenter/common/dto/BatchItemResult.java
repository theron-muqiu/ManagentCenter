package com.muqiu.managentcenter.common.dto;

import java.util.List;

/** 批量操作单条结果，明确区分成功、失败与未处理。 */
public record BatchItemResult<T>(String itemId, int outcome, int code, String message, T data, List<Issue> issues) {
}
