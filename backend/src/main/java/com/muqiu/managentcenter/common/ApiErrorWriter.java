package com.muqiu.managentcenter.common;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.muqiu.managentcenter.common.dto.ErrorData;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;

/** 统一错误写出：Advice 之外的认证/权限边界也必须复用同一结构。 */
public final class ApiErrorWriter {

    private ApiErrorWriter() {
    }

    /** 按公共异常定义写出 HTTP 状态、code/message 与安全 ErrorData。 */
    public static void write(ObjectMapper mapper, HttpServletRequest request, HttpServletResponse response,
            ErrorCode error) throws IOException {
        request.setAttribute("audit.errorCode", error.code());
        response.setStatus(error.httpStatus());
        response.setContentType("application/json;charset=UTF-8");
        mapper.writeValue(response.getOutputStream(),
                ApiResponse.failure(error, ErrorData.of(request.getAttribute("audit.requestId"))));
    }
}
