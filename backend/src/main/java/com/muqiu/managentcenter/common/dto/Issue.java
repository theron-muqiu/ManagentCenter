package com.muqiu.managentcenter.common.dto;

/** 安全的问题定位项：只含公共数字码、受约束提示与字段/行号，不含隐私原文。 */
public record Issue(int code, String message, String field, Integer rowNo) {
}
