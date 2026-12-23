package com.muqiu.managentcenter.common;

/** 公共异常参数库生成的固定错误码，禁止手改；符号见 tools/contracts/catalog/errors.json。 */
public enum ErrorCode {
    INVALID_INPUT(40001, 400, "参数错误"),
    WRONG_OLD_PASSWORD(40002, 400, "原密码错误"),
    AMOUNT_INVALID(40003, 400, "金额不合法"),
    RECORD_TIME_INVALID(40004, 400, "交易时间不合法"),
    TRANSFER_ACCOUNT_INVALID(40005, 400, "转账账户不合法"),
    BUDGET_CATEGORY_LEVEL_INVALID(40006, 400, "预算只能按一级支出分类设置"),
    UNKNOWN_FIELD(40020, 400, "请求包含未知字段"),
    UNSUPPORTED_FORMAT(40021, 400, "不支持该账单格式"),
    INVALID_ENCODING(40022, 400, "账单编码无效"),
    INVALID_ENUM(40023, 400, "枚举编码或类型不合法"),
    IMPORT_INTERRUPTED(40024, 503, "解析已中断，请重新上传"),
    UNAUTHENTICATED(40101, 401, "登录凭证无效或已失效"),
    LOGIN_FAILED(40102, 401, "账号或密码错误"),
    FORBIDDEN(40301, 403, "无操作权限"),
    USER_DISABLED(40302, 403, "账号已停用"),
    INSECURE_CHANNEL(40320, 403, "请使用有效的加密通道"),
    NOT_FOUND(40401, 404, "数据不存在"),
    DUPLICATE(40901, 409, "账号或角色名称重复"),
    CONFLICT(40902, 409, "数据已变化，请刷新后重试"),
    ROLE_IN_USE(40903, 409, "角色已分配用户，请先解除关联"),
    SUPER_ADMIN_PROTECTED(40904, 409, "超级管理员不可停用"),
    ACCOUNT_IN_USE(40905, 409, "账户存在交易记录，不能删除"),
    CATEGORY_IN_USE(40906, 409, "分类已被交易使用，不能删除"),
    CATEGORY_SYSTEM_PROTECTED(40907, 409, "系统预设分类不可删除"),
    ACCOUNT_NAME_DUPLICATE(40908, 409, "账户名称重复"),
    CATEGORY_NAME_DUPLICATE(40909, 409, "分类名称重复"),
    REFUND_EXCEEDED(40910, 409, "退款金额超过剩余可退金额"),
    FINANCE_RELATION_CONFLICT(40911, 409, "关联冲突，当前状态不允许该操作"),
    RECYCLE_EXPIRED(40912, 409, "交易已超过可恢复期限"),
    RECYCLE_ACCOUNT_MISSING(40913, 409, "引用账户已删除，无法恢复交易"),
    FINANCE_TARGET_DISABLED(40914, 409, "目标账户或分类已停用"),
    IDEMPOTENCY_CONFLICT(40920, 409, "重复请求内容不一致"),
    BATCH_BUSY(40921, 409, "该批次正在处理"),
    SOURCE_ALREADY_PROCESSED(40922, 409, "来源交易已处理，请核对已有记录"),
    DUPLICATE_REVIEW_REQUIRED(40923, 409, "疑似重复需先核对"),
    ENCRYPTED_REQUEST_REPLAY(40924, 409, "加密请求已受理，请重新提交"),
    PREVIEW_EXPIRED(41020, 410, "预览已过期，请重新上传"),
    IMPORT_CANCELLED(41021, 410, "批次已取消，请重新上传"),
    FILE_TOO_LARGE(41320, 413, "文件超过大小限制"),
    ROW_LIMIT_EXCEEDED(41321, 413, "账单超过交易行数限制"),
    EXPANSION_LIMIT(41322, 413, "文件展开超过安全限制"),
    ENCRYPTED_BODY_TOO_LARGE(41323, 413, "加密请求体超过大小限制"),
    NEEDS_INPUT(42220, 422, "请补充必要信息"),
    INVALID_REFERENCE(42221, 422, "关联记录不可用于当前操作"),
    IMPORT_CAPACITY(42920, 429, "导入繁忙，请稍后重试"),
    INTERNAL_ERROR(50000, 500, "服务暂时不可用"),
    REDIS_UNAVAILABLE(50301, 503, "认证服务暂时不可用"),
    KEY_UNAVAILABLE(50320, 503, "数据保护服务暂时不可用"),
    ENCRYPTED_REQUEST_CAPACITY(50321, 503, "加密请求服务繁忙，请稍后重试");

    /** 稳定结果码。 */
    private final int code;
    /** HTTP 状态。 */
    private final int httpStatus;
    /** 安全展示模板，不得拼接未受约束的外部原文。 */
    private final String message;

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
