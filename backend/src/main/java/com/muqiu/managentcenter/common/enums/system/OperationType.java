package com.muqiu.managentcenter.common.enums.system;

/** 操作类型，固定整型编码不可重排。 */
public enum OperationType {
    /** 新增。 */ CREATE(0, "新增"),
    /** 编辑。 */ EDIT(1, "编辑"),
    /** 状态变更。 */ STATUS(2, "状态变更"),
    /** 删除。 */ DELETE(3, "删除"),
    /** 本人改密。 */ CHANGE_PASSWORD(4, "本人改密"),
    /** 重置密码。 */ RESET_PASSWORD(5, "重置密码"),
    /** 分配角色。 */ ASSIGN_ROLE(6, "分配角色"),
    /** 分配权限。 */ ASSIGN_PERMISSION(7, "分配权限"),
    /** 数据导出。 */ EXPORT(8, "数据导出"),
    /** 账单导入。 */ IMPORT(9, "账单导入"),
    /** 确认入账。 */ CONFIRM(10, "确认入账"),
    /** 取消批次。 */ CANCEL(11, "取消批次");

    /** 固定持久化与接口编码。 */
    private final int code;
    /** 中文展示名。 */
    private final String label;

    OperationType(int code, String label) {
        this.code = code;
        this.label = label;
    }

    /** 返回固定编码。 */
    public int code() { return code; }

    /** 返回展示名，不得用于存储或业务判断。 */
    public String label() { return label; }

    /** 按编码解析，未知编码一律拒绝。 */
    public static OperationType of(int code) {
        for (OperationType value : values()) if (value.code == code) return value;
        throw new IllegalArgumentException("unknown enum code");
    }
}
