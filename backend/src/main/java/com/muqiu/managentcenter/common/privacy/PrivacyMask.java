package com.muqiu.managentcenter.common.privacy;

/** 服务端不可逆脱敏；脱敏结果不得回写数据库。 */
public final class PrivacyMask {
    private PrivacyMask() {
    }

    /** 名称类：保留首字符，其余以 * 代替，最长保留 2 个可见字符。 */
    public static String name(String value) {
        if (value == null || value.isBlank()) return null;
        String trimmed = value.strip();
        int visible = trimmed.length() <= 2 ? 1 : 2;
        return trimmed.substring(0, visible) + "*".repeat(Math.max(2, trimmed.length() - visible));
    }

    /** 编号类：保留前 4 位与后 4 位；过短则整体仅保留首字符。 */
    public static String identifier(String value) {
        if (value == null || value.isBlank()) return null;
        String trimmed = value.strip();
        if (trimmed.length() <= 10) return trimmed.substring(0, 1) + "***";
        return trimmed.substring(0, 4) + "****" + trimmed.substring(trimmed.length() - 4);
    }

    /** 手机号：保留前 3 位与后 2 位，中间以 * 代替；过短整体仅保留首字符。 */
    public static String phone(String value) {
        if (value == null || value.isBlank()) return null;
        String trimmed = value.strip();
        if (trimmed.length() <= 6) return trimmed.substring(0, 1) + "***";
        return trimmed.substring(0, 3) + "****" + trimmed.substring(trimmed.length() - 2);
    }

    /** 邮箱：本地名只保留首字符，域名保留；无 @ 时按编号规则处理。 */
    public static String email(String value) {
        if (value == null || value.isBlank()) return null;
        String trimmed = value.strip();
        int at = trimmed.indexOf('@');
        if (at <= 0 || at == trimmed.length() - 1) return identifier(trimmed);
        return trimmed.substring(0, 1) + "***" + trimmed.substring(at);
    }

    /** 自由文本：仅提示存在备注，不展示内容。 */
    public static String note(String value) {
        return value == null || value.isBlank() ? null : "已填写";
    }
}
