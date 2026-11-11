package com.muqiu.managentcenter.finance.service;

import com.muqiu.managentcenter.common.ApiException;
import com.muqiu.managentcenter.common.ErrorCode;
import com.muqiu.managentcenter.common.PageData;
import com.muqiu.managentcenter.finance.dto.CreateAccountRequest;
import com.muqiu.managentcenter.finance.dto.StatusRequest;
import com.muqiu.managentcenter.finance.dto.UpdateAccountRequest;
import com.muqiu.managentcenter.finance.enums.AccountType;
import com.muqiu.managentcenter.finance.enums.EnableStatus;
import com.muqiu.managentcenter.finance.repository.FinanceAccountRepository;
import com.muqiu.managentcenter.finance.repository.FinanceEntryRepository;
import com.muqiu.managentcenter.finance.vo.AccountBalanceView;
import com.muqiu.managentcenter.finance.vo.AccountDetail;
import com.muqiu.managentcenter.finance.vo.AccountEntryView;
import com.muqiu.managentcenter.finance.vo.AccountView;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 资金账户业务：资料维护、启停、受限删除与余额查询。 */
@Service
public class FinanceAccountService {
    /** 业务节点日志。 */
    private static final Logger log = LoggerFactory.getLogger(FinanceAccountService.class);
    /** 账本上下文。 */
    private final FinanceBookService bookService;
    /** 账户数据访问。 */
    private final FinanceAccountRepository accounts;
    /** 账户流水数据访问。 */
    private final FinanceEntryRepository entries;

    /** 注入账本、账户与流水依赖。 */
    public FinanceAccountService(FinanceBookService bookService, FinanceAccountRepository accounts,
            FinanceEntryRepository entries) {
        this.bookService = bookService;
        this.accounts = accounts;
        this.entries = entries;
    }

    /** 查询账户列表，可按启用状态过滤。 */
    @Transactional
    public List<AccountView> list(Integer status) {
        BookContext book = bookService.currentBook();
        return accounts.listByBook(book.id(), status).stream().map(this::toView).toList();
    }

    /** 新增账户，同账本内名称唯一。 */
    @Transactional
    public AccountView create(CreateAccountRequest request) {
        BookContext book = bookService.currentBook();
        String name = FinanceSupport.requireName(request.name(), 64);
        AccountType type = AccountType.of(request.accountType());
        BigDecimal openingBalance = FinanceSupport.requireOpeningBalance(request.openingBalance());
        LocalDateTime openingAt = requireBaseline(request.openingBalanceAt());
        try {
            long id = accounts.insert(book.id(), name, type.code(), openingBalance, openingAt,
                    FinanceSupport.optionalText(request.icon(), 64), FinanceSupport.optionalText(request.color(), 20),
                    request.sortOrder() == null ? 0 : request.sortOrder(),
                    FinanceSupport.optionalText(request.remark(), 255));
            log.info("[记账] 新增账户待提交 bookId={} accountId={} accountType={}", book.id(), id, type.code());
            return toView(requireRow(book.id(), id));
        } catch (DuplicateKeyException duplicate) {
            throw new ApiException(ErrorCode.ACCOUNT_NAME_DUPLICATE);
        }
    }

    /** 查询账户详情与分类型金额构成。 */
    @Transactional
    public AccountDetail detail(long id) {
        BookContext book = bookService.currentBook();
        return detail(book.id(), id);
    }

    /** 按已知账本查询账户详情，供其他业务复用。 */
    @Transactional
    public AccountDetail detail(long bookId, long id) {
        FinanceAccountRepository.AccountRow row = requireRow(bookId, id);
        FinanceAccountRepository.Totals totals = accounts.totals(bookId, id, row.openingBalanceAt());
        return new AccountDetail(Long.toString(row.id()), row.name(), row.accountType(),
                FinanceSupport.money(row.openingBalance()), FinanceSupport.toInstant(row.openingBalanceAt()),
                FinanceSupport.money(row.currentBalance()), row.icon(), row.color(), row.sortOrder(), row.remark(),
                row.status(), Long.toString(row.version()), FinanceSupport.money(totals.income()),
                FinanceSupport.money(totals.expense()), FinanceSupport.money(totals.transferIn()),
                FinanceSupport.money(totals.transferOut()), FinanceSupport.money(totals.refund()),
                FinanceSupport.money(totals.adjustmentIn()), FinanceSupport.money(totals.adjustmentOut()));
    }

    /** 修改账户资料与初始余额，基准时间不得晚于已有交易。 */
    @Transactional
    public AccountView update(long id, UpdateAccountRequest request) {
        BookContext book = bookService.currentBook();
        long version = parseVersion(request.version());
        requireRow(book.id(), id);
        String name = FinanceSupport.requireName(request.name(), 64);
        AccountType type = AccountType.of(request.accountType());
        BigDecimal openingBalance = FinanceSupport.requireOpeningBalance(request.openingBalance());
        LocalDateTime openingAt = requireBaseline(request.openingBalanceAt());
        if (accounts.countTransactionsBefore(book.id(), id, openingAt) > 0) {
            throw new ApiException(ErrorCode.RECORD_TIME_INVALID, "存在早于新基准时间的交易，请先处理这些交易");
        }
        try {
            if (accounts.updateWithVersion(book.id(), id, version, name, type.code(), openingBalance, openingAt,
                    FinanceSupport.optionalText(request.icon(), 64), FinanceSupport.optionalText(request.color(), 20),
                    request.sortOrder() == null ? 0 : request.sortOrder(),
                    FinanceSupport.optionalText(request.remark(), 255)) != 1) {
                throw new ApiException(ErrorCode.CONFLICT);
            }
        } catch (DuplicateKeyException duplicate) {
            throw new ApiException(ErrorCode.ACCOUNT_NAME_DUPLICATE);
        }
        log.info("[记账] 修改账户待提交 bookId={} accountId={} version={}", book.id(), id, version);
        return toView(requireRow(book.id(), id));
    }

