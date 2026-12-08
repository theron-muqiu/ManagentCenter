package com.muqiu.managentcenter.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.muqiu.managentcenter.common.dto.ErrorData;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;

/** 超限上传必须走公共 413/41320，不得落成 500。 */
class ApiExceptionHandlerUploadTest {
    @Test
    void maxUploadSizeMapsToPublicFileTooLarge() {
        var request = mock(HttpServletRequest.class);
        var handler = new ApiExceptionHandler();
        assertThat(ErrorCode.FILE_TOO_LARGE.code()).isEqualTo(41320);
        for (Exception failure : new Exception[] {
                new MaxUploadSizeExceededException(20_971_521L), new MultipartException("synthetic")}) {
            ResponseEntity<ApiResponse<ErrorData>> response = handler.tooLarge(failure, request);
            assertThat(response.getStatusCode().value()).isEqualTo(413);
            assertThat(response.getBody()).isNotNull();
            assertThat(response.getBody().code()).isEqualTo(ErrorCode.FILE_TOO_LARGE.code());
        }
    }
}
