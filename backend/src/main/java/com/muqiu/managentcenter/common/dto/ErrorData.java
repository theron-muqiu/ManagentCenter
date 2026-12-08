package com.muqiu.managentcenter.common.dto;

import com.muqiu.managentcenter.common.ErrorCode;
import java.util.List;
import java.util.UUID;

/** 统一错误负载：可关联的追踪标识及安全明细，绝不回显异常原文。 */
public record ErrorData(String traceId, List<Issue> issues) {

    /** 生成仅含追踪标识、无明细的错误负载。 */
    public static ErrorData of(Object traceId) {
        String value = traceId == null ? UUID.randomUUID().toString() : String.valueOf(traceId);
        return new ErrorData(value, List.of());
    }

    /** 生成含安全明细的错误负载。 */
    public static ErrorData of(Object traceId, List<Issue> issues) {
        String value = traceId == null ? UUID.randomUUID().toString() : String.valueOf(traceId);
        return new ErrorData(value, issues == null ? List.of() : List.copyOf(issues));
    }

    /** 单个问题项。 */
    public static Issue issue(ErrorCode error, String field, Integer rowNo) {
        return new Issue(error.code(), error.message(), field, rowNo);
    }
}
