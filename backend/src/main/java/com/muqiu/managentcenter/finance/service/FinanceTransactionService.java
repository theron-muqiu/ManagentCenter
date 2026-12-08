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
import com.muqiu.managentcenter.common.enums.finance.AdjustmentDirection;
import com.muqiu.managentcenter.common.enums.finance.CategoryType;
import com.muqiu.managentcenter.common.enums.finance.TransactionSource;
import com.muqiu.managentcenter.common.enums.finance.TransactionType;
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
    /** 支付渠道业务（兼容单测可空）。 */
    private final FinanceChannelService channelService;
    /** 隐私加密：商户与备注按账本+幂等键绑定 AAD。 */
    private final com.muqiu.managentcenter.common.privacy.PrivacyCipher cipher;

    /** 兼容既有单测的 10 参构造。 */
    public FinanceTransactionService(
            com.muqiu.managentcenter.common.privacy.PrivacyCipher cipher, FinanceBookService bookService,
            FinanceAccountService accountService,
            FinanceCategoryService categoryService, FinanceCategoryRepository categoryRepository,
            FinanceAccountRepository accounts, FinanceBookRepository books,
            FinanceTransactionRepository transactions, FinanceEntryRepository entries,
            TransactionEntryBuilder entryBuilder) {
        this(cipher, bookService, accountService, categoryService, categoryRepository, accounts, books,
                transactions, entries, entryBuilder, null);
    }

    /** 注入交易相关依赖。 */
    @org.springframework.beans.factory.annotation.Autowired
    public FinanceTransactionService(
            com.muqiu.managentcenter.common.privacy.PrivacyCipher cipher, FinanceBookService bookService,
            FinanceAccountService accountService,
            FinanceCategoryService categoryService, FinanceCategoryRepository categoryRepository,
            FinanceAccountRepository accounts, FinanceBookRepository books,
            FinanceTransactionRepository transactions, FinanceEntryRepository entries,
            TransactionEntryBuilder entryBuilder, FinanceChannelService channelService) {
        this.bookService = bookService;
        this.accountService = accountService;
        this.categoryService = categoryService;
        this.categoryRepository = categoryRepository;
        this.accounts = accounts;
        this.books = books;
        this.cipher = cipher;
        this.transactions = transactions;
        this.entries = entries;
        this.entryBuilder = entryBuilder;
        this.channelService = channelService;
    }

    /** 新增收入或支出。 */
    @Transactional
    public TransactionView createIncomeOrExpense(CreateTransactionRequest request) {
        return createIncomeOrExpense(bookService.currentBook(), request);
    }

    /** 指定账本新增收入或支出，供后台任务复用同一校验与写入内核。 */
    @Transactional
    public TransactionView createIncomeOrExpense(BookContext book, CreateTransactionRequest request) {
        TransactionType type = TransactionType.of(request.type());
        if (type != TransactionType.INCOME && type != TransactionType.EXPENSE) {
            throw new ApiException(ErrorCode.INVALID_INPUT);
        }
        BigDecimal amount = FinanceSupport.requireAmount(request.amount());
        long categoryId = parseId(request.categoryId());
        long accountId = parseId(request.accountId());
        long channelId = parseId(request.channelId());
        LocalDateTime occurredAt = requireOccurredAt(request.occurredAt());
        var duplicate = transactions.findByRequestId(book.id(), request.requestId());
        if (duplicate != null) {
            requireSameContent(duplicate, type.code(), amount, categoryId,
                    type == TransactionType.INCOME ? null : accountId,
                    type == TransactionType.INCOME ? accountId : null, occurredAt);
            return view(duplicate, null);
        }
        categoryService.requireUsableCategory(book.id(), categoryId,
                type == TransactionType.INCOME ? CategoryType.INCOME : CategoryType.EXPENSE);
        FinanceAccountRepository.AccountRow account = accountService.requireEnabledAccount(book.id(), accountId);
        if (channelService != null) {
            channelService.requireEnabled(book.id(), channelId);
        }
        boolean income = type == TransactionType.INCOME;
        List<EntryDraft> drafts = income ? entryBuilder.forIncome(accountId, amount)
                : entryBuilder.forExpense(accountId, amount);
        return insert(book, new PostingCommand(type, amount, categoryId, income ? null : accountId,
                income ? accountId : null, channelId, null, occurredAt,
                FinanceSupport.optionalPrivateText(request.merchant(), FinanceSupport.MERCHANT_MAX_LENGTH),
                FinanceSupport.optionalPrivateText(request.remark(), FinanceSupport.REMARK_MAX_LENGTH),
                request.requestId(), TransactionSource.MANUAL.code(), drafts));
    }

    /** 新增转账，生成一出一入两条流水。 */
    @Transactional
    public TransactionView createTransfer(CreateTransferRequest request) {
        return createTransfer(bookService.currentBook(), request);
    }

    /** 指定账本新增转账，供后台任务复用。 */
    @Transactional
    public TransactionView createTransfer(BookContext book, CreateTransferRequest request) {
        BigDecimal amount = FinanceSupport.requireAmount(request.amount());
        long fromId = parseId(request.fromAccountId());
        long toId = parseId(request.toAccountId());
        if (fromId == toId) throw new ApiException(ErrorCode.TRANSFER_ACCOUNT_INVALID);
        LocalDateTime occurredAt = requireOccurredAt(request.occurredAt());
        var duplicateTransfer = transactions.findByRequestId(book.id(), request.requestId());
        if (duplicateTransfer != null) {
            requireSameContent(duplicateTransfer, TransactionType.TRANSFER.code(), amount, null, fromId, toId,
                    occurredAt);
            return view(duplicateTransfer, null);
        }
        accountService.requireEnabledAccount(book.id(), fromId);
        accountService.requireEnabledAccount(book.id(), toId);
        return insert(book, new PostingCommand(TransactionType.TRANSFER, amount, null, fromId, toId, null, null, occurredAt,
                null, FinanceSupport.optionalPrivateText(request.remark(), FinanceSupport.REMARK_MAX_LENGTH),
                request.requestId(), TransactionSource.MANUAL.code(), entryBuilder.forTransfer(fromId, toId, amount)));
    }

    /** 新增退款，行锁保护下校验累计退款上限并继承原支出分类。 */
    @Transactional
    public TransactionView createRefund(long originalId, CreateRefundRequest request) {
        return createRefund(bookService.currentBook(), originalId, request);
    }

    /** 指定账本新增退款，供后台任务复用。 */
    @Transactional
    public TransactionView createRefund(BookContext book, long originalId, CreateRefundRequest request) {
        BigDecimal amount = FinanceSupport.requireAmount(request.amount());
        long toId = parseId(request.toAccountId());
        LocalDateTime occurredAt = requireOccurredAt(request.occurredAt());
        var duplicateRefund = transactions.findByRequestId(book.id(), request.requestId());
        if (duplicateRefund != null) {
            requireSameContent(duplicateRefund, TransactionType.REFUND.code(), amount, null, null, toId, occurredAt);
            if (duplicateRefund.relatedTransactionId() == null
                    || duplicateRefund.relatedTransactionId() != originalId) {
                throw new ApiException(ErrorCode.IDEMPOTENCY_CONFLICT, "相同幂等键提交了不同内容");
            }
            return view(duplicateRefund, null);
        }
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
        if (occurredAt.isBefore(original.occurredAt())) {
            throw new ApiException(ErrorCode.RECORD_TIME_INVALID, "退款时间不能早于原交易时间");
        }
        return insert(book, new PostingCommand(TransactionType.REFUND, amount, original.categoryId(), null, toId,
                null, originalId, occurredAt, null,
                FinanceSupport.optionalPrivateText(request.remark(), FinanceSupport.REMARK_MAX_LENGTH),
                request.requestId(), TransactionSource.MANUAL.code(), entryBuilder.forRefund(toId, amount)));
    }

    /** 新增账户调整，只改变账户余额，不进入收支与分类统计。 */
    @Transactional
    public TransactionView createAdjustment(long accountId, CreateAdjustmentRequest request) {
        return createAdjustment(bookService.currentBook(), accountId, request);
    }

    /** 指定账本新增账户调整，供后台任务复用。 */
    @Transactional
    public TransactionView createAdjustment(BookContext book, long accountId, CreateAdjustmentRequest request) {
        AdjustmentDirection direction = AdjustmentDirection.of(request.direction());
        BigDecimal amount = FinanceSupport.requireAmount(request.amount());
        LocalDateTime occurredAt = requireOccurredAt(request.occurredAt());
        boolean increaseDirection = direction == AdjustmentDirection.INCREASE;
        var duplicateAdjustment = transactions.findByRequestId(book.id(), request.requestId());
        if (duplicateAdjustment != null) {
            requireSameContent(duplicateAdjustment, TransactionType.ADJUSTMENT.code(), amount, null,
                    increaseDirection ? null : accountId, increaseDirection ? accountId : null, occurredAt);
            return view(duplicateAdjustment, null);
        }
        accountService.requireEnabledAccount(book.id(), accountId);
        boolean increase = direction == AdjustmentDirection.INCREASE;
        return insert(book, new PostingCommand(TransactionType.ADJUSTMENT, amount, null,
                increase ? null : accountId, increase ? accountId : null, null, null, occurredAt, null,
                FinanceSupport.optionalPrivateText(request.remark(), FinanceSupport.REMARK_MAX_LENGTH),
                request.requestId(), TransactionSource.MANUAL.code(),
                entryBuilder.forAdjustment(accountId, direction, amount)));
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
        String merchant = FinanceSupport.optionalPrivateText(request.merchant(), FinanceSupport.MERCHANT_MAX_LENGTH);
        String remark = FinanceSupport.optionalPrivateText(request.remark(), FinanceSupport.REMARK_MAX_LENGTH);
        if (remark == null) {
            // 省略/空值保留原备注（与商户一致）：新写入后明文字段为空，必须解密读取。
            remark = decryptText(current.bookId(), current.requestId(), current.remarkCipher(), current.remark());
        }
        Long categoryId = null;
        Long fromId = null;
        Long toId = null;
        Long channelId = null;
        Long relatedId = null;
        List<EntryDraft> drafts;
        switch (target) {
            case INCOME -> {
                categoryId = parseId(request.categoryId());
                toId = parseId(request.toAccountId());
                channelId = parseId(request.channelId());
                categoryService.requireUsableCategory(book.id(), categoryId, CategoryType.INCOME);
                accountService.requireEnabledAccount(book.id(), toId);
                if (channelService != null) channelService.requireEnabled(book.id(), channelId);
                drafts = entryBuilder.forIncome(toId, amount);
                // 保留原值必须走解密读取：明文字段在新写入后为 NULL。
                merchant = merchant == null ? decryptText(current.bookId(), current.requestId(),
                        current.merchantCipher(), current.merchant()) : merchant;
            }
            case EXPENSE -> {
                categoryId = parseId(request.categoryId());
                fromId = parseId(request.fromAccountId());
                channelId = parseId(request.channelId());
                categoryService.requireUsableCategory(book.id(), categoryId, CategoryType.EXPENSE);
                accountService.requireEnabledAccount(book.id(), fromId);
                if (channelService != null) channelService.requireEnabled(book.id(), channelId);
                // 已发生退款时，新金额不得低于已退合计，否则退款会超过原支出。
                BigDecimal refundedTotal = transactions.sumRefunds(book.id(), id);
                if (refundedTotal.signum() > 0 && amount.compareTo(refundedTotal) < 0) {
                    throw new ApiException(ErrorCode.FINANCE_RELATION_CONFLICT,
                            "金额不能低于已退款合计 " + FinanceSupport.money(refundedTotal));
                }
                drafts = entryBuilder.forExpense(fromId, amount);
                // 保留原值必须走解密读取：明文字段在新写入后为 NULL。
                merchant = merchant == null ? decryptText(current.bookId(), current.requestId(),
                        current.merchantCipher(), current.merchant()) : merchant;
            }
            case TRANSFER -> {
                merchant = null;
                fromId = parseId(request.fromAccountId());
                toId = parseId(request.toAccountId());
                if (fromId.equals(toId)) throw new ApiException(ErrorCode.TRANSFER_ACCOUNT_INVALID);
                accountService.requireEnabledAccount(book.id(), fromId);
                accountService.requireEnabledAccount(book.id(), toId);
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
                accountService.requireEnabledAccount(book.id(), toId);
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
                accountService.requireEnabledAccount(book.id(), accountId);
                drafts = entryBuilder.forAdjustment(accountId,
                        fromId == null ? AdjustmentDirection.INCREASE : AdjustmentDirection.DECREASE, amount);
            }
            default -> throw new ApiException(ErrorCode.INVALID_INPUT);
        }
        String privacyKey = current.requestId();
        if (transactions.updateWithVersion(book.id(), id, version, target.code(), amount, categoryId, fromId, toId,
                channelId, relatedId, occurredAt, encryptText(book.id(), privacyKey, merchant),
                encryptText(book.id(), privacyKey, remark)) != 1) {
            throw new ApiException(ErrorCode.CONFLICT);
        }
        lockAccountsAscending(book.id(), drafts);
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
        if (query.keyword() != null && !query.keyword().isBlank()) {
            // GET 关键字检索已下线（明文列不再写入），请改用 POST /transactions/query。
            throw new ApiException(ErrorCode.INVALID_INPUT, "关键字检索请使用显式查询接口");
        }
        var range = resolveRange(book, query);
        LocalDateTime from = range.from();
        LocalDateTime to = range.toExclusive();
        Long type = query.type() == null ? null : (long) TransactionType.of(query.type()).code();
        List<Long> categoryIds = resolveCategoryIds(book.id(), query.categoryId());
        Long accountId = query.accountId() == null || query.accountId().isBlank() ? null : parseId(query.accountId());
        Long channelId = query.channelId() == null || query.channelId().isBlank() ? null : parseId(query.channelId());
        String keyword = FinanceSupport.optionalText(query.keyword(), 100);
        long total = transactions.count(book.id(), from, to, type, categoryIds, accountId, channelId, keyword);
        List<Long> ids = transactions.pageIds(book.id(), from, to, type, categoryIds, accountId, channelId, keyword,
                query.page(), query.size());
        var accountNames = accountService.nameMap(book.id());
        List<TransactionView> items = new ArrayList<>();
        for (Long id : ids) {
            FinanceTransactionRepository.Row row = transactions.find(book.id(), id);
            if (row != null) items.add(view(row, null, accountNames));
        }
        return new PageData<>(items, total, query.page(), query.size());
    }

    /** 解析查询时间范围：优先月份，其次自定义区间，缺省当月。 */
    private FinanceSupport.MonthRange resolveRange(BookContext book, TransactionQuery query) {
        boolean hasMonth = query.month() != null && !query.month().isBlank();
        if (hasMonth || (query.from() == null && query.to() == null)) {
            YearMonth month = hasMonth ? FinanceSupport.requireMonth(query.month())
                    : FinanceSupport.currentMonth(book.zone());
            return FinanceSupport.monthRange(month, book.zone());
        }
        LocalDateTime start = query.from() == null || query.from().isBlank() ? null : parseRangeDate(query.from(), book.zone(), false);
        LocalDateTime end = query.to() == null || query.to().isBlank() ? null : parseRangeDate(query.to(), book.zone(), true);
        if (start != null && end != null && !end.isAfter(start)) {
            throw new ApiException(ErrorCode.INVALID_INPUT);
        }
        return new FinanceSupport.MonthRange(start, end);
    }

    /** 解析查询起止日期：兼容 YYYY-MM-DD 本地日界限与 UTC ISO-8601。 */
    private LocalDateTime parseRangeDate(String raw, java.time.ZoneId zone, boolean endExclusive) {
        String trimmed = raw.strip();
        if (trimmed.length() == 10 && trimmed.matches("\\d{4}-\\d{2}-\\d{2}")) {
            LocalDate date = LocalDate.parse(trimmed);
            LocalDate target = endExclusive ? date.plusDays(1) : date;
            return FinanceSupport.toUtc(target.atStartOfDay(zone).toInstant());
        }
        return FinanceSupport.toUtc(FinanceSupport.requireInstant(trimmed));
    }

    /** 显式检索上限：候选窗口内解密匹配，超出部分不参与（避免无界解密）。 */
    private static final int SEARCH_CANDIDATE_LIMIT = 5000;

    /**
     * 显式检索：按非敏感条件取候选，服务端解密商户/备注后匹配关键字，再在结果内分页。
     * 计数与分页都作用于**已匹配集合**，不存在“分页后过滤”造成的假完整。
     */
    @Transactional(readOnly = true)
    public PageData<TransactionView> search(TransactionQuery query) {
        BookContext book = bookService.currentBook();
        if (query.size() < 1 || query.size() > 100 || query.page() < 1) {
            throw new ApiException(ErrorCode.INVALID_INPUT);
        }
        String keyword = FinanceSupport.optionalText(query.keyword(), 100);
        var range = resolveRange(book, query);
        Long type = query.type() == null ? null : (long) TransactionType.of(query.type()).code();
        List<Long> categoryIds = resolveCategoryIds(book.id(), query.categoryId());
        Long accountId = query.accountId() == null || query.accountId().isBlank() ? null
                : parseId(query.accountId());
        Long channelId = query.channelId() == null || query.channelId().isBlank() ? null
                : parseId(query.channelId());
        if (keyword == null) {
            return list(new TransactionQuery(query.month(), query.from(), query.to(), query.type(),
                    query.categoryId(), query.accountId(), query.channelId(), null, query.page(), query.size()));
        }
        var candidates = transactions.listCandidates(book.id(), range.from(), range.toExclusive(), type, categoryIds,
                accountId, channelId, SEARCH_CANDIDATE_LIMIT);
        var accountNames = accountService.nameMap(book.id());
        String needle = keyword.toLowerCase(java.util.Locale.ROOT);
        List<TransactionView> matched = new ArrayList<>();
        for (FinanceTransactionRepository.Row row : candidates) {
            String merchant = decryptText(row.bookId(), row.requestId(), row.merchantCipher(), row.merchant());
            String remark = decryptText(row.bookId(), row.requestId(), row.remarkCipher(), row.remark());
            boolean hit = (merchant != null && merchant.toLowerCase(java.util.Locale.ROOT).contains(needle))
                    || (remark != null && remark.toLowerCase(java.util.Locale.ROOT).contains(needle));
            if (hit) matched.add(view(row, null, accountNames));
        }
        int from = Math.min((query.page() - 1) * query.size(), matched.size());
        int to = Math.min(from + query.size(), matched.size());
        return new PageData<>(matched.subList(from, to), matched.size(), query.page(), query.size());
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
        return viewsByIds(bookId, transactions.pageIds(bookId, null, null, null, null, null, null, null, 1, limit));
    }

    /** 按交易 ID 顺序装配视图并解密商户与备注，供统计面板高额消费列表复用。 */
    @Transactional(readOnly = true)
    public List<TransactionView> viewsByIds(long bookId, List<Long> ids) {
        if (ids == null || ids.isEmpty()) return List.of();
        var accountNames = accountService.nameMap(bookId);
        List<TransactionView> views = new ArrayList<>();
        for (Long id : ids) {
            FinanceTransactionRepository.Row row = transactions.find(bookId, id);
            if (row != null) views.add(view(row, null, accountNames));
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
    private TransactionView insert(BookContext book, PostingCommand command) {
        TransactionType type = command.type();
        BigDecimal amount = command.amount();
        Long categoryId = command.categoryId();
        Long fromAccountId = command.fromAccountId();
        Long toAccountId = command.toAccountId();
        Long relatedTransactionId = command.relatedTransactionId();
        LocalDateTime occurredAt = command.occurredAt();
        String merchant = command.merchant();
        String remark = command.remark();
        String requestId = command.requestId();
        List<EntryDraft> drafts = command.drafts();
        books.lockById(book.id());
        // 锁序与导入路径一致：账本 → 账户（ID 升序）→ 交易/流水，避免两侧交叉死锁。
        lockAccountsAscending(book.id(), drafts);
        String prefix = NUMBER_PREFIX + LocalDate.now(book.zone()).format(DateTimeFormatter.BASIC_ISO_DATE);
        String transactionNo = transactions.nextTransactionNo(book.id(), prefix);
        long id;
        try {
            id = transactions.insert(book.id(), transactionNo, type.code(), amount, categoryId, fromAccountId,
                    toAccountId, command.channelId(), relatedTransactionId, occurredAt,
                    encryptText(book.id(), requestId, merchant), encryptText(book.id(), requestId, remark),
                    command.source(), requestId);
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

    /**
     * 幂等键内容一致性：同一 requestId 已存在记录时，业务内容必须一致，
     * 否则视为“同键不同内容”冲突，不能静默返回旧记录。
     */
    private void requireSameContent(FinanceTransactionRepository.Row existing, int type, BigDecimal amount,
            Long categoryId, Long fromAccountId, Long toAccountId, LocalDateTime occurredAt) {
        boolean same = existing.transactionType() == type
                && existing.amount().compareTo(amount) == 0
                && java.util.Objects.equals(existing.categoryId(), categoryId)
                && java.util.Objects.equals(existing.fromAccountId(), fromAccountId)
                && java.util.Objects.equals(existing.toAccountId(), toAccountId)
                && java.util.Objects.equals(existing.occurredAt(), occurredAt);
        if (!same) throw new ApiException(ErrorCode.IDEMPOTENCY_CONFLICT, "相同幂等键提交了不同内容");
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

    /** 装配对外视图（自动补全加密后的钱包名称）。 */
    private TransactionView view(FinanceTransactionRepository.Row row, Boolean negativeWarning) {
        return view(row, negativeWarning, accountService.nameMap(row.bookId()));
    }

    /** 装配对外视图，优先使用解密后的钱包名称映射。 */
    private TransactionView view(FinanceTransactionRepository.Row row, Boolean negativeWarning,
            java.util.Map<Long, String> accountNames) {
        String fromName = row.fromAccountId() == null ? null
                : (accountNames != null && accountNames.get(row.fromAccountId()) != null
                        ? accountNames.get(row.fromAccountId()) : row.fromAccountName());
        String toName = row.toAccountId() == null ? null
                : (accountNames != null && accountNames.get(row.toAccountId()) != null
                        ? accountNames.get(row.toAccountId()) : row.toAccountName());
        return new TransactionView(Long.toString(row.id()), row.transactionNo(), row.transactionType(),
                FinanceSupport.money(row.amount()),
                row.categoryId() == null ? null : Long.toString(row.categoryId()), row.categoryName(),
                row.parentCategoryId() == null ? null : Long.toString(row.parentCategoryId()), row.parentCategoryName(),
                row.fromAccountId() == null ? null : Long.toString(row.fromAccountId()), fromName,
                row.toAccountId() == null ? null : Long.toString(row.toAccountId()), toName,
                row.channelId() == null ? null : Long.toString(row.channelId()), row.channelName(),
                row.relatedTransactionId() == null ? null : Long.toString(row.relatedTransactionId()),
                FinanceSupport.toInstant(row.occurredAt()),
                decryptText(row.bookId(), row.requestId(), row.merchantCipher(), row.merchant()),
                decryptText(row.bookId(), row.requestId(), row.remarkCipher(), row.remark()),
                row.source(),
                Long.toString(row.version()), negativeWarning);
    }

    /** 商户/备注 AAD：绑定账本与幂等键，跨账本或跨请求不可复用。 */
    private String privacyAad(long bookId, String requestId) {
        return bookId + "|transaction|" + requestId;
    }

    /** 加密可空隐私文本；空值返回 null，库中不留明文。 */
    private byte[] encryptText(long bookId, String requestId, String value) {
        return value == null ? null : cipher.encrypt(value, privacyAad(bookId, requestId));
    }

    /** 读取隐私文本：优先密文，历史明文行回退。 */
    private String decryptText(long bookId, String requestId, byte[] cipherBytes, String legacyPlain) {
        if (cipherBytes != null && cipherBytes.length > 0) {
            return cipher.decrypt(cipherBytes, privacyAad(bookId, requestId));
        }
        return legacyPlain;
    }

    /** 按 ID 升序锁住本次涉及的所有账户。 */
    private void lockAccountsAscending(long bookId, List<EntryDraft> drafts) {
        drafts.stream().map(EntryDraft::accountId).distinct().sorted()
                .forEach(accountId -> accounts.lockVersion(bookId, accountId));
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

