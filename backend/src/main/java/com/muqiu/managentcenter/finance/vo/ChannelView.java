package com.muqiu.managentcenter.finance.vo;

/** 支付渠道视图。 */
public record ChannelView(
        /** 渠道 ID。 */
        String id,
        /** 渠道名称。 */
        String name,
        /** 图标标识。 */
        String icon,
        /** 颜色标识。 */
        String color,
        /** 排序号。 */
        int sortOrder,
        /** 是否系统预置。 */
        boolean isSystem,
        /** 状态（0 停用 / 1 启用）。 */
        int status,
        /** 乐观锁版本号。 */
        String version) {
}
