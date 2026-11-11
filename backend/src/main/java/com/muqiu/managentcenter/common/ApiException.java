package com.muqiu.managentcenter.common;

/** 可预期的业务失败，不携带敏感请求值。 */
public class ApiException extends RuntimeException {
    /** 对外错误。 */
    private final ErrorCode error;
    /** 安全补充说明，可为空。 */
    private final String detail;

    /** 创建固定错误。 */
    public ApiException(ErrorCode error) {
        this(error, null);
    }

    /** 创建带安全补充说明的固定错误，说明中不得包含敏感原文。 */
    public ApiException(ErrorCode error, String detail) {
        super(detail == null ? error.message() : detail);
        this.error = error;
        this.detail = detail;
    }

    /** 返回业务错误。 */
    public ErrorCode error() { return error; }

    /** 返回安全补充说明。 */
    public String detail() { return detail; }
}