    /** 启用或停用账户，历史流水与统计保留。 */
    @Transactional
    public AccountView changeStatus(long id, StatusRequest request) {
        BookContext book = bookService.currentBook();
        long version = parseVersion(request.version());
        EnableStatus status = EnableStatus.of(request.status());
        requireRow(book.id(), id);
        if (accounts.updateStatusWithVersion(book.id(), id, version, status.code()) != 1) {
            throw new ApiException(ErrorCode.CONFLICT);
        }
        log.info("[记账] 调整账户状态待提交 bookId={} accountId={} status={}", book.id(), id, status.code());
        return toView(requireRow(book.id(), id));
    }

    /** 删除未被任何交易引用的账户。 */
    @Transactional
    public void delete(long id, String requestedVersion) {
        BookContext book = bookService.currentBook();
        long version = parseVersion(requestedVersion);
        requireRow(book.id(), id);
        long referenced = accounts.countReferencedTransactions(book.id(), id);
        if (referenced > 0) {
            throw new ApiException(ErrorCode.ACCOUNT_IN_USE, "该账户已有 " + referenced + " 笔交易记录，不能删除，可改为停用");
        }
        if (accounts.deleteWithVersion(book.id(), id, version) != 1) throw new ApiException(ErrorCode.CONFLICT);
        log.info("[记账] 删除账户待提交 bookId={} accountId={} version={}", book.id(), id, version);
    }

    /** 查询账户余额与分类型构成。 */
    @Transactional
    public AccountBalanceView balance(long id) {
        BookContext book = bookService.currentBook();
        return balance(book.id(), id);
    }

    /** 按已知账本查询账户余额，供其他业务复用。 */
    @Transactional
    public AccountBalanceView balance(long bookId, long id) {
        AccountDetail detail = detail(bookId, id);
        return new AccountBalanceView(detail.id(), detail.name(), detail.openingBalance(), detail.incomeTotal(),
                detail.expenseTotal(), detail.refundTotal(), detail.transferInTotal(), detail.transferOutTotal(),
                detail.adjustmentInTotal(), detail.adjustmentOutTotal(), detail.currentBalance());
    }

    /** 分页查询账户有效流水。 */
    @Transactional
    public PageData<AccountEntryView> entries(long id, int page, int size) {
        BookContext book = bookService.currentBook();
        requireRow(book.id(), id);
        return entries.pageByAccount(book.id(), id, page, size);
    }

    /** 校验账户存在且启用，供交易类业务复用。 */
    public FinanceAccountRepository.AccountRow requireEnabledAccount(long bookId, long accountId) {
        FinanceAccountRepository.AccountRow row = requireRow(bookId, accountId);
        if (row.status() != EnableStatus.ENABLED.code()) throw new ApiException(ErrorCode.FINANCE_TARGET_DISABLED);
        return row;
    }

    /** 校验账户存在，不存在或跨账本按数据不存在处理。 */
    public FinanceAccountRepository.AccountRow requireRow(long bookId, long accountId) {
        FinanceAccountRepository.AccountRow row = accounts.find(bookId, accountId);
        if (row == null) throw new ApiException(ErrorCode.NOT_FOUND);
        return row;
    }

    /** 查询账户当前余额，供交易提交后核对负余额。 */
    public BigDecimal currentBalance(long bookId, long accountId) {
        FinanceAccountRepository.AccountRow row = accounts.find(bookId, accountId);
        return row == null ? BigDecimal.ZERO : row.currentBalance();
    }

    /** 校验初始余额基准时间：可解析且不晚于当前时间。 */
    private LocalDateTime requireBaseline(String raw) {
        Instant instant = FinanceSupport.requireInstant(raw);
        if (instant.isAfter(Instant.now())) {
            throw new ApiException(ErrorCode.RECORD_TIME_INVALID, "初始余额基准时间不能晚于当前时间");
        }
        return FinanceSupport.toUtc(instant);
    }

    /** 解析并发修订号。 */
    private long parseVersion(String raw) {
        try {
            return Long.parseLong(raw == null ? "" : raw.strip());
        } catch (NumberFormatException invalid) {
            throw new ApiException(ErrorCode.INVALID_INPUT);
        }
    }

    /** 转换为对外视图。 */
    private AccountView toView(FinanceAccountRepository.AccountRow row) {
        return new AccountView(Long.toString(row.id()), row.name(), row.accountType(),
                FinanceSupport.money(row.openingBalance()), FinanceSupport.toInstant(row.openingBalanceAt()),
                FinanceSupport.money(row.currentBalance()), row.icon(), row.color(), row.sortOrder(), row.remark(),
                row.status(), Long.toString(row.version()));
    }
}
