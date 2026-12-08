package com.muqiu.managentcenter.finance;

import static org.assertj.core.api.Assertions.assertThat;

import com.muqiu.managentcenter.common.ApiException;
import com.muqiu.managentcenter.finance.dto.CreateRefundRequest;
import com.muqiu.managentcenter.finance.dto.CreateTransactionRequest;
import com.muqiu.managentcenter.finance.repository.*;
import com.muqiu.managentcenter.finance.service.*;
import java.math.BigDecimal;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 退款并发（专用 MySQL）：多线程同时对同一支出退款时累计不得超过可退上限，
 * 余额与退款合计保持一致；不允许出现“多退一分钱”的结果。
 */
class FinancePostingConcurrencyTest {
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    private static final String KEY = java.util.Base64.getEncoder().encodeToString(new byte[32]);

    private JdbcTemplate migrate() {
        String url = System.getenv("DB_URL");
        if (url == null || !url.matches("jdbc:mysql://[^/]+/rbac_test_[A-Za-z0-9_]+(\\?.*)?")) {
            throw new IllegalStateException("必须指定独立 rbac_test_* 数据库");
        }
        var source = new DriverManagerDataSource(url, System.getenv("DB_USERNAME"), System.getenv("DB_PASSWORD"));
        Flyway.configure().dataSource(source).load().migrate();
        return new JdbcTemplate(source);
    }

    private long seed(JdbcTemplate jdbc) {
        long id = System.currentTimeMillis();
        String tag = UUID.randomUUID().toString();
        jdbc.update("INSERT INTO sys_user(id,username,display_name,password_hash,created_at,updated_at) "
                + "VALUES(?,?,?,'test-only-not-a-login',NOW(3),NOW(3))", id, tag, "synthetic");
        jdbc.update("INSERT INTO finance_book(id,owner_user_id,name,timezone,created_at,updated_at) "
                + "VALUES(?,?,'synthetic','Asia/Shanghai',NOW(3),NOW(3))", id, id);
        jdbc.update("INSERT INTO finance_account(id,book_id,name,account_type,opening_balance,opening_balance_at,"
                + "created_at,updated_at) VALUES(?,?,'现金',0,0.00,'2023-01-01',NOW(3),NOW(3))", id, id);
        jdbc.update("INSERT INTO finance_category(id,book_id,category_type,parent_id,name,created_at,updated_at) "
                + "VALUES(?,?,1,0,'餐饮',NOW(3),NOW(3))", id, id);
        jdbc.update("INSERT INTO finance_payment_channel(id,book_id,name,sort_order,is_system,status,version,created_at,updated_at) "
                + "VALUES(?,?,'微信',10,1,1,0,NOW(3),NOW(3))", id, id);
        return id;
    }

    private FinanceTransactionService service(JdbcTemplate jdbc) {
        var booksRepo = new FinanceBookRepository(jdbc);
        var categoryRepo = new FinanceCategoryRepository(jdbc);
        var accountRepo = new FinanceAccountRepository(jdbc);
        var entryRepo = new FinanceEntryRepository(jdbc);
        var txRepo = new FinanceTransactionRepository(jdbc);
        var bookService = new FinanceBookService(booksRepo, categoryRepo);
        return new FinanceTransactionService(
                new com.muqiu.managentcenter.common.privacy.PrivacyCipher(
                        new com.muqiu.managentcenter.common.privacy.PrivacyKeyProvider("dev", KEY, KEY)),
                bookService, new FinanceAccountService(bookService, accountRepo, entryRepo, new com.muqiu.managentcenter.common.privacy.PrivacyCipher(
                new com.muqiu.managentcenter.common.privacy.PrivacyKeyProvider("dev", KEY, KEY))),
                new FinanceCategoryService(bookService, categoryRepo), categoryRepo, accountRepo, booksRepo, txRepo,
                entryRepo, new TransactionEntryBuilder());
    }

    private void cleanup(JdbcTemplate jdbc, long bookId) {
        jdbc.update("UPDATE finance_transaction SET related_transaction_id=NULL WHERE book_id=?", bookId);
        jdbc.update("DELETE FROM finance_transaction_entry WHERE book_id=?", bookId);
        jdbc.update("DELETE FROM finance_transaction WHERE book_id=?", bookId);
        jdbc.update("DELETE FROM finance_account WHERE book_id=?", bookId);
        jdbc.update("DELETE FROM finance_payment_channel WHERE book_id=?", bookId);
        jdbc.update("DELETE FROM finance_category WHERE book_id=?", bookId);
        jdbc.update("DELETE FROM finance_book WHERE id=?", bookId);
        jdbc.update("DELETE FROM sys_user WHERE id=?", bookId);
    }

