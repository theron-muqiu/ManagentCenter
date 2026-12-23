package com.muqiu.managentcenter.common;

import com.muqiu.managentcenter.common.dto.ErrorData;
import com.muqiu.managentcenter.common.crypto.ApiCryptoResponseAdvice;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/** 统一异常处理：只输出公共异常码与受约束提示，不回显异常原文或请求数据。 */
@RestControllerAdvice
public class ApiExceptionHandler {
    /** 运行日志。 */
    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    /** 映射业务失败；detail 仅用于内部排查，不进入响应。 */
    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ApiResponse<ErrorData>> business(ApiException exception, HttpServletRequest request) {
        ErrorCode error = exception.error();
        request.setAttribute("audit.errorCode", error.code());
        log.warn("[业务处理] 操作失败 requestId={} code={}", request.getAttribute("audit.requestId"), error.code());
        return ResponseEntity.status(error.httpStatus())
                .body(ApiResponse.failure(error, ErrorData.of(request.getAttribute("audit.requestId"))));
    }

    /** 映射格式和约束错误，不输出校验对象或原始值。 */
    @ExceptionHandler({MethodArgumentNotValidException.class, HttpMessageNotReadableException.class,
            ConstraintViolationException.class, HandlerMethodValidationException.class,
            MethodArgumentTypeMismatchException.class, IllegalArgumentException.class,
            HttpMediaTypeNotSupportedException.class,
            org.springframework.web.bind.MissingServletRequestParameterException.class})
    public ResponseEntity<ApiResponse<ErrorData>> invalid(Exception exception, HttpServletRequest request) {
        request.setAttribute("audit.errorCode", ErrorCode.INVALID_INPUT.code());
        return ResponseEntity.badRequest()
                .body(ApiResponse.failure(ErrorCode.INVALID_INPUT, ErrorData.of(request.getAttribute("audit.requestId"))));
    }

    /** 映射数据库唯一键竞争。 */
    @ExceptionHandler(DuplicateKeyException.class)
    public ResponseEntity<ApiResponse<ErrorData>> duplicate(DuplicateKeyException exception, HttpServletRequest request) {
        request.setAttribute("audit.errorCode", ErrorCode.DUPLICATE.code());
        return ResponseEntity.status(409)
                .body(ApiResponse.failure(ErrorCode.DUPLICATE, ErrorData.of(request.getAttribute("audit.requestId"))));
    }

    /** 映射锁竞争，禁止静默覆盖数据。 */
    @ExceptionHandler(CannotAcquireLockException.class)
    public ResponseEntity<ApiResponse<ErrorData>> conflict(CannotAcquireLockException exception, HttpServletRequest request) {
        request.setAttribute("audit.errorCode", ErrorCode.CONFLICT.code());
        return ResponseEntity.status(409)
                .body(ApiResponse.failure(ErrorCode.CONFLICT, ErrorData.of(request.getAttribute("audit.requestId"))));
    }

    /** 容器拒绝超限上传时仍返回公共 413/41320，不落成 500 或半截导入。 */
    @ExceptionHandler({MaxUploadSizeExceededException.class,
            org.springframework.web.multipart.MultipartException.class})
    public ResponseEntity<ApiResponse<ErrorData>> tooLarge(Exception exception, HttpServletRequest request) {
        request.setAttribute("audit.errorCode", ErrorCode.FILE_TOO_LARGE.code());
        log.warn("[业务处理] 上传超限 requestId={} type={}",
                request.getAttribute("audit.requestId"), exception.getClass().getSimpleName());
        return ResponseEntity.status(ErrorCode.FILE_TOO_LARGE.httpStatus())
                .body(ApiResponse.failure(ErrorCode.FILE_TOO_LARGE,
                        ErrorData.of(request.getAttribute("audit.requestId"))));
    }

    /** 静态资源缺失返回 404，API 保持原有异常响应。 */
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ApiResponse<ErrorData>> missingResource(
            NoResourceFoundException exception, HttpServletRequest request) {
        if (request.getRequestURI().startsWith(request.getContextPath() + "/api/")) {
            return unexpected(exception, request);
        }
        return ResponseEntity.notFound().build();
    }

    /** 密文写出失败时禁止重入；已提交的响应不追加任何明文。 */
    @ExceptionHandler({ApiCryptoResponseAdvice.EncryptionFailure.class,
            org.springframework.http.converter.HttpMessageNotWritableException.class, IOException.class})
    public ResponseEntity<ApiResponse<ErrorData>> responseWriteFailure(Exception exception, HttpServletRequest request,
            HttpServletResponse response) {
        if (!(exception instanceof ApiCryptoResponseAdvice.EncryptionFailure) && !ApiCryptoResponseAdvice.hasStarted(request)) {
            return unexpected(exception, request);
        }
        ApiCryptoResponseAdvice.disable(request);
        request.setAttribute("audit.errorCode", ErrorCode.INTERNAL_ERROR.code());
        log.error("[报文加密] 响应写出失败 requestId={}", request.getAttribute("audit.requestId"));
        if (response.isCommitted()) return null;
        response.resetBuffer();
        return ResponseEntity.internalServerError().cacheControl(org.springframework.http.CacheControl.noStore())
                .body(ApiResponse.failure(ErrorCode.INTERNAL_ERROR, ErrorData.of(request.getAttribute("audit.requestId"))));
    }

    /** 未知失败仅记录请求标识及异常类型，防止异常原文泄漏 SQL/凭据。 */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<ErrorData>> unexpected(Exception exception, HttpServletRequest request) {
        request.setAttribute("audit.errorCode", ErrorCode.INTERNAL_ERROR.code());
        log.error("[业务处理] 内部失败 requestId={} exceptionType={}",
                request.getAttribute("audit.requestId"), exception.getClass().getSimpleName());
        return ResponseEntity.internalServerError()
                .body(ApiResponse.failure(ErrorCode.INTERNAL_ERROR, ErrorData.of(request.getAttribute("audit.requestId"))));
    }
}
