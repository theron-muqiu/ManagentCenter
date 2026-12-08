package com.muqiu.managentcenter.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.muqiu.managentcenter.common.dto.ErrorData;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

/** 校验异常处理与安全边界共用同一 code/message/data 结构与安全模板。 */
class PublicContractIntegrationTest {
    /** 契约序列化。 */
    private static final ObjectMapper MAPPER = new ObjectMapper();
    /** 待测统一处理器。 */
    private final ApiExceptionHandler handler = new ApiExceptionHandler();

    @Test
    void businessErrorUsesTemplateAndNeverEchoesDetail() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute("audit.requestId", "rid-1");
        ApiException exception = new ApiException(ErrorCode.REFUND_EXCEEDED, "剩余可退 999.99 元");

        ResponseEntity<ApiResponse<ErrorData>> response = handler.business(exception, request);

        assertEquals(409, response.getStatusCode().value());
        assertNotNull(response.getBody());
        assertEquals(40910, response.getBody().code());
        assertEquals(ErrorCode.REFUND_EXCEEDED.message(), response.getBody().message());
        assertFalse(response.getBody().message().contains("999"));
        assertEquals("rid-1", response.getBody().data().traceId());
        assertTrue(response.getBody().data().issues().isEmpty());
    }

    @Test
    void invalidAndUnexpectedUseSafeGenericPayloads() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute("audit.requestId", "rid-2");

        var invalid = handler.invalid(new IllegalArgumentException("secret sql"), request);
        assertEquals(400, invalid.getStatusCode().value());
        assertEquals(40001, invalid.getBody().code());
        assertEquals("参数错误", invalid.getBody().message());

        var unexpected = handler.unexpected(new RuntimeException("password=secret"), request);
        assertEquals(500, unexpected.getStatusCode().value());
        assertEquals(50000, unexpected.getBody().code());
        assertEquals("服务暂时不可用", unexpected.getBody().message());
    }

    @Test
    void authBoundaryReusesSameEnvelope() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute("audit.requestId", "rid-3");
        MockHttpServletResponse response = new MockHttpServletResponse();

        ApiErrorWriter.write(MAPPER, request, response, ErrorCode.UNAUTHENTICATED);

        assertEquals(401, response.getStatus());
        var body = MAPPER.readTree(response.getContentAsString());
        assertEquals(40101, body.path("code").asInt());
        assertEquals("success".equals(body.path("message").asText()), false);
        assertEquals(ErrorCode.UNAUTHENTICATED.message(), body.path("message").asText());
        assertEquals("rid-3", body.path("data").path("traceId").asText());
        assertEquals(0, body.path("data").path("issues").size());
    }
}
