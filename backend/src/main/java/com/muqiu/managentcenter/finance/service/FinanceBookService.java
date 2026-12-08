package com.muqiu.managentcenter.finance.service;

import com.muqiu.managentcenter.finance.repository.FinanceBookRepository;
import com.muqiu.managentcenter.finance.repository.FinanceCategoryRepository;
import com.muqiu.managentcenter.finance.repository.FinanceChannelRepository;
import com.muqiu.managentcenter.finance.vo.BookView;
import com.muqiu.managentcenter.system.security.AuthPrincipal;

import java.time.DateTimeException;
import java.time.ZoneId;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/** 账本上下文解析与个人账本自动初始化。 */
@Service
public class FinanceBookService {
    /** 业务节点日志。 */
    private static final Logger log = LoggerFactory.getLogger(FinanceBookService.class);
    /** 首版固定账本名称与币种时区。 */
    private static final String DEFAULT_BOOK_NAME = "个人账本";
    /** 首版固定币种。 */
    private static final String DEFAULT_CURRENCY = "CNY";
    /** 首版固定时区。 */
    private static final String DEFAULT_TIMEZONE = "Asia/Shanghai";
    /** 按账号加锁防止首次并发请求同时初始化账本导致事务回滚异常。 */
    private final ConcurrentHashMap<Long, Object> initLocks = new ConcurrentHashMap<>();
    /** 账本数据访问。 */
    private final FinanceBookRepository books;
    /** 账本初始化时需要写入的系统预设分类。 */
    private final FinanceCategoryRepository categories;
    /** 账本初始化时需要写入的系统预设支付渠道（可选兼容单测构造）。 */
    private final FinanceChannelRepository channels;
    /** 独立事务模板：用于在外部存在 REPEATABLE READ 事务时串行提交并读取最新账本。 */
    private final TransactionTemplate requiresNewTx;

    /** 兼容既有单测的 2 参构造。 */
    public FinanceBookService(FinanceBookRepository books, FinanceCategoryRepository categories) {
        this(books, categories, null, null);
    }

    /** 兼容既有单测的 3 参构造。 */
    public FinanceBookService(FinanceBookRepository books, FinanceCategoryRepository categories,
            FinanceChannelRepository channels) {
        this(books, categories, channels, null);
    }

    /** 注入账本、分类、渠道数据访问与事务管理器。 */
    @Autowired
    public FinanceBookService(FinanceBookRepository books, FinanceCategoryRepository categories,
            FinanceChannelRepository channels,
            @org.springframework.lang.Nullable PlatformTransactionManager txManager) {
        this.books = books;
        this.categories = categories;
        this.channels = channels;
        if (txManager != null) {
            TransactionTemplate tpl = new TransactionTemplate(txManager);
            tpl.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
            this.requiresNewTx = tpl;
        } else {
            this.requiresNewTx = null;
        }
    }

    /** 返回当前登录账号的账本，不存在时安全串行创建并写入系统预设分类与渠道。 */
    public BookContext currentBook() {
        long ownerId = currentUserId();
        FinanceBookRepository.BookRow row = books.findByOwner(ownerId);
        if (row == null) {
            Object lock = initLocks.computeIfAbsent(ownerId, k -> new Object());
            synchronized (lock) {
                row = requiresNewTx != null
                        ? requiresNewTx.execute(status -> findOrCreateBook(ownerId))
                        : findOrCreateBook(ownerId);
            }
        }
        if (row == null) throw new IllegalStateException("账本初始化失败");
        return new BookContext(row.id(), row.name(), row.currencyCode(), row.timezone(), zoneOf(row.timezone()));
    }

    private FinanceBookRepository.BookRow findOrCreateBook(long ownerId) {
        FinanceBookRepository.BookRow row = books.findByOwner(ownerId);
        if (row != null) return row;
        try {
            long bookId = books.insert(ownerId, DEFAULT_BOOK_NAME, DEFAULT_CURRENCY, DEFAULT_TIMEZONE);
            categories.insertDefaults(bookId);
            if (channels != null) {
                channels.insertDefaults(bookId);
            }
            log.info("[记账] 初始化个人账本 ownerId={} bookId={}", ownerId, bookId);
        } catch (DuplicateKeyException race) {
            log.info("[记账] 并发初始化账本 ownerId={}", ownerId);
        }
        return books.findByOwner(ownerId);
    }

    /** 账本对外视图。 */
    @Transactional
    public BookView currentBookView() {
        BookContext book = currentBook();
        return new BookView(Long.toString(book.id()), book.name(), book.currencyCode(), book.timezone());
    }

    /** 按账本 ID 构造上下文；供后台任务使用，不读取登录上下文。 */
    public BookContext contextOf(long bookId) {
        FinanceBookRepository.BookRow row = books.findById(bookId);
        if (row == null) throw new IllegalStateException("账本不存在");
        return new BookContext(row.id(), row.name(), row.currencyCode(), row.timezone(), zoneOf(row.timezone()));
    }

    /** 当前登录账号 ID，未认证时按凭证失效处理。 */
    public long currentUserId() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof AuthPrincipal principal) return principal.user().id();
        throw new com.muqiu.managentcenter.common.ApiException(com.muqiu.managentcenter.common.ErrorCode.UNAUTHENTICATED);
    }

    /** 解析账本时区，配置异常时回退固定时区避免请求失败。 */
    private ZoneId zoneOf(String timezone) {
        try {
            return ZoneId.of(timezone);
        } catch (DateTimeException | NullPointerException invalid) {
            log.error("[记账] 账本时区配置无效 timezone={}", timezone);
            return ZoneId.of(DEFAULT_TIMEZONE);
        }
    }
}
