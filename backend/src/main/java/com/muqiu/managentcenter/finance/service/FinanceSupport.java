package com.muqiu.managentcenter.finance.service;

import com.muqiu.managentcenter.common.ApiException;
import com.muqiu.managentcenter.common.ErrorCode;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;

/** 记账模块共用的金额、时间与月份换算规则，前后端同口径。 */
public final class FinanceSupport {
    /** 单笔金额上限，沿用需求确认口径。 */
    public static final BigDecimal MAX_AMOUNT = new BigDecimal("999999.99");
    /** 期初余额绝对值上限（支持负数）。 */
    public static final BigDecimal MAX_OPENING_BALANCE = new BigDecimal("99999999.99");
    /** 商户长度上限。 */
    public static final int MERCHANT_MAX_LENGTH = 128;
    /** 备注长度上限。 */
    public static final int REMARK_MAX_LENGTH = 200;
    /** 回收站保留天数。 */
    public static final int RECYCLE_RETENTION_DAYS = 30;

    /** 仅静态规则，不允许实例化。 */
    private FinanceSupport() {}

    /** 解析并校验交易金额：两位小数、大于 0、不超过上限。 */
    public static BigDecimal requireAmount(String raw) {
        BigDecimal value = parseDecimal(raw, ErrorCode.AMOUNT_INVALID);
        if (value.signum() <= 0 || value.compareTo(MAX_AMOUNT) > 0) throw new ApiException(ErrorCode.AMOUNT_INVALID);
        return value;
    }

    /** 解析并校验预算金额，口径与交易金额一致。 */
    public static BigDecimal requireBudgetAmount(String raw) {
        return requireAmount(raw);
    }

    /** 解析并校验钱包期初余额：两位小数、允许为 0 或负数（绝对值不超过上限）。 */
    public static BigDecimal requireOpeningBalance(String raw) {
        BigDecimal value = parseDecimal(raw, ErrorCode.AMOUNT_INVALID);
        if (value.abs().compareTo(MAX_OPENING_BALANCE) > 0) throw new ApiException(ErrorCode.AMOUNT_INVALID);
        return value;
    }

    /** 解析金额字面量并按两位小数校验精度。 */
    private static BigDecimal parseDecimal(String raw, ErrorCode error) {
        if (raw == null || raw.isBlank()) throw new ApiException(error);
        BigDecimal value;
        try {
            value = new BigDecimal(raw.strip());
        } catch (NumberFormatException invalid) {
            throw new ApiException(error);
        }
        if (value.scale() > 2) throw new ApiException(error);
        return value.setScale(2, RoundingMode.UNNECESSARY);
    }

    /** 金额对外输出为两位小数字符串，空值按 0 输出。 */
    public static String money(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    /** 解析 UTC ISO 8601 时间，允许 Z 或显式偏移。 */
    public static Instant requireInstant(String raw) {
        if (raw == null || raw.isBlank()) throw new ApiException(ErrorCode.INVALID_INPUT);
        try {
            return OffsetDateTime.parse(raw.strip()).toInstant();
        } catch (DateTimeParseException invalid) {
            throw new ApiException(ErrorCode.INVALID_INPUT);
        }
    }

    /** 转为数据库使用的 UTC 时间。 */
    public static LocalDateTime toUtc(Instant instant) {
        return LocalDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    /** 数据库 UTC 时间转为对外时间。 */
    public static Instant toInstant(LocalDateTime utc) {
        return utc == null ? null : utc.toInstant(ZoneOffset.UTC);
    }

    /** 校验文本长度（按 Unicode 码点计数）并返回裁剪首尾空白后的值，空值归一为 NULL。 */
    public static String optionalText(String raw, int maxLength) {
        if (raw == null) return null;
        String value = raw.strip();
        if (value.isEmpty()) return null;
        if (value.codePointCount(0, value.length()) > maxLength) throw new ApiException(ErrorCode.INVALID_INPUT);
        return value;
    }

    /** 服务端脱敏占位字符：出现即判定为“想把脱敏值写回”，必须拒绝。 */
    public static final char MASK_CHAR = '*';

    /** 可选隐私文本：拒绝脱敏占位，避免把展示值当原文回写。 */
    public static String optionalPrivateText(String raw, int maxLength) {
        String value = optionalText(raw, maxLength);
        if (value != null && value.indexOf(MASK_CHAR) >= 0) throw new ApiException(ErrorCode.INVALID_INPUT);
        return value;
    }

    /** 必填名称：裁剪首尾空白后非空且不超过上限。 */
    public static String requireName(String raw, int maxLength) {
        String value = optionalText(raw, maxLength);
        if (value == null) throw new ApiException(ErrorCode.INVALID_INPUT);
        return value;
    }

    /** 解析月份参数 YYYY-MM。 */
    public static YearMonth requireMonth(String raw) {
        if (raw == null || raw.isBlank()) throw new ApiException(ErrorCode.INVALID_INPUT);
        try {
            return YearMonth.parse(raw.strip());
        } catch (DateTimeParseException invalid) {
            throw new ApiException(ErrorCode.INVALID_INPUT);
        }
    }

    /** 当前账本时区下的月份。 */
    public static YearMonth currentMonth(java.time.ZoneId zone) {
        return YearMonth.from(LocalDate.now(zone));
    }

    /** 月份在账本时区下的 UTC 时间区间，左闭右开。 */
    public static MonthRange monthRange(YearMonth month, java.time.ZoneId zone) {
        LocalDateTime from = LocalDateTime.ofInstant(month.atDay(1).atStartOfDay(zone).toInstant(), ZoneOffset.UTC);
        LocalDateTime to = LocalDateTime.ofInstant(month.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant(), ZoneOffset.UTC);
        return new MonthRange(from, to);
    }

    /** 月份 UTC 区间。 */
    public record MonthRange(
            /** 起始时间（含）。 */ LocalDateTime from,
            /** 结束时间（不含）。 */ LocalDateTime toExclusive) {}

    /** 预算状态：使用率小于 80 为正常，80 至不足 100 为接近，达到 100 为超出。 */
    public static int budgetStatus(BigDecimal usageRate) {
        if (usageRate == null) return 0;
        if (usageRate.compareTo(new BigDecimal("100")) >= 0) return 2;
        if (usageRate.compareTo(new BigDecimal("80")) >= 0) return 1;
        return 0;
    }

    /** 使用率百分比，两位小数。 */
    public static BigDecimal usageRate(BigDecimal used, BigDecimal budget) {
        if (budget == null || budget.signum() == 0) return null;
        return used.multiply(new BigDecimal("100")).divide(budget, 2, RoundingMode.HALF_UP);
    }
}
