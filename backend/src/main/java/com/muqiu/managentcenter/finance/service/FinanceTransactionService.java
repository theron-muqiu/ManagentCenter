package com.muqiu.managentcenter.finance.service;

import com.muqiu.managentcenter.common.ApiException;
import com.muqiu.managentcenter.common.ErrorCode;
import com.muqiu.managentcenter.common.PageData;
import com.muqiu.managentcenter.finance.dto.CreateAdjustmentRequest;
import com.muqiu.managentcenter.finance.dto.CreateRefundRequest;
import com.muqiu.managentcenter.finance.dto.CreateTransactionRequest;
import com.muqiu.managentcenter.finance.dto.CreateTransferRequest;
import com.muqiu.managentcenter.finance.dto.TransactionQuery;
import com.muqiu.managentcenter.finance.dto.UpdateTransactionRequest;
import com.muqiu.managentcenter.finance.enums.AdjustmentDirection;
import com.muqiu.managentcenter.finance.enums.CategoryType;
import com.muqiu.managentcenter.finance.enums.TransactionSource;
import com.muqiu.managentcenter.finance.enums.TransactionType;
import com.muqiu.managentcenter.finance.repository.FinanceAccountRepository;
import com.muqiu.managentcenter.finance.repository.FinanceBookRepository;
import com.muqiu.managentcenter.finance.repository.FinanceCategoryRepository;
import com.muqiu.managentcenter.finance.repository.FinanceEntryRepository;
import com.muqiu.managentcenter.finance.repository.FinanceEntryRepository.EntryDraft;
import com.muqiu.managentcenter.finance.repository.FinanceTransactionRepository;
import com.muqiu.managentcenter.finance.vo.RecycleBinItemView;
import com.muqiu.managentcenter.finance.vo.TransactionDetail;
import com.muqiu.managentcenter.finance.vo.TransactionView;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 交易业务：按类型组织字段校验、流水构建、幂等入账与回收站维护。 */
@Service
public class FinanceTransactionService {
    /** 业务节点日志。 */
    private static final Logger log = LoggerFactory.getLogger(FinanceTransactionService.class);
    /** 交易编号前缀。 */
    private static final String NUMBER_PREFIX = "TX";
    /** 账本上下文。 */
    private final FinanceBookService bookService;
    /** 账户业务。 */
    private final FinanceAccountService accountService;
    /** 分类业务。 */
    private final FinanceCategoryService categoryService;
    /** 分类数据访问。 */
    private final FinanceCategoryRepository categoryRepository;
    /** 账户数据访问。 */
    private final FinanceAccountRepository accounts;
    /** 账本数据访问，用于当日序号加锁。 */
    private final FinanceBookRepository books;
    /** 交易数据访问。 */
    private final FinanceTransactionRepository transactions;
    /** 流水数据访问。 */
    private final FinanceEntryRepository entries;
    /** 流水构建。 */
    private final TransactionEntryBuilder entryBuilder;

    /** 注入交易相关依赖。 */
    public FinanceTransactionService(FinanceBookService bookService, FinanceAccountService accountService,
            FinanceCategoryService categoryService, FinanceCategoryRepository categoryRepository,
            FinanceAccountRepository accounts, FinanceBookRepository books,
            FinanceTransactionRepository transactions, FinanceEntryRepository entries,
            TransactionEntryBuilder entryBuilder) {
        this.bookService = bookService;
        this.accountService = accountService;
        this.categoryService = categoryService;
        this.categoryRepository = categoryRepository;
        this.accounts = accounts;
        this.books = books;
        this.transactions = transactions;
        this.entries = entries;
        this.entryBuilder = entryBuilder;
    }

