package com.muqiu.managentcenter.finance.vo;

import java.util.List;

/** 两级分类节点，一级节点携带子分类。 */
public record CategoryNodeView(
        /** 分类 ID。 */ String id,
        /** 分类类型编码。 */ int type,
        /** 父分类 ID，`0` 表示一级。 */ String parentId,
        /** 分类名称。 */ String name,
        /** 图标标识。 */ String icon,
        /** 展示颜色。 */ String color,
        /** 同级排序值。 */ int sortOrder,
        /** 0 自定义、1 系统预设。 */ int isSystem,
        /** 启用状态。 */ int status,
        /** 并发修订号。 */ String version,
        /** 子分类，二级分类为空列表。 */ List<CategoryNodeView> children) {}
