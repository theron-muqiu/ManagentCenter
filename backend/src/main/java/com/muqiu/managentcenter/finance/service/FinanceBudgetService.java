package com.muqiu.managentcenter.finance.service;

import com.muqiu.managentcenter.common.ApiException;
import com.muqiu.managentcenter.common.ErrorCode;
import com.muqiu.managentcenter.common.PageData;
import com.muqiu.managentcenter.finance.dto.SaveBudgetRequest;
import com.muqiu.managentcenter.finance.repository.FinanceBudgetRepository;
import com.muqiu.managentcenter.finance.repository.FinanceCategoryRepository;
import com.muqiu.managentcenter.finance.repository.FinanceReportRepository;
import com.muqiu.managentcenter.finance.vo.BudgetMonthSummaryView;
import com.muqiu.managentcenter.finance.vo.BudgetProgressItem;
import com.muqiu.managentcenter.finance.vo.BudgetProgressView;
import com.muqiu.managentcenter.finance.vo.BudgetView;
import com.muqiu.managentcenter.finance.vo.CategoryBudgetView;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 月度预算业务：整月保存、使用进度与状态判定。 */
@Service
public class FinanceBudgetService {
    /** 业务节点日志。 */
    private static final Logger log = LoggerFactory.getLogger(FinanceBudgetService.class);
    /** 账本上下文。 */
    private final FinanceBookService bookService;
    /** 预算数据访问。 */
    private final FinanceBudgetRepository budgets;
    /** 分类业务。 */
    private final FinanceCategoryService categoryService;
    /** 分类数据访问。 */
    private final FinanceCategoryRepository categoryRepository;
    /** 统计聚合。 */
    private final FinanceReportRepository reports;

    /** 注入预算相关依赖。 */
    public FinanceBudgetService(FinanceBookService bookService, FinanceBudgetRepository budgets,
            FinanceCategoryService categoryService, FinanceCategoryRepository categoryRepository,
            FinanceReportRepository reports) {
        this.bookService = bookService;
        this.budgets = budgets;
        this.categoryService = categoryService;
        this.categoryRepository = categoryRepository;
        this.reports = reports;
    }

    /** 查询指定月份的预算配置。 */
    @Transactional
    public BudgetView view(String monthRaw) {
        BookContext book = bookService.currentBook();
        YearMonth month = FinanceSupport.requireMonth(monthRaw);
        LocalDate monthDate = month.atDay(1);
        List<FinanceBudgetRepository.BudgetRow> rows = budgets.listByMonth(book.id(), monthDate);
        BigDecimal total = null;
        Map<Long, BigDecimal> categoryAmounts = new LinkedHashMap<>();
        for (FinanceBudgetRepository.BudgetRow row : rows) {
            if (row.scope() == 0) total = row.amount();
            else categoryAmounts.put(row.categoryId(), row.amount());
        }
        boolean configured = !rows.isEmpty();
        List<CategoryBudgetView> categoryBudgets = new ArrayList<>();
        for (Map.Entry<Long, BigDecimal> entry : categoryAmounts.entrySet()) {
            FinanceCategoryRepository.CategoryRow category = categoryRepository.find(book.id(), entry.getKey());
            categoryBudgets.add(new CategoryBudgetView(Long.toString(entry.getKey()),
                    category == null ? null : category.name(), FinanceSupport.money(entry.getValue())));
        }
        return new BudgetView(month.toString(), configured,
                total == null ? null : FinanceSupport.money(total), categoryBudgets, null);
    }

    /** 整月保存预算配置，分类预算只接受启用的一级支出分类。 */
    @Transactional
    public BudgetView save(String monthRaw, SaveBudgetRequest request) {
        BookContext book = bookService.currentBook();
        YearMonth month = FinanceSupport.requireMonth(monthRaw);
        BigDecimal totalAmount = FinanceSupport.requireBudgetAmount(request.totalAmount());
        Map<Long, BigDecimal> categoryAmounts = new LinkedHashMap<>();
        if (request.categoryBudgets() != null) {
            for (SaveBudgetRequest.CategoryAmount item : request.categoryBudgets()) {
                long categoryId = parseId(item.categoryId());
                if (categoryAmounts.containsKey(categoryId)) {
                    throw new ApiException(ErrorCode.INVALID_INPUT, "分类预算存在重复分类");
                }
                categoryService.requireTopExpenseCategory(book.id(), categoryId);
                categoryAmounts.put(categoryId, FinanceSupport.requireBudgetAmount(item.amount()));
            }
        }
        BigDecimal categoryTotal = categoryAmounts.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        budgets.replaceMonth(book.id(), month.atDay(1), categoryAmounts, totalAmount);
        boolean overTotal = categoryTotal.compareTo(totalAmount) > 0;
        log.info("[记账] 保存预算待提交 month={} categoryCount={} overTotal={}", month, categoryAmounts.size(), overTotal);
        BudgetView view = view(month.toString());
        return new BudgetView(view.month(), view.configured(), view.totalAmount(), view.categoryBudgets(), overTotal);
    }