    /** 新增收入或支出。 */
    @Transactional
    public TransactionView createIncomeOrExpense(CreateTransactionRequest request) {
        BookContext book = bookService.currentBook();
        TransactionType type = TransactionType.of(request.type());
        if (type != TransactionType.INCOME && type != TransactionType.EXPENSE) {
            throw new ApiException(ErrorCode.INVALID_INPUT);
        }
        BigDecimal amount = FinanceSupport.requireAmount(request.amount());
        long categoryId = parseId(request.categoryId());
        long accountId = parseId(request.accountId());
        LocalDateTime occurredAt = requireOccurredAt(request.occurredAt());
        TransactionView existing = existingByRequestId(book.id(), request.requestId());
        if (existing != null) return existing;
        categoryService.requireUsableCategory(book.id(), categoryId,
                type == TransactionType.INCOME ? CategoryType.INCOME : CategoryType.EXPENSE);
        FinanceAccountRepository.AccountRow account = accountService.requireEnabledAccount(book.id(), accountId);
        requireNotBeforeBaseline(occurredAt, account.openingBalanceAt());
        boolean income = type == TransactionType.INCOME;
        List<EntryDraft> drafts = income ? entryBuilder.forIncome(accountId, amount)
                : entryBuilder.forExpense(accountId, amount);
        return insert(book, type, amount, categoryId, income ? null : accountId, income ? accountId : null, null,
                occurredAt, FinanceSupport.optionalText(request.merchant(), FinanceSupport.MERCHANT_MAX_LENGTH),
                FinanceSupport.optionalText(request.remark(), FinanceSupport.REMARK_MAX_LENGTH),
                request.requestId(), drafts);
    }

    /** 新增转账，生成一出一入两条流水。 */
    @Transactional
    public TransactionView createTransfer(CreateTransferRequest request) {
        BookContext book = bookService.currentBook();
        BigDecimal amount = FinanceSupport.requireAmount(request.amount());
        long fromId = parseId(request.fromAccountId());
        long toId = parseId(request.toAccountId());
        if (fromId == toId) throw new ApiException(ErrorCode.TRANSFER_ACCOUNT_INVALID);
        LocalDateTime occurredAt = requireOccurredAt(request.occurredAt());
        TransactionView existing = existingByRequestId(book.id(), request.requestId());
        if (existing != null) return existing;
        FinanceAccountRepository.AccountRow from = accountService.requireEnabledAccount(book.id(), fromId);
        FinanceAccountRepository.AccountRow to = accountService.requireEnabledAccount(book.id(), toId);
        requireNotBeforeBaseline(occurredAt, from.openingBalanceAt());
        requireNotBeforeBaseline(occurredAt, to.openingBalanceAt());
        return insert(book, TransactionType.TRANSFER, amount, null, fromId, toId, null, occurredAt, null,
                FinanceSupport.optionalText(request.remark(), FinanceSupport.REMARK_MAX_LENGTH),
                request.requestId(), entryBuilder.forTransfer(fromId, toId, amount));
    }

    /** 新增退款，行锁保护下校验累计退款上限并继承原支出分类。 */
    @Transactional
    public TransactionView createRefund(long originalId, CreateRefundRequest request) {
        BookContext book = bookService.currentBook();
        BigDecimal amount = FinanceSupport.requireAmount(request.amount());
        long toId = parseId(request.toAccountId());
        LocalDateTime occurredAt = requireOccurredAt(request.occurredAt());
        TransactionView existing = existingByRequestId(book.id(), request.requestId());
        if (existing != null) return existing;
        FinanceTransactionRepository.Row original = requireRow(book.id(), originalId);
        requireRefundableExpense(original);
        accountService.requireEnabledAccount(book.id(), toId);
        // 行锁后统计已退金额，避免并发退款超过原支出。
        transactions.lockVersion(book.id(), originalId);
        BigDecimal refunded = transactions.sumRefunds(book.id(), originalId);
        BigDecimal remaining = original.amount().subtract(refunded);
        if (amount.compareTo(remaining) > 0) {
            throw new ApiException(ErrorCode.REFUND_EXCEEDED, "退款金额超过剩余可退金额 " + FinanceSupport.money(remaining));
        }
        requireNotBeforeBaseline(occurredAt, original.occurredAt());
        return insert(book, TransactionType.REFUND, amount, original.categoryId(), null, toId, originalId, occurredAt,
                null, FinanceSupport.optionalText(request.remark(), FinanceSupport.REMARK_MAX_LENGTH),
                request.requestId(), entryBuilder.forRefund(toId, amount));
    }

