package com.muqiu.managentcenter.common.crypto;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** 标记需要应用层保护的同步 JSON POST/PUT 方法。 */
@Documented
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface ApiEncrypt {
    /** 是否复用本次请求的 AES 密钥加密业务响应。 */
    boolean response() default false;
}
