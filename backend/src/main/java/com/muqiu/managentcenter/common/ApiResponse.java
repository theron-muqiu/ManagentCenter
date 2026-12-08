package com.muqiu.managentcenter.common;

import com.muqiu.managentcenter.common.dto.ErrorData;

/** 对外接口统一包装，禁止返回持久化实体；成功码固定为整型 0。 */
public record ApiResponse<T>(
        /** 结果编码，成功为零。 */
        int code,
        /** 安全的结果说明。 */
        String message,
        /** 对外业务数据；失败时通常为 ErrorData。 */
        T data) {

    /** 构造成功响应。 */
    public static <T> ApiResponse<T> success(T data) {
        return new ApiResponse<>(0, "success", data);
    }

    /** 构造无负载的安全错误响应。 */
    public static ApiResponse<Void> failure(ErrorCode error) {
        return new ApiResponse<>(error.code(), error.message(), null);
    }

    /** 构造带统一错误负载的错误响应；错误负载不得包含异常原文或隐私数据。 */
    public static ApiResponse<ErrorData> failure(ErrorCode error, ErrorData data) {
        return new ApiResponse<>(error.code(), error.message(), data);
    }
}
