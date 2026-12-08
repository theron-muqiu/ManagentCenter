package com.muqiu.managentcenter.common.dto;

/** 公共分页参数语义：page 从 1 起，size 1..100，默认 1/20。 */
public record PageRequest(int page, int size) {

    /** 公共默认分页。 */
    public static final int DEFAULT_PAGE = 1;
    /** 公共默认页容量。 */
    public static final int DEFAULT_SIZE = 20;

    /** 校验并返回规范化分页。 */
    public PageRequest {
        if (page < 1) throw new IllegalArgumentException("page must be >= 1");
        if (size < 1 || size > 100) throw new IllegalArgumentException("size must be 1..100");
    }

    /** 使用公共默认值。 */
    public static PageRequest defaults() {
        return new PageRequest(DEFAULT_PAGE, DEFAULT_SIZE);
    }
}