    /** 新增账户调整，只改变账户余额，不进入收支与分类统计。 */
    @Transactional
    public TransactionView createAdjustment(long accountId, CreateAdjustmentRequest request) {
        BookContext book = bookService.currentBook();
        AdjustmentDirection direction = AdjustmentDirection.of(request.direction());
        BigDecimal amount = FinanceSupport.requireAmount(request.amount());
        LocalDateTime occurredAt = requireOccurredAt(request.occurredAt());
        TransactionView existing = existingByRequestId(book.id(), request.requestId());
        if (existing != null) return existing;
        FinanceAccountRepository.AccountRow account = accountService.requireEnabledAccount(book.id(), accountId);
        requireNotBeforeBaseline(occurredAt, account.openingBalanceAt());
        boolean increase = direction == AdjustmentDirection.INCREASE;
        return insert(book, TransactionType.ADJUSTMENT, amount, null, increase ? null : accountId,
                increase ? accountId : null, null, occurredAt, null,
                FinanceSupport.optionalText(request.remark(), FinanceSupport.REMARK_MAX_LENGTH),
                request.requestId(), entryBuilder.forAdjustment(accountId, direction, amount));
    }

    /** 修改交易，允许变更类型并重建账户流水。 */
    @Transactional
    public TransactionView update(long id, UpdateTransactionRequest request) {
        BookContext book = bookService.currentBook();
        FinanceTransactionRepository.Row current = requireRow(book.id(), id);
        long version = parseVersion(request.version());
        if (current.version() != version) throw new ApiException(ErrorCode.CONFLICT);
        transactions.lockVersion(book.id(), id);
        TransactionType target = TransactionType.of(request.type());
        BigDecimal amount = FinanceSupport.requireAmount(request.amount());
        LocalDateTime occurredAt = requireOccurredAt(request.occurredAt());
        if (current.transactionType() == TransactionType.EXPENSE.code()
                && transactions.countRefunds(book.id(), id) > 0 && target != TransactionType.EXPENSE) {
            throw new ApiException(ErrorCode.FINANCE_RELATION_CONFLICT, "该支出存在有效退款，不能改为非支出类型");
        }
        String merchant = FinanceSupport.optionalText(request.merchant(), FinanceSupport.MERCHANT_MAX_LENGTH);
        String remark = FinanceSupport.optionalText(request.remark(), FinanceSupport.REMARK_MAX_LENGTH);
        Long categoryId = null;
        Long fromId = null;
        Long toId = null;
        Long relatedId = null;
        List<EntryDraft> drafts;
        switch (target) {
            case INCOME -> {
                categoryId = parseId(request.categoryId());
                toId = parseId(request.toAccountId());
                categoryService.requireUsableCategory(book.id(), categoryId, CategoryType.INCOME);
                requireNotBeforeBaseline(occurredAt, accountService.requireEnabledAccount(book.id(), toId).openingBalanceAt());
                drafts = entryBuilder.forIncome(toId, amount);
                merchant = merchant == null ? current.merchant() : merchant;
            }
            case EXPENSE -> {
                categoryId = parseId(request.categoryId());
                fromId = parseId(request.fromAccountId());
                categoryService.requireUsableCategory(book.id(), categoryId, CategoryType.EXPENSE);
                requireNotBeforeBaseline(occurredAt, accountService.requireEnabledAccount(book.id(), fromId).openingBalanceAt());
                drafts = entryBuilder.forExpense(fromId, amount);
                merchant = merchant == null ? current.merchant() : merchant;
            }
            case TRANSFER -> {
                merchant = null;
                fromId = parseId(request.fromAccountId());
                toId = parseId(request.toAccountId());
                if (fromId.equals(toId)) throw new ApiException(ErrorCode.TRANSFER_ACCOUNT_INVALID);
                requireNotBeforeBaseline(occurredAt, accountService.requireEnabledAccount(book.id(), fromId).openingBalanceAt());
                requireNotBeforeBaseline(occurredAt, accountService.requireEnabledAccount(book.id(), toId).openingBalanceAt());
                drafts = entryBuilder.forTransfer(fromId, toId, amount);
            }
            case REFUND -> {
                merchant = null;
                relatedId = parseId(request.relatedTransactionId());
                if (relatedId == id) throw new ApiException(ErrorCode.FINANCE_RELATION_CONFLICT, "退款不能关联自身");
                FinanceTransactionRepository.Row original = requireRow(book.id(), relatedId);
                requireRefundableExpense(original);
                categoryId = original.categoryId();
                toId = parseId(request.toAccountId());
                requireNotBeforeBaseline(occurredAt, accountService.requireEnabledAccount(book.id(), toId).openingBalanceAt());
                BigDecimal refunded = transactions.sumRefundsExcluding(book.id(), relatedId, id);
                BigDecimal remaining = original.amount().subtract(refunded);
                if (amount.compareTo(remaining) > 0) {
                    throw new ApiException(ErrorCode.REFUND_EXCEEDED, "退款金额超过剩余可退金额 " + FinanceSupport.money(remaining));
                }
                drafts = entryBuilder.forRefund(toId, amount);
            }
            case ADJUSTMENT -> {
                merchant = null;
                fromId = parseNullableId(request.fromAccountId());
                toId = parseNullableId(request.toAccountId());
                if ((fromId == null) == (toId == null)) {
                    throw new ApiException(ErrorCode.INVALID_INPUT, "账户调整必须且只能指定一个方向");
                }
                long accountId = fromId == null ? toId : fromId;
                requireNotBeforeBaseline(occurredAt, accountService.requireEnabledAccount(book.id(), accountId).openingBalanceAt());
                drafts = entryBuilder.forAdjustment(accountId,
                        fromId == null ? AdjustmentDirection.INCREASE : AdjustmentDirection.DECREASE, amount);
            }
            default -> throw new ApiException(ErrorCode.INVALID_INPUT);
        }
        if (transactions.updateWithVersion(book.id(), id, version, target.code(), amount, categoryId, fromId, toId,
                relatedId, occurredAt, merchant, remark) != 1) {
            throw new ApiException(ErrorCode.CONFLICT);
        }
        entries.deleteByTransaction(id);
        entries.insertBatch(book.id(), id, drafts);
        log.info("[记账] 修改交易待提交 bookId={} transactionId={} targetType={} version={}",
                book.id(), id, target.code(), version);
        return view(book.id(), id, negativeWarning(book.id(), drafts));
    }

