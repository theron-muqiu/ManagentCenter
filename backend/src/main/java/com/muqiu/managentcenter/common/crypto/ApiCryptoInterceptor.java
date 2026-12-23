package com.muqiu.managentcenter.common.crypto;

import com.muqiu.managentcenter.common.ApiException;
import com.muqiu.managentcenter.common.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.regex.Pattern;
import javax.crypto.SecretKey;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

/** 在已经完成路由及安全链检查的请求上应用加密协议。 */
final class ApiCryptoInterceptor implements HandlerInterceptor {
    static final String MEDIA_TYPE = "application/vnd.managementcenter.crypto-v1";
    static final String METADATA = ApiCryptoInterceptor.class.getName() + ".metadata";
    static final String EXCHANGE = ApiCryptoInterceptor.class.getName() + ".exchange";
    static final String RESPONSE_USED = ApiCryptoInterceptor.class.getName() + ".responseUsed";
    private static final Pattern PATH = Pattern.compile("/api(?:/[A-Za-z0-9._~-]+)+");
    private static final Pattern TIME = Pattern.compile("0|[1-9][0-9]{0,18}");
    private static final Pattern NONCE = Pattern.compile("[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}");
    private final NonceReplayGuard replay;

    /** 注入单实例判重器。 */
    ApiCryptoInterceptor(NonceReplayGuard replay) { this.replay = replay; }

    /** 只验证协议元数据，不在此读取请求体或消费 nonce。 */
    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        var annotation = handler instanceof HandlerMethod method ? method.getMethodAnnotation(ApiEncrypt.class) : null;
        String contentType = request.getContentType();
        if (annotation == null) {
            if (contentType != null && MEDIA_TYPE.equalsIgnoreCase(contentType.split(";", 2)[0].trim())) {
                throw new ApiException(ErrorCode.INVALID_INPUT);
            }
            return true;
        }
        String method = request.getMethod();
        String path = request.getRequestURI().substring(request.getContextPath().length());
        String accept = request.getHeader("Accept");
        if ((!method.equals("POST") && !method.equals("PUT")) || !PATH.matcher(path).matches()
                || java.util.Arrays.stream(path.split("/")).anyMatch(segment -> segment.equals(".") || segment.equals(".."))
                || request.getQueryString() != null || !MEDIA_TYPE.equalsIgnoreCase(contentType)
                || !"application/json".equalsIgnoreCase(accept) || request.getHeader("Content-Encoding") != null) {
            throw new ApiException(ErrorCode.INVALID_INPUT);
        }
        String timestamp = singleHeader(request, "timestamp", 19);
        String nonce = singleHeader(request, "nonce", 36);
        String wrapped = singleHeader(request, "encrypt-key", 344);
        if (!TIME.matcher(timestamp).matches() || !NONCE.matcher(nonce).matches() || wrapped.length() != 344) {
            throw new ApiException(ErrorCode.INVALID_INPUT);
        }
        long epoch;
        try { epoch = Long.parseLong(timestamp); }
        catch (NumberFormatException exception) { throw new ApiException(ErrorCode.INVALID_INPUT); }
        replay.checkWindow(epoch);
        request.setAttribute(METADATA, new Metadata(method, path, epoch, UUID.fromString(nonce), wrapped, annotation.response()));
        return true;
    }

    /** 请求结束释放交换密钥与协议元数据。 */
    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception exception) {
        request.removeAttribute(METADATA);
        request.removeAttribute(EXCHANGE);
        request.removeAttribute(RESPONSE_USED);
    }

    /** 拒绝缺失、重复或被代理逗号合并的安全头。 */
    private static String singleHeader(HttpServletRequest request, String name, int maxLength) {
        var values = request.getHeaders(name);
        if (!values.hasMoreElements()) throw new ApiException(ErrorCode.INVALID_INPUT);
        String value = values.nextElement();
        if (values.hasMoreElements() || value.length() > maxLength || value.indexOf(',') >= 0) {
            throw new ApiException(ErrorCode.INVALID_INPUT);
        }
        return value;
    }

    /** 规范化元数据只在当前请求内使用。 */
    record Metadata(/** 大写 HTTP 方法。 */ String method, /** 实际 API 路径。 */ String path,
                    /** Epoch 毫秒。 */ long timestamp, /** 请求唯一标识。 */ UUID nonce,
                    /** RSA 封装后的 AES 密钥。 */ String wrappedKey, /** 响应开关。 */ boolean encryptResponse) {
        /** 按 v1 协议构造请求或响应 AAD，响应末尾绑定 HTTP 状态。 */
        byte[] aad(Integer status) {
            String direction = status == null ? "REQ" : "RES";
            String suffix = status == null ? "" : "\n" + status;
            return ("MC-API-CRYPTO-V1\n" + direction + "\n" + method + "\n" + path + "\n" + timestamp + "\n" + nonce + suffix)
                    .getBytes(StandardCharsets.UTF_8);
        }
    }

    /** 仅为已经受理且启用响应加密的交换保留密钥。 */
    record Exchange(/** 请求元数据。 */ Metadata metadata, /** 当前交换密钥。 */ SecretKey key,
                    /** 用于区分响应 IV 方向。 */ byte[] requestIv) {}
}
