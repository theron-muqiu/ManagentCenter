package com.muqiu.managentcenter.finance.service;

import com.muqiu.managentcenter.finance.repository.FinanceBookRepository;
import com.muqiu.managentcenter.finance.repository.FinanceCategoryRepository;
import com.muqiu.managentcenter.finance.vo.BookView;
import com.muqiu.managentcenter.system.security.AuthPrincipal;

import java.time.DateTimeException;
import java.time.ZoneId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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
    /** 账本数据访问。 */
    private final FinanceBookRepository books;
    /** 账本初始化时需要写入的系统预设分类。 */
    private final FinanceCategoryRepository categories;

    /** 注入账本与分类数据访问。 */
    public FinanceBookService(FinanceBookRepository books, FinanceCategoryRepository categories) {
        this.books = books;
        this.categories = categories;
    }

    /** 返回当前登录账号的账本，不存在时在同一事务内创建并写入系统预设分类。 */
    @Transactional
    public BookContext currentBook() {
        long ownerId = currentUserId();
        FinanceBookRepository.BookRow row = books.findByOwner(ownerId);
        if (row == null) {
            try {
                long bookId = books.insert(ownerId, DEFAULT_BOOK_NAME, DEFAULT_CURRENCY, DEFAULT_TIMEZONE);
                categories.insertDefaults(bookId);
                log.info("[记账] 初始化个人账本 ownerId={} bookId={}", ownerId, bookId);
                row = books.findByOwner(ownerId);
            } catch (DuplicateKeyException race) {
                // 并发首次访问由唯一索引兜底，回退为读取已创建账本，不重复写分类。
                log.info("[记账] 并发初始化账本 ownerId={}", ownerId);
                row = books.findByOwner(ownerId);
            }
        }
        if (row == null) throw new IllegalStateException("账本初始化失败");
        return new BookContext(row.id(), row.name(), row.currencyCode(), row.timezone(), zoneOf(row.timezone()));
    }

    /** 账本对外视图。 */
    @Transactional
    public BookView currentBookView() {
        BookContext book = currentBook();
        return new BookView(Long.toString(book.id()), book.name(), book.currencyCode(), book.timezone());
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
