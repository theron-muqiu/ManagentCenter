package com.muqiu.managentcenter.common.crypto;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.muqiu.managentcenter.common.ApiResponse;
import java.util.List;
import java.util.Set;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.ResolvableType;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/** 仅对 v1 加密媒体类型新增 JSON 读入能力，不接管普通响应。 */
@Configuration(proxyBeanMethods = false)
public class ApiCryptoMvcConfiguration implements WebMvcConfigurer {
    private static final MediaType CRYPTO_MEDIA = MediaType.parseMediaType(ApiCryptoInterceptor.MEDIA_TYPE);
    private final NonceReplayGuard replay;
    private final ObjectMapper mapper;

    /** 复用存量 Jackson 配置；严格读规则仅作用于加密入口。 */
    public ApiCryptoMvcConfiguration(NonceReplayGuard replay, ObjectMapper mapper) {
        this.replay = replay;
        this.mapper = mapper;
    }

    /** 注册实际 HandlerMethod 上的加密拦截器。 */
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new ApiCryptoInterceptor(replay));
    }

    /** 在 MVC 调用 Advice 前为线上媒体类型选定 converter。 */
    @Override
    public void extendMessageConverters(List<HttpMessageConverter<?>> converters) {
        ObjectMapper strict = mapper.copy().enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION)
                .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
        var reader = new MappingJackson2HttpMessageConverter(strict) {
            @Override
            protected boolean canWrite(MediaType mediaType) { return false; }
        };
        reader.setSupportedMediaTypes(List.of(CRYPTO_MEDIA));
        converters.addFirst(reader);
    }

    /** 启动时拒绝无法保证加密边界的注解或不可达的媒体类型映射。 */
    @Bean
    SmartInitializingSingleton validateApiEncryptMappings(
            @Qualifier("requestMappingHandlerMapping") RequestMappingHandlerMapping mappings) {
        return () -> mappings.getHandlerMethods().forEach((mapping, handler) -> {
            var annotation = handler.getMethodAnnotation(ApiEncrypt.class);
            if (annotation == null) return;
            var methods = mapping.getMethodsCondition().getMethods();
            long requestBodies = java.util.Arrays.stream(handler.getMethodParameters())
                    .filter(parameter -> {
                        RequestBody body = parameter.getParameterAnnotation(RequestBody.class);
                        return body != null && body.required() && !parameter.isOptional();
                    }).count();
            var returnType = ResolvableType.forMethodParameter(handler.getReturnType());
            boolean jsonEnvelope = returnType.resolve() == ApiResponse.class
                    || (returnType.resolve() == ResponseEntity.class && returnType.getGeneric(0).resolve() == ApiResponse.class);
            var consumes = mapping.getConsumesCondition();
            var produces = mapping.getProducesCondition();
            if (methods.isEmpty() || !Set.of(RequestMethod.POST, RequestMethod.PUT).containsAll(methods)
                    || requestBodies != 1 || !jsonEnvelope
                    || (!consumes.isEmpty() && !consumes.getConsumableMediaTypes().contains(CRYPTO_MEDIA))
                    || (!produces.isEmpty() && !produces.getProducibleMediaTypes().contains(MediaType.APPLICATION_JSON))) {
                throw new IllegalStateException("@ApiEncrypt 只支持同步 POST/PUT、必填 JSON 请求体与 ApiResponse：" + handler.getMethod());
            }
        });
    }
}
