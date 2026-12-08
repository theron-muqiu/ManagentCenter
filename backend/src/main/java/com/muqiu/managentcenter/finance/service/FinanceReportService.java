package com.muqiu.managentcenter.finance.service;

import com.muqiu.managentcenter.common.ApiException;
import com.muqiu.managentcenter.common.ErrorCode;
import com.muqiu.managentcenter.common.enums.finance.CategoryType;
import com.muqiu.managentcenter.common.enums.finance.EnableStatus;
import com.muqiu.managentcenter.finance.repository.FinanceReportRepository;
import com.muqiu.managentcenter.finance.vo.AccountAnalysisView;
import com.muqiu.managentcenter.finance.vo.AccountView;
import com.muqiu.managentcenter.finance.vo.CategoryStatResult;
import com.muqiu.managentcenter.finance.vo.CategoryStatView;
import com.muqiu.managentcenter.finance.vo.DashboardView;
import com.muqiu.managentcenter.finance.vo.MaxExpenseView;
import com.muqiu.managentcenter.finance.vo.MonthSummaryView;
import com.muqiu.managentcenter.finance.vo.StatsPanelView;
import com.muqiu.managentcenter.finance.vo.TransactionView;
import com.muqiu.managentcenter.finance.vo.TrendPoint;
import com.muqiu.managentcenter.finance.vo.TrendView;
import com.muqiu.managentcenter.finance.vo.YearlyReportView;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.time.temporal.WeekFields;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 统计分析业务：统一收支口径、分类归属与趋势分桶。 */
@Service
public class FinanceReportService {
    /** 业务节点日志。 */
    private static final Logger log = LoggerFactory.getLogger(FinanceReportService.class);
    /** 趋势区间最大月份数。 */
    private static final int MAX_TREND_MONTHS = 24;
    /** 账本上下文。 */
    private final FinanceBookService bookService;
    /** 统计聚合。 */
    private final FinanceReportRepository reports;
    /** 账户业务。 */
    private final FinanceAccountService accountService;
    /** 分类业务。 */
    private final FinanceCategoryService categoryService;
    /** 交易业务，用于最近交易与高额消费列表。 */
    private final FinanceTransactionService transactionService;

    /** 注入统计相关依赖。 */
    public FinanceReportService(FinanceBookService bookService, FinanceReportRepository reports,
            FinanceAccountService accountService, FinanceCategoryService categoryService,
            FinanceTransactionService transactionService) {
        this.bookService = bookService;
        this.reports = reports;
        this.accountService = accountService;
        this.categoryService = categoryService;
        this.transactionService = transactionService;
    }

    /** 月度收支汇总。 */
    @Transactional
    public MonthSummaryView summary(String monthRaw, String categoryId, String accountId) {
        BookContext book = bookService.currentBook();
        YearMonth month = monthRaw == null || monthRaw.isBlank()
                ? FinanceSupport.currentMonth(book.zone()) : FinanceSupport.requireMonth(monthRaw);
        log.info("[记账] 月度汇总 month={}", month);
        return summaryOf(book, month, categoryService.idsIncludingChildren(book.id(), categoryId),
                accountId == null || accountId.isBlank() ? null : Long.parseLong(accountId.strip()));
    }

