package com.muqiu.managentcenter.common.enums.privacy;

/** 隐私迁移阶段，固定整型编码不可重排。 */
public enum PrivacyMigrationState {
    /** 准备。 */ PREPARED(0, "准备"),
    /** 已回填。 */ BACKFILLED(1, "已回填"),
    /** 已切换。 */ SWITCHED(2, "已切换"),
    /** 准许清理。 */ CLEANUP_APPROVED(3, "准许清理");

    /** 固定持久化与接口编码。 */
    private final int code;
    /** 中文展示名。 */
    private final String label;

    PrivacyMigrationState(int code, String label) {
        this.code = code;
        this.label = label;
    }

    /** 返回固定编码。 */
    public int code() { return code; }

    /** 返回展示名，不得用于存储或业务判断。 */
    public String label() { return label; }

    /** 按编码解析，未知编码一律拒绝。 */
    public static PrivacyMigrationState of(int code) {
        for (PrivacyMigrationState value : values()) if (value.code == code) return value;
        throw new IllegalArgumentException("unknown enum code");
    }
}
