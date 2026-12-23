package com.muqiu.managentcenter.common.crypto;

import com.muqiu.managentcenter.common.ApiException;
import com.muqiu.managentcenter.common.ErrorCode;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Type;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Arrays;
import org.springframework.core.MethodParameter;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.servlet.mvc.method.annotation.RequestBodyAdviceAdapter;

/** 在 Jackson 绑定前解密、校验并原子受理报文。 */
@ControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class ApiCryptoRequestAdvice extends RequestBodyAdviceAdapter {
    private static final int MAX_BODY_BYTES = 16_384;
    private final ApiCryptoKeys keys;
    private final NonceReplayGuard replay;

    /** 注入应用层密钥和判重器。 */
    public ApiCryptoRequestAdvice(ApiCryptoKeys keys, NonceReplayGuard replay) {
        this.keys = keys;
        this.replay = replay;
    }

    /** 仅处理明确标记的业务方法。 */
    @Override
    public boolean supports(MethodParameter parameter, Type target, Class<? extends HttpMessageConverter<?>> converter) {
        return parameter.hasMethodAnnotation(ApiEncrypt.class);
    }

    /** 完整性校验通过后才能占用 nonce；解析错误也不能重新使用已受理的报文。 */
    @Override
    public HttpInputMessage beforeBodyRead(HttpInputMessage input, MethodParameter parameter, Type target,
            Class<? extends HttpMessageConverter<?>> converter) {
        var request = ((ServletRequestAttributes) RequestContextHolder.currentRequestAttributes()).getRequest();
        if (!(request.getAttribute(ApiCryptoInterceptor.METADATA) instanceof ApiCryptoInterceptor.Metadata metadata)) {
            throw new ApiException(ErrorCode.INVALID_INPUT);
        }
        if (input.getHeaders().getContentLength() > MAX_BODY_BYTES) {
            throw new ApiException(ErrorCode.ENCRYPTED_BODY_TOO_LARGE);
        }
        try {
            byte[] encoded = input.getBody().readNBytes(MAX_BODY_BYTES + 1);
            if (encoded.length > MAX_BODY_BYTES) throw new ApiException(ErrorCode.ENCRYPTED_BODY_TOO_LARGE);
            byte[] packet = ApiCrypto.decodeBase64(new String(encoded, StandardCharsets.ISO_8859_1));
            if (packet.length <= ApiCrypto.IV_BYTES + ApiCrypto.TAG_BYTES) throw new ApiException(ErrorCode.INVALID_INPUT);
            var key = ApiCrypto.unwrapAesKey(keys.privateKey(), ApiCrypto.decodeBase64(metadata.wrappedKey()));
            byte[] iv = Arrays.copyOf(packet, ApiCrypto.IV_BYTES);
            byte[] plain = ApiCrypto.open(key, iv, metadata.aad(null), Arrays.copyOfRange(packet, ApiCrypto.IV_BYTES, packet.length));
            replay.claim(metadata.nonce(), metadata.timestamp());
            if (metadata.encryptResponse()) {
                request.setAttribute(ApiCryptoInterceptor.EXCHANGE, new ApiCryptoInterceptor.Exchange(metadata, key, iv));
            }
            var text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(plain));
            while (text.hasRemaining() && " \t\r\n".indexOf(text.get(text.position())) >= 0) text.get();
            if (!text.hasRemaining() || text.get() != '{') throw new ApiException(ErrorCode.INVALID_INPUT);
            HttpHeaders headers = new HttpHeaders();
            headers.putAll(input.getHeaders());
            headers.remove(HttpHeaders.CONTENT_LENGTH);
            headers.setContentType(MediaType.APPLICATION_JSON);
            return new HttpInputMessage() {
                /** 提供只在当前请求中使用的解密内容。 */
                @Override public InputStream getBody() { return new ByteArrayInputStream(plain); }
                /** 调整 MVC 内部消息头；不修改线上原始请求。 */
                @Override public HttpHeaders getHeaders() { return headers; }
            };
        } catch (IOException | GeneralSecurityException | IllegalArgumentException exception) {
            throw new ApiException(ErrorCode.INVALID_INPUT);
        }
    }

    /** 标记接口禁止空密文。 */
    @Override
    public Object handleEmptyBody(Object body, HttpInputMessage input, MethodParameter parameter, Type target,
            Class<? extends HttpMessageConverter<?>> converter) {
        throw new ApiException(ErrorCode.INVALID_INPUT);
    }
}