    @Test
    void concurrentRefundsCannotExceedRefundableAmount() throws Exception {
        var jdbc = migrate();
        var service = service(jdbc);
        long id = seed(jdbc);
        var book = new BookContext(id, "synthetic", "CNY", "Asia/Shanghai", ZONE);
        var expense = service.createIncomeOrExpense(book, new CreateTransactionRequest("conc-expense", 1, "100.00",
                Long.toString(id), Long.toString(id), Long.toString(id), "2024-02-01T01:00:00Z", null, null));
        var template = new TransactionTemplate(new DataSourceTransactionManager(jdbc.getDataSource()));

        int threads = 4;
        var ready = new CountDownLatch(threads);
        var go = new CountDownLatch(1);
        var succeeded = new AtomicInteger();
        var rejected = new AtomicInteger();
        List<Future<?>> futures = new ArrayList<>();
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            for (int index = 0; index < threads; index++) {
                int n = index;
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    try {
                        go.await();
                        template.executeWithoutResult(status -> service.createRefund(book,
                                Long.parseLong(expense.id()), new CreateRefundRequest("conc-refund-" + n, "60.00",
                                        Long.toString(id), "2024-02-02T01:00:00Z", null)));
                        succeeded.incrementAndGet();
                    } catch (ApiException businessRejection) {
                        rejected.incrementAndGet();
                    } catch (RuntimeException other) {
                        // 死锁等驱动异常也算本次未成功。
                        rejected.incrementAndGet();
                    }
                    return null;
                }));
            }
            ready.await(10, TimeUnit.SECONDS);
            go.countDown();
            for (Future<?> future : futures) future.get(60, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }

        // 100 元支出、每笔 60 元：最多成功 1 次。
        assertThat(succeeded.get()).isEqualTo(1);
        assertThat(rejected.get()).isEqualTo(threads - 1);
        BigDecimal refunded = new FinanceTransactionRepository(jdbc).sumRefunds(id, Long.parseLong(expense.id()));
        assertThat(refunded).isEqualByComparingTo("60.00");
        assertThat(refunded).isLessThanOrEqualTo(new BigDecimal("100.00"));
        cleanup(jdbc, id);
    }

    @Test
    void editingExpenseBelowRefundedTotalIsRejected() {
        var jdbc = migrate();
        var service = service(jdbc);
        long id = seed(jdbc);
        var book = new BookContext(id, "synthetic", "CNY", "Asia/Shanghai", ZONE);
        var expense = service.createIncomeOrExpense(book, new CreateTransactionRequest("edit-expense", 1, "100.00",
                Long.toString(id), Long.toString(id), Long.toString(id), "2024-02-01T01:00:00Z", null, null));
        service.createRefund(book, Long.parseLong(expense.id()), new CreateRefundRequest("edit-refund", "60.00",
                Long.toString(id), "2024-02-02T01:00:00Z", null));

        var user = new com.muqiu.managentcenter.system.entity.UserAccount(id, "synthetic", "合成", "hash", 1, true,
                null, null, 0, 0, java.time.Instant.now(), java.time.Instant.now());
        var principal = new com.muqiu.managentcenter.system.security.AuthPrincipal(user, java.util.Set.of(),
                "token", java.time.Instant.now().plusSeconds(600));
        org.springframework.security.core.context.SecurityContextHolder.getContext().setAuthentication(
                new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
                        principal, null, java.util.List.of()));
        try {
            // 已退 60：把支出改到 50 会让退款超过原额，必须拒绝。
            org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.update(
                            Long.parseLong(expense.id()),
                            new com.muqiu.managentcenter.finance.dto.UpdateTransactionRequest(
                                    expense.version(), 1, "50.00", Long.toString(id), Long.toString(id),
                                    null, Long.toString(id), null, "2024-02-01T01:00:00Z", null, null)))
                    .isInstanceOf(ApiException.class);
        } finally {
            org.springframework.security.core.context.SecurityContextHolder.clearContext();
        }
        // 拒绝后原支出与退款合计保持不变。
        assertThat(jdbc.queryForObject("SELECT amount FROM finance_transaction WHERE id=?", BigDecimal.class,
                Long.parseLong(expense.id()))).isEqualByComparingTo("100.00");
        assertThat(new FinanceTransactionRepository(jdbc).sumRefunds(id, Long.parseLong(expense.id())))
                .isEqualByComparingTo("60.00");
        cleanup(jdbc, id);
    }

    @Test
    void deletingExpenseWithRefundsIsRejected() {
        var jdbc = migrate();
        var service = service(jdbc);
        long id = seed(jdbc);
        var book = new BookContext(id, "synthetic", "CNY", "Asia/Shanghai", ZONE);
        var expense = service.createIncomeOrExpense(book, new CreateTransactionRequest("del-expense", 1, "80.00",
                Long.toString(id), Long.toString(id), Long.toString(id), "2024-02-01T01:00:00Z", null, null));
        service.createRefund(book, Long.parseLong(expense.id()), new CreateRefundRequest("del-refund", "20.00",
                Long.toString(id), "2024-02-02T01:00:00Z", null));

        authenticate(id);
        try {
            org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.delete(Long.parseLong(expense.id()),
                            expense.version()))
                    .isInstanceOf(ApiException.class);
        } finally {
            org.springframework.security.core.context.SecurityContextHolder.clearContext();
        }
        // 支出仍在账上，退款仍可追溯。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM finance_transaction WHERE book_id=? "
                + "AND transaction_type=1 AND deleted_at IS NULL", Long.class, id)).isEqualTo(1L);
        cleanup(jdbc, id);
    }

    @Test
    void refundCannotBeReattachedToSmallerExpense() {
        var jdbc = migrate();
        var service = service(jdbc);
        long id = seed(jdbc);
        var book = new BookContext(id, "synthetic", "CNY", "Asia/Shanghai", ZONE);
        var first = service.createIncomeOrExpense(book, new CreateTransactionRequest("rel-expense-1", 1, "100.00",
                Long.toString(id), Long.toString(id), Long.toString(id), "2024-02-01T01:00:00Z", null, null));
        var second = service.createIncomeOrExpense(book, new CreateTransactionRequest("rel-expense-2", 1, "30.00",
                Long.toString(id), Long.toString(id), Long.toString(id), "2024-02-01T02:00:00Z", null, null));
        var refund = service.createRefund(book, Long.parseLong(first.id()), new CreateRefundRequest("rel-refund",
                "50.00", Long.toString(id), "2024-02-02T01:00:00Z", null));

        authenticate(id);
        try {
            // 把 50 元退款的关联改到只有 30 元的支出：必须拒绝。
            org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.update(Long.parseLong(refund.id()),
                            new com.muqiu.managentcenter.finance.dto.UpdateTransactionRequest(
                                    refund.version(), 3, "50.00", null, null, null, null, Long.toString(
                                            Long.parseLong(second.id())),
                                    "2024-02-02T01:00:00Z", null, null)))
                    .isInstanceOf(ApiException.class);
        } finally {
            org.springframework.security.core.context.SecurityContextHolder.clearContext();
        }
        assertThat(new FinanceTransactionRepository(jdbc).sumRefunds(id, Long.parseLong(first.id())))
                .isEqualByComparingTo("50.00");
        cleanup(jdbc, id);
    }

    @Test
    void balanceEntriesAndMonthlyTotalsAgree() {
        var jdbc = migrate();
        var service = service(jdbc);
        long id = seed(jdbc);
        var book = new BookContext(id, "synthetic", "CNY", "Asia/Shanghai", ZONE);
        jdbc.update("INSERT INTO finance_category(id,book_id,category_type,parent_id,name,created_at,updated_at) "
                + "VALUES(?,?,0,0,'工资',NOW(3),NOW(3))", id + 1, id);
        service.createIncomeOrExpense(book, new CreateTransactionRequest("agg-income", 0, "500.00",
                Long.toString(id + 1), Long.toString(id), Long.toString(id), "2024-02-01T01:00:00Z", null, null));
        var expense = service.createIncomeOrExpense(book, new CreateTransactionRequest("agg-expense", 1, "120.00",
                Long.toString(id), Long.toString(id), Long.toString(id), "2024-02-02T01:00:00Z", null, null));
        service.createRefund(book, Long.parseLong(expense.id()), new CreateRefundRequest("agg-refund", "20.00",
                Long.toString(id), "2024-02-03T01:00:00Z", null));

        // 账户余额与流水汇总必须一致。
        var balance = jdbc.queryForObject("SELECT SUM(CASE direction WHEN 0 THEN amount ELSE -amount END) "
                + "FROM finance_transaction_entry WHERE book_id=?", BigDecimal.class, id);
        // 500 收入 - 120 支出 + 20 退款回流 = 400。
        assertThat(balance).isEqualByComparingTo("400.00");
        // 交易口径与流水口径一致：收入 500 - 支出 120 + 退款 20 = 400 的净额，但余额只受流水影响。
        var net = jdbc.queryForObject("SELECT COALESCE(SUM(CASE transaction_type WHEN 0 THEN amount "
                + "WHEN 1 THEN -amount WHEN 3 THEN amount ELSE 0 END),0) FROM finance_transaction "
                + "WHERE book_id=? AND deleted_at IS NULL", BigDecimal.class, id);
        assertThat(net).isEqualByComparingTo("400.00");
        // 按类型统计与逐笔金额一致。
        assertThat(jdbc.queryForObject("SELECT COALESCE(SUM(amount),0) FROM finance_transaction WHERE book_id=? "
                + "AND transaction_type=1 AND deleted_at IS NULL", BigDecimal.class, id)).isEqualByComparingTo("120.00");
        assertThat(jdbc.queryForObject("SELECT COALESCE(SUM(amount),0) FROM finance_transaction WHERE book_id=? "
                + "AND transaction_type=3 AND deleted_at IS NULL", BigDecimal.class, id)).isEqualByComparingTo("20.00");
        cleanup(jdbc, id);
    }

    /** 以账本所有者身份建立安全上下文。 */
    private void authenticate(long userId) {
        var user = new com.muqiu.managentcenter.system.entity.UserAccount(userId, "synthetic", "合成", "hash", 1, true,
                null, null, 0, 0, java.time.Instant.now(), java.time.Instant.now());
        var principal = new com.muqiu.managentcenter.system.security.AuthPrincipal(user, java.util.Set.of(),
                "token", java.time.Instant.now().plusSeconds(600));
        org.springframework.security.core.context.SecurityContextHolder.getContext().setAuthentication(
                new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
                        principal, null, java.util.List.of()));
    }
}