    /** 软删除交易，原支出存在有效退款时禁止删除。 */
    @Transactional
    public void delete(long id, String requestedVersion) {
        BookContext book = bookService.currentBook();
        FinanceTransactionRepository.Row current = requireRow(book.id(), id);
        long version = parseVersion(requestedVersion);
        if (current.version() != version) throw new ApiException(ErrorCode.CONFLICT);
        transactions.lockVersion(book.id(), id);
        if (current.transactionType() == TransactionType.EXPENSE.code() && transactions.countRefunds(book.id(), id) > 0) {
            throw new ApiException(ErrorCode.FINANCE_RELATION_CONFLICT, "该支出存在有效退款，请先处理关联退款");
        }
        if (transactions.softDelete(book.id(), id, version) != 1) throw new ApiException(ErrorCode.CONFLICT);
        log.info("[记账] 删除交易待提交 bookId={} transactionId={} version={}", book.id(), id, version);
    }

    /** 恢复回收站中的交易，超过保留期或引用账户缺失时拒绝。 */
    @Transactional
    public TransactionView restore(long id) {
        BookContext book = bookService.currentBook();
        FinanceTransactionRepository.Row row = transactions.findIncludingDeleted(book.id(), id);
        if (row == null || row.deletedAt() == null) throw new ApiException(ErrorCode.NOT_FOUND);
        LocalDateTime expiredBefore = LocalDateTime.now(ZoneOffset.UTC).minusDays(FinanceSupport.RECYCLE_RETENTION_DAYS);
        if (!row.deletedAt().isAfter(expiredBefore)) throw new ApiException(ErrorCode.RECYCLE_EXPIRED);
        if (row.fromAccountId() != null && accounts.find(book.id(), row.fromAccountId()) == null) {
            throw new ApiException(ErrorCode.RECYCLE_ACCOUNT_MISSING);
        }
        if (row.toAccountId() != null && accounts.find(book.id(), row.toAccountId()) == null) {
            throw new ApiException(ErrorCode.RECYCLE_ACCOUNT_MISSING);
        }
        if (transactions.restore(book.id(), id) != 1) throw new ApiException(ErrorCode.NOT_FOUND);
        log.info("[记账] 恢复交易待提交 bookId={} transactionId={}", book.id(), id);
        return view(book.id(), id, null);
    }