    /** 查询预算使用进度与状态。 */
    @Transactional
    public BudgetProgressView progress(String monthRaw) {
        BookContext book = bookService.currentBook();
        YearMonth month = FinanceSupport.requireMonth(monthRaw);
        LocalDate monthDate = month.atDay(1);
        List<FinanceBudgetRepository.BudgetRow> rows = budgets.listByMonth(book.id(), monthDate);
        if (rows.isEmpty()) {
            return new BudgetProgressView(month.toString(), false, null, List.of());
        }
        BigDecimal total = null;
        Map<Long, BigDecimal> categoryAmounts = new LinkedHashMap<>();
        for (FinanceBudgetRepository.BudgetRow row : rows) {
            if (row.scope() == 0) total = row.amount();
            else categoryAmounts.put(row.categoryId(), row.amount());
        }
        FinanceSupport.MonthRange range = FinanceSupport.monthRange(month, book.zone());
        Map<Long, BigDecimal> used = new LinkedHashMap<>();
        BigDecimal usedTotal = BigDecimal.ZERO;
        for (FinanceReportRepository.BudgetUsage usage :
                reports.budgetUsage(book.id(), range.from(), range.toExclusive())) {
            BigDecimal amount = usage.expense().subtract(usage.refund());
            used.put(usage.categoryId(), amount);
            usedTotal = usedTotal.add(amount);
        }
        BudgetProgressItem totalItem = total == null ? null : progressItem(0, 0L, null, total, usedTotal);
        List<BudgetProgressItem> categories = new ArrayList<>();
        for (Map.Entry<Long, BigDecimal> entry : categoryAmounts.entrySet()) {
            FinanceCategoryRepository.CategoryRow category = categoryRepository.find(book.id(), entry.getKey());
            BigDecimal categoryUsed = used.getOrDefault(entry.getKey(), BigDecimal.ZERO);
            categories.add(progressItem(1, entry.getKey(), category == null ? null : category.name(),
                    entry.getValue(), categoryUsed));
        }
        return new BudgetProgressView(month.toString(), true, totalItem, categories);
    }

    /** 分页查询历史月份预算概要。 */
    @Transactional
    public PageData<BudgetMonthSummaryView> history(int page, int size) {
        BookContext book = bookService.currentBook();
        List<LocalDate> months = budgets.pageMonths(book.id(), page, size);
        long total = budgets.countMonths(book.id());
        List<BudgetMonthSummaryView> items = new ArrayList<>();
        for (LocalDate monthDate : months) {
            BudgetProgressView progress = progress(YearMonth.from(monthDate).toString());
            BudgetProgressItem item = progress.total();
            if (item == null) continue;
            items.add(new BudgetMonthSummaryView(progress.month(), item.budgetAmount(), item.usedAmount(),
                    item.usageRate(), item.status()));
        }
        return new PageData<>(items, total, page, size);
    }

    /** 装配单个预算进度，使用率与状态按统一阈值判定。 */
    private BudgetProgressItem progressItem(int scope, long categoryId, String categoryName, BigDecimal budget,
            BigDecimal used) {
        BigDecimal rate = FinanceSupport.usageRate(used, budget);
        return new BudgetProgressItem(scope, Long.toString(categoryId), categoryName, FinanceSupport.money(budget),
                FinanceSupport.money(used), rate == null ? "0.00" : rate.toPlainString(),
                FinanceSupport.budgetStatus(rate));
    }

    /** 解析十进制标识。 */
    private long parseId(String raw) {
        try {
            long value = Long.parseLong(raw == null ? "" : raw.strip());
            if (value <= 0) throw new ApiException(ErrorCode.INVALID_INPUT);
            return value;
        } catch (NumberFormatException invalid) {
            throw new ApiException(ErrorCode.INVALID_INPUT);
        }
    }
}
