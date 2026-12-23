package com.muqiu.managentcenter.common.crypto;

import com.muqiu.managentcenter.common.ApiException;
import com.muqiu.managentcenter.common.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** 匿名入口只公开服务端 RSA 公钥，不暴露私钥配置。 */
@RestController
public class PublicKeyController {
    private static final Logger log = LoggerFactory.getLogger(PublicKeyController.class);
    private final ApiCryptoKeys keys;

    /** 注入启动时验证的密钥快照。 */
    public PublicKeyController(ApiCryptoKeys keys) { this.keys = keys; }

    /** 获取 SPKI PEM；拒绝查询串或携带请求体的调用。 */
    @GetMapping("/api/public-key")
    public ResponseEntity<String> publicKey(HttpServletRequest request) {
        log.info("[报文加密] 获取服务端公钥 requestId={}", request.getAttribute("audit.requestId"));
        try {
            if (request.getQueryString() != null || request.getContentLengthLong() > 0
                    || request.getInputStream().read() != -1) {
                throw new ApiException(ErrorCode.INVALID_INPUT);
            }
        } catch (IOException exception) {
            throw new ApiException(ErrorCode.INVALID_INPUT);
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .contentType(MediaType.parseMediaType("application/x-pem-file")).body(keys.publicPem());
    }
}
