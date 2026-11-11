package com.muqiu.managentcenter.finance.vo;

import java.util.List;

/** 收支趋势结果。 */
public record TrendView(
        /** 实际聚合粒度。 */ String granularity,
        /** 按时间升序的点位。 */ List<TrendPoint> points) {}