    /** 财务总览。 */
    @Transactional
    public DashboardView dashboard(String monthRaw) {
        BookContext book = bookService.currentBook();
        YearMonth month = monthRaw == null || monthRaw.isBlank()
                ? FinanceSupport.currentMonth(book.zone()) : FinanceSupport.requireMonth(monthRaw);
        MonthSummaryView summary = summaryOf(book, month, List.of(), null);
        List<AccountView> accounts = accountService.list(null);
        BigDecimal totalAssets = accounts.stream().map(view -> new BigDecimal(view.currentBalance()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        log.info("[记账] 财务总览 month={}", month);
        return new DashboardView(month.toString(), summary, FinanceSupport.money(totalAssets), accounts,
                categoryRanking(book, month, month, CategoryType.EXPENSE.code(), 10),
                transactionService.recent(book.id(), 10));
    }

    /** 收支趋势，按日、周或月分桶。 */
    @Transactional
    public TrendView trend(String fromRaw, String toRaw, String granularityRaw) {
        BookContext book = bookService.currentBook();
        YearMonth from = FinanceSupport.requireMonth(fromRaw);
        YearMonth to = FinanceSupport.requireMonth(toRaw);
        if (to.isBefore(from)) throw new ApiException(ErrorCode.INVALID_INPUT);
        if (ChronoUnit.MONTHS.between(from, to) >= MAX_TREND_MONTHS) {
            throw new ApiException(ErrorCode.INVALID_INPUT, "趋势区间不能超过 24 个月");
        }
        String granularity = granularityRaw == null || granularityRaw.isBlank() ? "MONTH" : granularityRaw.strip().toUpperCase();
        if (!List.of("DAY", "WEEK", "MONTH").contains(granularity)) throw new ApiException(ErrorCode.INVALID_INPUT);
        FinanceSupport.MonthRange range = FinanceSupport.monthRange(from, book.zone());
        FinanceSupport.MonthRange endRange = FinanceSupport.monthRange(to, book.zone());
        List<FinanceReportRepository.DailyTotal> daily = reports.dailyTotals(book.id(), range.from(),
                endRange.toExclusive(), offsetMinutes(book.zone(), range.from()));
        log.info("[记账] 收支趋势 granularity={} monthCount={}", granularity, ChronoUnit.MONTHS.between(from, to) + 1);
        return new TrendView(granularity, bucket(daily, from, to, granularity));
    }

    /** 分类统计，二级分类归入一级分类。 */
    @Transactional
    public CategoryStatResult categories(String monthRaw, Integer type) {
        BookContext book = bookService.currentBook();
        YearMonth month = monthRaw == null || monthRaw.isBlank()
                ? FinanceSupport.currentMonth(book.zone()) : FinanceSupport.requireMonth(monthRaw);
        int direction = type == null ? CategoryType.EXPENSE.code() : CategoryType.of(type).code();
        FinanceSupport.MonthRange range = FinanceSupport.monthRange(month, book.zone());
        List<FinanceReportRepository.CategoryTotal> totals =
                reports.categoryTotals(book.id(), range.from(), range.toExclusive(), direction);
        BigDecimal total = totals.stream().map(FinanceReportRepository.CategoryTotal::amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        log.info("[记账] 分类统计 month={} type={}", month, direction);
        return new CategoryStatResult(month.toString(), direction, FinanceSupport.money(total),
                toCategoryStats(totals, total));
    }

    /** 账户分析，默认统计本年 1 月至当前月。 */
    @Transactional
    public List<AccountAnalysisView> accounts(String fromRaw, String toRaw) {
        BookContext book = bookService.currentBook();
        YearMonth current = FinanceSupport.currentMonth(book.zone());
        YearMonth from = fromRaw == null || fromRaw.isBlank() ? YearMonth.of(current.getYear(), 1) : FinanceSupport.requireMonth(fromRaw);
        YearMonth to = toRaw == null || toRaw.isBlank() ? current : FinanceSupport.requireMonth(toRaw);
        if (to.isBefore(from)) throw new ApiException(ErrorCode.INVALID_INPUT);
        FinanceSupport.MonthRange range = FinanceSupport.monthRange(from, book.zone());
        FinanceSupport.MonthRange endRange = FinanceSupport.monthRange(to, book.zone());
        Map<Long, FinanceReportRepository.AccountTotal> totals = new LinkedHashMap<>();
        for (FinanceReportRepository.AccountTotal total : reports.accountTotals(book.id(), range.from(), endRange.toExclusive())) {
            totals.put(total.accountId(), total);
        }
        List<AccountAnalysisView> views = new ArrayList<>();
        for (AccountView account : accountService.list(null)) {
            long accountId = Long.parseLong(account.id());
            FinanceReportRepository.AccountTotal total = totals.get(accountId);
            views.add(new AccountAnalysisView(account.id(), account.name(), account.accountType(), account.currentBalance(),
                    FinanceSupport.money(total == null ? null : total.income()),
                    FinanceSupport.money(total == null ? null : total.expense()),
                    FinanceSupport.money(total == null ? null : total.refund()),
                    FinanceSupport.money(total == null ? null : total.transferIn()),
                    FinanceSupport.money(total == null ? null : total.transferOut()),
                    FinanceSupport.money(total == null ? null : total.adjustmentIn()),
                    FinanceSupport.money(total == null ? null : total.adjustmentOut())));
        }
        log.info("[记账] 账户分析 accountCount={}", views.size());
        return views;
    }

    /** 年度报告，固定输出 12 个月桶。 */
    @Transactional
    public YearlyReportView yearly(Integer yearRaw) {
        BookContext book = bookService.currentBook();
        int year = yearRaw == null ? FinanceSupport.currentMonth(book.zone()).getYear() : yearRaw;
        YearMonth from = YearMonth.of(year, 1);
        YearMonth to = YearMonth.of(year, 12);
        FinanceSupport.MonthRange range = FinanceSupport.monthRange(from, book.zone());
        FinanceSupport.MonthRange endRange = FinanceSupport.monthRange(to, book.zone());
        List<FinanceReportRepository.DailyTotal> daily = reports.dailyTotals(book.id(), range.from(),
                endRange.toExclusive(), offsetMinutes(book.zone(), range.from()));
        List<TrendPoint> months = bucket(daily, from, to, "MONTH");
        BigDecimal income = BigDecimal.ZERO;
        BigDecimal expense = BigDecimal.ZERO;
        BigDecimal refund = BigDecimal.ZERO;
        String maxMonth = null;
        BigDecimal maxMonthExpense = BigDecimal.ZERO;
        for (TrendPoint point : months) {
            income = income.add(new BigDecimal(point.income()));
            expense = expense.add(new BigDecimal(point.expense()));
            refund = refund.add(new BigDecimal(point.refund()));
            BigDecimal monthExpense = new BigDecimal(point.expense());
            if (monthExpense.signum() > 0 && monthExpense.compareTo(maxMonthExpense) > 0) {
                maxMonthExpense = monthExpense;
                maxMonth = point.period();
            }
        }
        BigDecimal balance = income.add(refund).subtract(expense);
        FinanceReportRepository.MaxExpense max = reports.maxExpense(book.id(), range.from(), endRange.toExclusive());
        MaxExpenseView maxExpense = max == null ? null : new MaxExpenseView(Long.toString(max.transactionId()),
                FinanceSupport.money(max.amount()), FinanceSupport.toInstant(max.occurredAt()), max.categoryName());
        log.info("[记账] 年度报告 year={}", year);
        return new YearlyReportView(year, FinanceSupport.money(income), FinanceSupport.money(expense),
                FinanceSupport.money(refund), FinanceSupport.money(balance), months, maxExpense, maxMonth,
                categoryRanking(book, from, to, CategoryType.EXPENSE.code(), Integer.MAX_VALUE));
    }

    /** 月度汇总计算，筛选条件与交易列表一致。 */
    private MonthSummaryView summaryOf(BookContext book, YearMonth month, List<Long> categoryIds, Long accountId) {
        FinanceSupport.MonthRange range = FinanceSupport.monthRange(month, book.zone());
        FinanceReportRepository.Totals totals = reports.totals(book.id(), range.from(), range.toExclusive(),
                categoryIds, accountId);
        BigDecimal income = totals.income();
        BigDecimal expense = totals.expense();
        BigDecimal refund = totals.refund();
        BigDecimal netExpense = expense.subtract(refund);
        BigDecimal balance = income.add(refund).subtract(expense);
        String savingsRate = income.signum() == 0 ? null
                : balance.multiply(new BigDecimal("100")).divide(income, 2, RoundingMode.HALF_UP).toPlainString();
        return new MonthSummaryView(month.toString(), FinanceSupport.money(income), FinanceSupport.money(expense),
                FinanceSupport.money(refund), FinanceSupport.money(netExpense), FinanceSupport.money(balance),
                savingsRate, totals.transactionCount());
    }

    /** 一级分类排行，最多返回指定条数。 */
    private List<CategoryStatView> categoryRanking(BookContext book, YearMonth from, YearMonth to, int type, int limit) {
        FinanceSupport.MonthRange range = FinanceSupport.monthRange(from, book.zone());
        FinanceSupport.MonthRange endRange = FinanceSupport.monthRange(to, book.zone());
        List<FinanceReportRepository.CategoryTotal> totals =
                reports.categoryTotals(book.id(), range.from(), endRange.toExclusive(), type);
        BigDecimal total = totals.stream().map(FinanceReportRepository.CategoryTotal::amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        List<CategoryStatView> stats = toCategoryStats(totals, total);
        return stats.size() > limit ? stats.subList(0, limit) : stats;
    }

    /** 装配分类统计并计算占比。 */
    private List<CategoryStatView> toCategoryStats(List<FinanceReportRepository.CategoryTotal> totals, BigDecimal total) {
        List<CategoryStatView> stats = new ArrayList<>();
        for (FinanceReportRepository.CategoryTotal row : totals) {
            String ratio = total.signum() == 0 ? "0.00"
                    : row.amount().multiply(new BigDecimal("100")).divide(total, 2, RoundingMode.HALF_UP).toPlainString();
            stats.add(new CategoryStatView(Long.toString(row.categoryId()), row.categoryName(),
                    FinanceSupport.money(row.amount()), ratio));
        }
        return stats;
    }

    /** 按粒度把按日聚合数据分桶并补零，期间标签按账本本地日期生成。 */
    private List<TrendPoint> bucket(List<FinanceReportRepository.DailyTotal> daily, YearMonth from, YearMonth to,
            String granularity) {
        Map<String, BigDecimal[]> sums = new TreeMap<>();
        LocalDate start = from.atDay(1);
        LocalDate end = to.atEndOfMonth();
        for (LocalDate cursor = start; !cursor.isAfter(end); cursor = cursor.plusDays(1)) {
            sums.put(periodOf(cursor, granularity), new BigDecimal[] {BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO});
        }
        for (FinanceReportRepository.DailyTotal row : daily) {
            LocalDate date = LocalDate.parse(row.day());
            BigDecimal[] target = sums.get(periodOf(date, granularity));
            if (target == null) continue;
            target[0] = target[0].add(row.income());
            target[1] = target[1].add(row.expense());
            target[2] = target[2].add(row.refund());
        }
        List<TrendPoint> points = new ArrayList<>();
        for (Map.Entry<String, BigDecimal[]> entry : sums.entrySet()) {
            BigDecimal income = entry.getValue()[0];
            BigDecimal expense = entry.getValue()[1];
            BigDecimal refund = entry.getValue()[2];
            points.add(new TrendPoint(entry.getKey(), FinanceSupport.money(income), FinanceSupport.money(expense),
                    FinanceSupport.money(refund), FinanceSupport.money(income.add(refund).subtract(expense))));
        }
        return points;
    }

    /** 统计面板统一聚合：多钱包走马灯、多粒度折线、支出分类 TOP10 条形图与全类型饼图、高额 TOP10 记录。 */
    @Transactional(readOnly = true)
    public StatsPanelView statsPanel(String fromRaw, String toRaw, String granularityRaw, String categoryLevelRaw) {
        BookContext book = bookService.currentBook();
        YearMonth currentMonth = FinanceSupport.currentMonth(book.zone());
        LocalDate start = parseLocalDate(fromRaw, currentMonth.atDay(1));
        LocalDate end = parseLocalDate(toRaw, currentMonth.atEndOfMonth());
        if (end.isBefore(start)) {
            throw new ApiException(ErrorCode.INVALID_INPUT, "结束日期不能早于开始日期");
        }
        String granularity = granularityRaw == null || granularityRaw.isBlank()
                ? "DAY" : granularityRaw.strip().toUpperCase();
        if (!List.of("DAY", "WEEK", "MONTH", "YEAR").contains(granularity)) {
            throw new ApiException(ErrorCode.INVALID_INPUT);
        }
        String categoryLevel = categoryLevelRaw == null || categoryLevelRaw.isBlank()
                ? "PARENT" : categoryLevelRaw.strip().toUpperCase();
        if (!List.of("PARENT", "LEAF").contains(categoryLevel)) {
            throw new ApiException(ErrorCode.INVALID_INPUT);
        }

        LocalDateTime utcFrom = FinanceSupport.toUtc(start.atStartOfDay(book.zone()).toInstant());
        LocalDateTime utcToExclusive = FinanceSupport.toUtc(end.plusDays(1).atStartOfDay(book.zone()).toInstant());

        List<AccountView> enabledAccounts = accountService.list(EnableStatus.ENABLED.code());
        Map<Long, FinanceReportRepository.AccountTotal> accountTotalsById = new LinkedHashMap<>();
        for (FinanceReportRepository.AccountTotal row : reports.accountTotals(book.id(), utcFrom, utcToExclusive)) {
            accountTotalsById.put(row.accountId(), row);
        }
        BigDecimal totalBalance = BigDecimal.ZERO;
        List<StatsPanelView.WalletStat> wallets = new ArrayList<>();
        for (AccountView acc : enabledAccounts) {
            BigDecimal bal = new BigDecimal(acc.currentBalance());
            totalBalance = totalBalance.add(bal);
            var stat = accountTotalsById.get(Long.parseLong(acc.id()));
            wallets.add(new StatsPanelView.WalletStat(
                    acc.id(), acc.name(), acc.accountType(), acc.icon(), acc.color(),
                    FinanceSupport.money(bal),
                    FinanceSupport.money(stat == null ? BigDecimal.ZERO : stat.income()),
                    FinanceSupport.money(stat == null ? BigDecimal.ZERO : stat.expense()),
                    FinanceSupport.money(stat == null ? BigDecimal.ZERO : stat.transferIn()),
                    FinanceSupport.money(stat == null ? BigDecimal.ZERO : stat.transferOut())));
        }

        List<FinanceReportRepository.DailyTotal> daily = reports.dailyTotals(
                book.id(), utcFrom, utcToExclusive, offsetMinutes(book.zone(), utcFrom));
        List<StatsPanelView.TrendSeriesPoint> trendPoints = buildTrendSeries(daily, start, end, granularity);
        BigDecimal periodIncome = BigDecimal.ZERO;
        BigDecimal periodExpense = BigDecimal.ZERO;
        for (StatsPanelView.TrendSeriesPoint pt : trendPoints) {
            periodIncome = periodIncome.add(new BigDecimal(pt.income()));
            periodExpense = periodExpense.add(new BigDecimal(pt.expense()));
        }
        BigDecimal periodNet = periodIncome.subtract(periodExpense);

        List<FinanceReportRepository.CategoryAgg> catAggs = reports.expenseCategoryAgg(
                book.id(), utcFrom, utcToExclusive, "PARENT".equals(categoryLevel));
        BigDecimal catTotal = catAggs.stream()
                .map(FinanceReportRepository.CategoryAgg::amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        List<StatsPanelView.CategoryShareStat> pie = new ArrayList<>();
        for (FinanceReportRepository.CategoryAgg agg : catAggs) {
            String ratio = catTotal.signum() == 0 ? "0.0000"
                    : agg.amount().divide(catTotal, 4, RoundingMode.HALF_UP).toPlainString();
            pie.add(new StatsPanelView.CategoryShareStat(
                    Long.toString(agg.categoryId()), agg.categoryName(), agg.parentCategoryName(),
                    FinanceSupport.money(agg.amount()), ratio, agg.count()));
        }
        List<StatsPanelView.CategoryShareStat> top10Cats = pie.size() > 10 ? pie.subList(0, 10) : pie;
        List<TransactionView> top10Expenses = transactionService.viewsByIds(
                book.id(), reports.top10ExpenseIds(book.id(), utcFrom, utcToExclusive));

        log.info("[记账] 统计面板 from={} to={} granularity={} wallets={} cats={}",
                start, end, granularity, wallets.size(), pie.size());
        return new StatsPanelView(
                start.toString(), end.toString(), granularity,
                FinanceSupport.money(totalBalance), FinanceSupport.money(periodExpense),
                FinanceSupport.money(periodIncome), FinanceSupport.money(periodNet),
                wallets, trendPoints, top10Cats, pie, top10Expenses);
    }

    private LocalDate parseLocalDate(String raw, LocalDate fallback) {
        if (raw == null || raw.isBlank()) return fallback;
        try {
            return LocalDate.parse(raw.strip());
        } catch (java.time.format.DateTimeParseException invalid) {
            throw new ApiException(ErrorCode.INVALID_INPUT);
        }
    }

    private List<StatsPanelView.TrendSeriesPoint> buildTrendSeries(
            List<FinanceReportRepository.DailyTotal> daily, LocalDate start, LocalDate end, String granularity) {
        Map<String, BigDecimal[]> sums = new LinkedHashMap<>();
        for (LocalDate cursor = start; !cursor.isAfter(end); cursor = cursor.plusDays(1)) {
            sums.putIfAbsent(periodOf(cursor, granularity), new BigDecimal[] {BigDecimal.ZERO, BigDecimal.ZERO});
        }
        for (FinanceReportRepository.DailyTotal row : daily) {
            LocalDate date = LocalDate.parse(row.day());
            BigDecimal[] target = sums.get(periodOf(date, granularity));
            if (target == null) continue;
            target[0] = target[0].add(row.income());
            target[1] = target[1].add(row.expense());
        }
        List<StatsPanelView.TrendSeriesPoint> points = new ArrayList<>();
        for (Map.Entry<String, BigDecimal[]> entry : sums.entrySet()) {
            BigDecimal income = entry.getValue()[0];
            BigDecimal expense = entry.getValue()[1];
            String bucket = entry.getKey();
            points.add(new StatsPanelView.TrendSeriesPoint(
                    bucket, labelOf(bucket, granularity),
                    FinanceSupport.money(expense), FinanceSupport.money(income),
                    FinanceSupport.money(income.subtract(expense))));
        }
        return points;
    }

    private String labelOf(String bucket, String granularity) {
        return switch (granularity) {
            case "DAY" -> bucket.length() >= 10 ? bucket.substring(5) : bucket;
            case "WEEK" -> bucket.contains("-W") ? bucket.substring(bucket.indexOf("-W") + 1) : bucket;
            default -> bucket;
        };
    }

    /** 期间标签：日为 YYYY-MM-DD、周为 YYYY-Www、月为 YYYY-MM、年为 YYYY。 */
    private String periodOf(LocalDate date, String granularity) {
        return switch (granularity) {
            case "DAY" -> date.toString();
            case "WEEK" -> {
                int week = date.get(WeekFields.ISO.weekOfWeekBasedYear());
                int weekYear = date.get(WeekFields.ISO.weekBasedYear());
                yield String.format("%d-W%02d", weekYear, week);
            }
            case "YEAR" -> Integer.toString(date.getYear());
            default -> YearMonth.from(date).toString();
        };
    }

    /** 计算账本时区相对 UTC 的偏移分钟数，用于按本地日期聚合。 */
    private int offsetMinutes(ZoneId zone, LocalDateTime utc) {
        return zone.getRules().getOffset(utc.toInstant(ZoneOffset.UTC)).getTotalSeconds() / 60;
    }
}