    /** 分页查询交易，默认按交易时间倒序。 */
    @Transactional
    public PageData<TransactionView> list(TransactionQuery query) {
        BookContext book = bookService.currentBook();
        LocalDateTime from;
        LocalDateTime to;
        boolean hasMonth = query.month() != null && !query.month().isBlank();
        if (hasMonth || (query.from() == null && query.to() == null)) {
            YearMonth month = hasMonth ? FinanceSupport.requireMonth(query.month()) : FinanceSupport.currentMonth(book.zone());
            FinanceSupport.MonthRange range = FinanceSupport.monthRange(month, book.zone());
            from = range.from();
            to = range.toExclusive();
        } else {
            from = query.from() == null ? null : FinanceSupport.toUtc(FinanceSupport.requireInstant(query.from()));
            to = query.to() == null ? null : FinanceSupport.toUtc(FinanceSupport.requireInstant(query.to()));
            if (from != null && to != null && !to.isAfter(from)) throw new ApiException(ErrorCode.INVALID_INPUT);
        }
        Long type = query.type() == null ? null : (long) TransactionType.of(query.type()).code();
        List<Long> categoryIds = resolveCategoryIds(book.id(), query.categoryId());
        Long accountId = query.accountId() == null || query.accountId().isBlank() ? null : parseId(query.accountId());
        String keyword = FinanceSupport.optionalText(query.keyword(), 100);
        long total = transactions.count(book.id(), from, to, type, categoryIds, accountId, keyword);
        List<Long> ids = transactions.pageIds(book.id(), from, to, type, categoryIds, accountId, keyword,
                query.page(), query.size());
        List<TransactionView> items = new ArrayList<>();
        for (Long id : ids) {
            FinanceTransactionRepository.Row row = transactions.find(book.id(), id);
            if (row != null) items.add(view(row, null));
        }
        return new PageData<>(items, total, query.page(), query.size());
    }

    /** 查询交易详情，含流水与原支出可退金额。 */
    @Transactional
    public TransactionDetail detail(long id) {
        BookContext book = bookService.currentBook();
        FinanceTransactionRepository.Row row = requireRow(book.id(), id);
        BigDecimal refunded = BigDecimal.ZERO;
        BigDecimal refundable = BigDecimal.ZERO;
        if (row.transactionType() == TransactionType.EXPENSE.code()) {
            refunded = transactions.sumRefunds(book.id(), id);
            refundable = row.amount().subtract(refunded);
        }
        return TransactionDetail.of(view(row, null), entries.listByTransaction(book.id(), id),
                FinanceSupport.money(refunded), FinanceSupport.money(refundable));
    }

