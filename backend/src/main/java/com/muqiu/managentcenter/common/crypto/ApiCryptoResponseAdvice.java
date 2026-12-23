package com.muqiu.managentcenter.common.crypto;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.muqiu.managentcenter.common.ApiResponse;
import com.muqiu.managentcenter.common.ErrorCode;
import com.muqiu.managentcenter.common.dto.ErrorData;
import org.slf4j.LoggerFactory;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.http.server.ServletServerHttpResponse;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

/** 用同一交换的请求密钥保护 JSON 业务结果，异常处理方法也适用。 */
@ControllerAdvice
public class ApiCryptoResponseAdvice implements ResponseBodyAdvice<Object> {
    private final ObjectMapper mapper;
    private final SecureRandom random = new SecureRandom();

    /** 注入业务响应所用的统一编码器。 */
    public ApiCryptoResponseAdvice(ObjectMapper mapper) { this.mapper = mapper; }

    /** 不能仅检查返回方法注解：统一异常处理器可能在写出当前请求的响应。 */
    @Override
    public boolean supports(MethodParameter method, Class<? extends HttpMessageConverter<?>> converter) { return true; }

    /** 只在当前报文已受理且声明响应加密时替换响应体。 */
    @Override
    public Object beforeBodyWrite(Object body, MethodParameter method, MediaType mediaType,
            Class<? extends HttpMessageConverter<?>> converter, ServerHttpRequest input, ServerHttpResponse output) {
        if (!(input instanceof ServletServerHttpRequest servletInput)) return body;
        var request = servletInput.getServletRequest();
        if (!(request.getAttribute(ApiCryptoInterceptor.EXCHANGE) instanceof ApiCryptoInterceptor.Exchange exchange)) return body;
        if (!(output instanceof ServletServerHttpResponse servletOutput)
                || !MappingJackson2HttpMessageConverter.class.isAssignableFrom(converter)) throw new EncryptionFailure();
        if (hasStarted(request) || !(body instanceof ApiResponse<?>)) return failClosed(request, servletOutput);
        request.setAttribute(ApiCryptoInterceptor.RESPONSE_USED, Boolean.TRUE);
        byte[] plain = null;
        try {
            plain = mapper.writeValueAsBytes(body);
            byte[] iv = new byte[ApiCrypto.IV_BYTES];
            random.nextBytes(iv);
            // 方向位与请求相反；其他 95 位保持随机，同一交换只加密一次。
            iv[0] = (byte) ((iv[0] & 0x7f) | ((exchange.requestIv()[0] ^ 0x80) & 0x80));
            int status = servletOutput.getServletResponse().getStatus();
            byte[] encrypted = ApiCrypto.seal(exchange.key(), iv, exchange.metadata().aad(status), plain);
            byte[] packet = ByteBuffer.allocate(iv.length + encrypted.length).put(iv).put(encrypted).array();
            var headers = output.getHeaders();
            headers.remove(HttpHeaders.CONTENT_LENGTH);
            headers.remove("encrypt-key");
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.setCacheControl("no-store");
            return new EncryptedBody(Base64.getEncoder().encodeToString(packet));
        } catch (GeneralSecurityException | IOException | RuntimeException exception) {
            return failClosed(request, servletOutput);
        } finally {
            if (plain != null) Arrays.fill(plain, (byte) 0);
        }
    }

    /** 异常处理器写出加密响应时失败也能在 Advice 内替换为固定错误。 */
    private static ApiResponse<ErrorData> failClosed(HttpServletRequest request, ServletServerHttpResponse output) {
        disable(request);
        var response = output.getServletResponse();
        if (response.isCommitted()) throw new EncryptionFailure();
        response.resetBuffer();
        response.setStatus(500);
        output.getHeaders().remove(HttpHeaders.CONTENT_LENGTH);
        output.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        output.getHeaders().setCacheControl("no-store");
        Object requestId = request.getAttribute("audit.requestId");
        request.setAttribute("audit.errorCode", ErrorCode.INTERNAL_ERROR.code());
        LoggerFactory.getLogger(ApiCryptoResponseAdvice.class).error("[报文加密] 响应保护失败 requestId={}", requestId);
        return ApiResponse.failure(ErrorCode.INTERNAL_ERROR, ErrorData.of(requestId));
    }

    /** 区分业务处理失败和加密或密文写出阶段的失败。 */
    public static boolean hasStarted(HttpServletRequest request) {
        return Boolean.TRUE.equals(request.getAttribute(ApiCryptoInterceptor.RESPONSE_USED));
    }

    /** 禁止安全错误响应再次触发业务响应加密。 */
    public static void disable(HttpServletRequest request) {
        request.removeAttribute(ApiCryptoInterceptor.EXCHANGE);
    }

    /** 固定异常，不携带原始业务响应或密码学异常。 */
    public static final class EncryptionFailure extends RuntimeException {}

    /** 密文响应没有 RSA 封装头，IV 和标签并入同一 Base64 字段。 */
    record EncryptedBody(/** 标准 Base64 线上报文。 */ String ciphertext) {}
}
