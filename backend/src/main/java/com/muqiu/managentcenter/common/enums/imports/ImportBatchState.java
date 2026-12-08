package com.muqiu.managentcenter.common.enums.imports;

/** 导入批次状态，固定整型编码不可重排。 */
public enum ImportBatchState {
    /** 上传中。 */ UPLOADING(0, "上传中"),
    /** 解析中。 */ PARSING(1, "解析中"),
    /** 待核对。 */ PREVIEW(2, "待核对"),
    /** 入账中。 */ COMMITTING(3, "入账中"),
    /** 完成。 */ COMPLETED(4, "完成"),
    /** 部分成功。 */ PARTIAL(5, "部分成功"),
    /** 失败。 */ FAILED(6, "失败"),
    /** 已取消。 */ CANCELLED(7, "已取消"),
    /** 已过期。 */ EXPIRED(8, "已过期");

    /** 固定持久化与接口编码。 */
    private final int code;
    /** 中文展示名。 */
    private final String label;

    ImportBatchState(int code, String label) {
        this.code = code;
        this.label = label;
    }

    /** 返回固定编码。 */
    public int code() { return code; }

    /** 返回展示名，不得用于存储或业务判断。 */
    public String label() { return label; }

    /** 按编码解析，未知编码一律拒绝。 */
    public static ImportBatchState of(int code) {
        for (ImportBatchState value : values()) if (value.code == code) return value;
        throw new IllegalArgumentException("unknown enum code");
    }
}