    /** 查询最近若干笔有效交易，供财务总览使用。 */
    @Transactional
    public List<TransactionView> recent(long bookId, int limit) {
        List<Long> ids = transactions.pageIds(bookId, null, null, null, null, null, null, 1, limit);
        List<TransactionView> views = new ArrayList<>();
        for (Long id : ids) {
            FinanceTransactionRepository.Row row = transactions.find(bookId, id);
            if (row != null) views.add(view(row, null));
        }
        return views;
    }

    /** 分页查询回收站中未过期的交易。 */    @Transactional
    public PageData<RecycleBinItemView> recycleBin(int page, int size) {
        BookContext book = bookService.currentBook();
        LocalDateTime notBefore = LocalDateTime.now(ZoneOffset.UTC).minusDays(FinanceSupport.RECYCLE_RETENTION_DAYS);
        List<FinanceTransactionRepository.Row> rows = transactions.pageRecycleBin(book.id(), notBefore, page, size);
        long total = transactions.countRecycleBin(book.id(), notBefore);
        List<RecycleBinItemView> items = rows.stream().map(row -> {
            Instant deletedAt = FinanceSupport.toInstant(row.deletedAt());
            long elapsedDays = Duration.between(deletedAt, Instant.now()).toDays();
            int remaining = (int) Math.max(0, FinanceSupport.RECYCLE_RETENTION_DAYS - elapsedDays);
            String accountName = row.fromAccountName() != null ? row.fromAccountName() : row.toAccountName();
            return new RecycleBinItemView(Long.toString(row.id()), row.transactionNo(), row.transactionType(),
                    FinanceSupport.money(row.amount()), row.categoryName(), accountName,
                    FinanceSupport.toInstant(row.occurredAt()), deletedAt, remaining);
        }).toList();
        return new PageData<>(items, total, page, size);
    }

    /** 统一写入交易与流水，幂等标识重复时返回首次结果。 */
    private TransactionView insert(BookContext book, TransactionType type, BigDecimal amount, Long categoryId,
            Long fromAccountId, Long toAccountId, Long relatedTransactionId, LocalDateTime occurredAt,
            String merchant, String remark, String requestId, List<EntryDraft> drafts) {
        books.lockById(book.id());
        String prefix = NUMBER_PREFIX + LocalDate.now(book.zone()).format(DateTimeFormatter.BASIC_ISO_DATE);
        String transactionNo = transactions.nextTransactionNo(book.id(), prefix);
        long id;
        try {
            id = transactions.insert(book.id(), transactionNo, type.code(), amount, categoryId, fromAccountId,
                    toAccountId, relatedTransactionId, occurredAt, merchant, remark, TransactionSource.MANUAL.code(),
                    requestId);
        } catch (DuplicateKeyException duplicate) {
            TransactionView existing = existingByRequestId(book.id(), requestId);
            if (existing != null) return existing;
            throw new ApiException(ErrorCode.CONFLICT);
        }
        entries.insertBatch(book.id(), id, drafts);
        log.info("[记账] 新增交易待提交 bookId={} transactionId={} type={}", book.id(), id, type.code());
        return view(book.id(), id, negativeWarning(book.id(), drafts));
    }

    /** 按幂等标识返回已入账交易，未命中返回 null。 */
    private TransactionView existingByRequestId(long bookId, String requestId) {
        FinanceTransactionRepository.Row row = transactions.findByRequestId(bookId, requestId);
        return row == null ? null : view(row, null);
    }

    /** 计算本次保存涉及的账户是否出现负余额。 */
    private Boolean negativeWarning(long bookId, List<EntryDraft> drafts) {
        Set<Long> accountIds = new LinkedHashSet<>();
        for (EntryDraft draft : drafts) accountIds.add(draft.accountId());
        for (Long accountId : accountIds) {
            if (accountService.currentBalance(bookId, accountId).signum() < 0) return Boolean.TRUE;
        }
        return Boolean.FALSE;
    }

