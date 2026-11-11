package com.muqiu.managentcenter.common;

/** 固定接口错误码及 HTTP 状态，不依赖枚举序号。 */
public enum ErrorCode {
    INVALID_INPUT(40001, 400, "参数错误"),
    WRONG_OLD_PASSWORD(40002, 400, "原密码错误"),
    UNAUTHENTICATED(40101, 401, "登录凭证无效或已失效"),
    LOGIN_FAILED(40102, 401, "账号或密码错误"),
    FORBIDDEN(40301, 403, "无操作权限"),
    USER_DISABLED(40302, 403, "账号已停用"),
    NOT_FOUND(40401, 404, "数据不存在"),
    DUPLICATE(40901, 409, "账号或角色名称重复"),
    CONFLICT(40902, 409, "数据已变化，请刷新后重试"),
    ROLE_IN_USE(40903, 409, "角色已分配用户，请先解除关联"),
    SUPER_ADMIN_PROTECTED(40904, 409, "超级管理员不可停用"),
    AMOUNT_INVALID(40003, 400, "金额不合法"),
    RECORD_TIME_INVALID(40004, 400, "交易时间不合法"),
    TRANSFER_ACCOUNT_INVALID(40005, 400, "转账账户不合法"),
    BUDGET_CATEGORY_LEVEL_INVALID(40006, 400, "预算只能按一级支出分类设置"),
    FINANCE_TARGET_DISABLED(40903, 409, "目标账户或分类已停用"),
    ACCOUNT_IN_USE(40905, 409, "账户存在交易记录，不能删除"),
    CATEGORY_IN_USE(40906, 409, "分类已被交易使用，不能删除"),
    CATEGORY_SYSTEM_PROTECTED(40907, 409, "系统预设分类不可删除"),
    ACCOUNT_NAME_DUPLICATE(40908, 409, "账户名称重复"),
    CATEGORY_NAME_DUPLICATE(40909, 409, "分类名称重复"),
    REFUND_EXCEEDED(40910, 409, "退款金额超过剩余可退金额"),
    FINANCE_RELATION_CONFLICT(40911, 409, "关联冲突，当前状态不允许该操作"),
    RECYCLE_EXPIRED(40912, 409, "交易已超过可恢复期限"),
    RECYCLE_ACCOUNT_MISSING(40913, 409, "引用账户已删除，无法恢复交易"),
    INTERNAL_ERROR(50000, 500, "服务暂时不可用"),
    REDIS_UNAVAILABLE(50301, 503, "认证服务暂时不可用");

    /** 稳定结果码。 */
    private final int code;
    /** HTTP 状态。 */
    private final int httpStatus;
    /** 安全展示文案。 */
    private final String message;

    /** 固定枚举契约。 */
    ErrorCode(int code, int httpStatus, String message) {
        this.code = code;
        this.httpStatus = httpStatus;
        this.message = message;
    }

    /** 返回结果码。 */
    public int code() { return code; }
    /** 返回 HTTP 状态。 */
    public int httpStatus() { return httpStatus; }
    /** 返回安全文案。 */
    public String message() { return message; }
}