    /** 校验退款只能关联未删除的支出。 */
    private void requireRefundableExpense(FinanceTransactionRepository.Row original) {
        if (original.transactionType() != TransactionType.EXPENSE.code()) {
            throw new ApiException(ErrorCode.FINANCE_RELATION_CONFLICT, "只能对支出创建退款");
        }
    }

    /** 解析并校验交易时间：可解析且不晚于当前时间。 */
    private LocalDateTime requireOccurredAt(String raw) {
        Instant instant = FinanceSupport.requireInstant(raw);
        if (instant.isAfter(Instant.now())) {
            throw new ApiException(ErrorCode.RECORD_TIME_INVALID, "交易时间不能晚于当前时间");
        }
        return FinanceSupport.toUtc(instant);
    }

    /** 交易时间不得早于账户初始余额基准时间。 */
    private void requireNotBeforeBaseline(LocalDateTime occurredAt, LocalDateTime baseline) {
        if (occurredAt.isBefore(baseline)) {
            throw new ApiException(ErrorCode.RECORD_TIME_INVALID, "交易时间早于账户初始余额基准时间");
        }
    }

    /** 解析分类筛选，一级分类包含其二级分类。 */
    private List<Long> resolveCategoryIds(long bookId, String rawCategoryId) {
        if (rawCategoryId == null || rawCategoryId.isBlank()) return List.of();
        long categoryId = parseId(rawCategoryId);
        List<Long> ids = new ArrayList<>();
        ids.add(categoryId);
        for (FinanceCategoryRepository.CategoryRow child : categoryRepository.listByBook(bookId, null, null)) {
            if (child.parentId() == categoryId) ids.add(child.id());
        }
        return ids;
    }

    /** 查询有效交易，不存在或跨账本按数据不存在处理。 */
    private FinanceTransactionRepository.Row requireRow(long bookId, long id) {
        FinanceTransactionRepository.Row row = transactions.find(bookId, id);
        if (row == null) throw new ApiException(ErrorCode.NOT_FOUND);
        return row;
    }

    /** 按已知行装配对外视图。 */
    private TransactionView view(long bookId, long id, Boolean negativeWarning) {
        return view(requireRow(bookId, id), negativeWarning);
    }

    /** 装配对外视图。 */
    private TransactionView view(FinanceTransactionRepository.Row row, Boolean negativeWarning) {
        return new TransactionView(Long.toString(row.id()), row.transactionNo(), row.transactionType(),
                FinanceSupport.money(row.amount()),
                row.categoryId() == null ? null : Long.toString(row.categoryId()), row.categoryName(),
                row.parentCategoryId() == null ? null : Long.toString(row.parentCategoryId()), row.parentCategoryName(),
                row.fromAccountId() == null ? null : Long.toString(row.fromAccountId()), row.fromAccountName(),
                row.toAccountId() == null ? null : Long.toString(row.toAccountId()), row.toAccountName(),
                row.relatedTransactionId() == null ? null : Long.toString(row.relatedTransactionId()),
                FinanceSupport.toInstant(row.occurredAt()), row.merchant(), row.remark(), row.source(),
                Long.toString(row.version()), negativeWarning);
    }

    /** 解析必填十进制标识。 */
    private long parseId(String raw) {
        Long value = parseNullableId(raw);
        if (value == null) throw new ApiException(ErrorCode.INVALID_INPUT);
        return value;
    }

    /** 解析可选十进制标识，空值返回 null。 */
    private Long parseNullableId(String raw) {
        if (raw == null || raw.isBlank()) return null;
        try {
            long value = Long.parseLong(raw.strip());
            if (value <= 0) throw new ApiException(ErrorCode.INVALID_INPUT);
            return value;
        } catch (NumberFormatException invalid) {
            throw new ApiException(ErrorCode.INVALID_INPUT);
        }
    }

    /** 解析并发修订号。 */
    private long parseVersion(String raw) {
        try {
            return Long.parseLong(raw == null ? "" : raw.strip());
        } catch (NumberFormatException invalid) {
            throw new ApiException(ErrorCode.INVALID_INPUT);
        }
    }
}
