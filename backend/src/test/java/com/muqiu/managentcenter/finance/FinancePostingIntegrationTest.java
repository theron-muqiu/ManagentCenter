package com.muqiu.managentcenter.finance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.muqiu.managentcenter.common.ApiException;
import com.muqiu.managentcenter.common.ErrorCode;
import com.muqiu.managentcenter.finance.dto.CreateRefundRequest;
import com.muqiu.managentcenter.finance.dto.CreateTransactionRequest;
import com.muqiu.managentcenter.finance.repository.*;
import com.muqiu.managentcenter.finance.service.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneId;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/**
 * 交易规则（专用 MySQL）：金额上限、未来时间、退款到账基准、减额修改、回收站恢复
 * 与“流水写失败必须整笔回滚”。
 */
class FinancePostingIntegrationTest {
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
        jdbc.update("INSERT INTO finance_category(id,book_id,category_type,parent_id,name,created_at,updated_at) "
                + "VALUES(?,?,0,0,'工资',NOW(3),NOW(3))", id + 1, id);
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

    /** 以账本所有者身份建立安全上下文（update/delete 会读取当前账本）。 */
    private void authenticateAs(long userId) {
        var user = new com.muqiu.managentcenter.system.entity.UserAccount(userId, "synthetic", "合成", "hash", 1, true,
                null, null, 0, 0, java.time.Instant.now(), java.time.Instant.now());
        var principal = new com.muqiu.managentcenter.system.security.AuthPrincipal(user, java.util.Set.of(),
                "token", java.time.Instant.now().plusSeconds(600));
        SecurityContextHolder.getContext().setAuthentication(
                new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
                        principal, null, java.util.List.of()));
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
    void amountUpperBoundAndFutureTimeAreRejected() {
        var jdbc = migrate();
        var service = service(jdbc);
        long id = seed(jdbc);
        var book = new BookContext(id, "synthetic", "CNY", "Asia/Shanghai", ZONE);

        // 上限 999,999.99 允许。
        var ok = service.createIncomeOrExpense(book, new CreateTransactionRequest("bounds-ok", 1, "999999.99",
                Long.toString(id), Long.toString(id), Long.toString(id), "2024-02-01T01:00:00Z", null, null));
        assertThat(ok.amount()).isEqualTo("999999.99");
        // 超过上限与三位小数都拒绝。
        for (String amount : new String[] {"1000000.00", "12.345"}) {
            assertThatThrownBy(() -> service.createIncomeOrExpense(book, new CreateTransactionRequest(
                    "bounds-" + amount, 1, amount, Long.toString(id), Long.toString(id), Long.toString(id),
                    "2024-02-02T01:00:00Z", null, null)))
                    .isInstanceOf(ApiException.class)
                    .extracting(error -> ((ApiException) error).error()).isEqualTo(ErrorCode.AMOUNT_INVALID);
        }
        // 未来时间拒绝。
        String future = Instant.now().plusSeconds(86400).toString();
        assertThatThrownBy(() -> service.createIncomeOrExpense(book, new CreateTransactionRequest("bounds-future", 1,
                "10.00", Long.toString(id), Long.toString(id), Long.toString(id), future, null, null)))
                .isInstanceOf(ApiException.class)
                .extracting(error -> ((ApiException) error).error()).isEqualTo(ErrorCode.RECORD_TIME_INVALID);
        cleanup(jdbc, id);
    }

    @Test
    void refundTimeBeforeAccountBaselineIsRejected() {
        var jdbc = migrate();
        var service = service(jdbc);
        long id = seed(jdbc);
        var book = new BookContext(id, "synthetic", "CNY", "Asia/Shanghai", ZONE);
        jdbc.update("UPDATE finance_account SET opening_balance_at='2024-05-01' WHERE id=?", id);
        var expense = service.createIncomeOrExpense(book, new CreateTransactionRequest("refund-base", 1, "50.00",
                Long.toString(id), Long.toString(id), Long.toString(id), "2024-06-01T01:00:00Z", null, null));

        assertThatThrownBy(() -> service.createRefund(book, Long.parseLong(expense.id()),
                new CreateRefundRequest("refund-early", "10.00", Long.toString(id), "2024-04-01T01:00:00Z", null)))
                .isInstanceOf(ApiException.class)
                .extracting(error -> ((ApiException) error).error()).isEqualTo(ErrorCode.RECORD_TIME_INVALID);
        cleanup(jdbc, id);
    }

    @Test
    void reducingAmountByEditRebalancesEntries() {
        var jdbc = migrate();
        var service = service(jdbc);
        long id = seed(jdbc);
        var book = new BookContext(id, "synthetic", "CNY", "Asia/Shanghai", ZONE);
        var created = service.createIncomeOrExpense(book, new CreateTransactionRequest("edit-lower", 1, "100.00",
                Long.toString(id), Long.toString(id), Long.toString(id), "2024-02-01T01:00:00Z", null, null));

        var accountService = new FinanceAccountService(new FinanceBookService(new FinanceBookRepository(jdbc),
                new FinanceCategoryRepository(jdbc)), new FinanceAccountRepository(jdbc),
                new FinanceEntryRepository(jdbc));
        assertThat(accountService.currentBalance(id, id)).isEqualByComparingTo("-100.00");

        // update() 从安全上下文解析账本：这里以账本所有者身份调用。
        authenticateAs(id);
        try {
            service.update(Long.parseLong(created.id()), new com.muqiu.managentcenter.finance.dto
                    .UpdateTransactionRequest(created.version(), 1, "40.00", Long.toString(id), Long.toString(id),
                    null, Long.toString(id), null, "2024-02-01T01:00:00Z", null, null));
        } finally {
            org.springframework.security.core.context.SecurityContextHolder.clearContext();
        }
        // 减额后流水同步重算，余额随之变化。
        assertThat(accountService.currentBalance(id, id)).isEqualByComparingTo("-40.00");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM finance_transaction_entry WHERE book_id=?",
                Long.class, id)).isEqualTo(1L);
        cleanup(jdbc, id);
    }

    @Test
    void restoreFromRecycleBinKeepsBalanceConsistent() {
        var jdbc = migrate();
        var service = service(jdbc);
        long id = seed(jdbc);
        var book = new BookContext(id, "synthetic", "CNY", "Asia/Shanghai", ZONE);
        var created = service.createIncomeOrExpense(book, new CreateTransactionRequest("recycle", 1, "30.00",
                Long.toString(id), Long.toString(id), Long.toString(id), "2024-02-01T01:00:00Z", null, null));
        var accountService = new FinanceAccountService(new FinanceBookService(new FinanceBookRepository(jdbc),
                new FinanceCategoryRepository(jdbc)), new FinanceAccountRepository(jdbc),
                new FinanceEntryRepository(jdbc));

        authenticateAs(id);
        try {
            service.delete(Long.parseLong(created.id()), created.version());
        } finally {
            org.springframework.security.core.context.SecurityContextHolder.clearContext();
        }
        assertThat(accountService.currentBalance(id, id)).isEqualByComparingTo("0.00");
        var transactions = new FinanceTransactionRepository(jdbc);
        assertThat(transactions.restore(id, Long.parseLong(created.id()))).isEqualTo(1);
        // 恢复后流水重新计入余额。
        assertThat(accountService.currentBalance(id, id)).isEqualByComparingTo("-30.00");
        cleanup(jdbc, id);
    }

    @Test
    void sameRequestIdWithDifferentContentIsConflictNotSilentReplay() {
        var jdbc = migrate();
        var service = service(jdbc);
        long id = seed(jdbc);
        var book = new BookContext(id, "synthetic", "CNY", "Asia/Shanghai", ZONE);
        var first = service.createIncomeOrExpense(book, new CreateTransactionRequest("idem-conflict", 1, "10.00",
                Long.toString(id), Long.toString(id), Long.toString(id), "2024-02-01T01:00:00Z", null, null));

        // 完全相同的请求：幂等返回同一条。
        var replay = service.createIncomeOrExpense(book, new CreateTransactionRequest("idem-conflict", 1, "10.00",
                Long.toString(id), Long.toString(id), Long.toString(id), "2024-02-01T01:00:00Z", null, null));
        assertThat(replay.id()).isEqualTo(first.id());

        // 同键不同金额：必须冲突，不能静默返回旧记录。
        assertThatThrownBy(() -> service.createIncomeOrExpense(book, new CreateTransactionRequest("idem-conflict", 1,
                "20.00", Long.toString(id), Long.toString(id), Long.toString(id), "2024-02-01T01:00:00Z", null, null)))
                .isInstanceOf(ApiException.class)
                .extracting(error -> ((ApiException) error).error())
                .isEqualTo(ErrorCode.IDEMPOTENCY_CONFLICT);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM finance_transaction WHERE book_id=?",
                Long.class, id)).isEqualTo(1L);
        cleanup(jdbc, id);
    }

    @Test
    void accountCreateStoresRemarkAsCipherAndReadsBack() {
        var jdbc = migrate();
        long id = seed(jdbc);
        var booksRepo = new FinanceBookRepository(jdbc);
        var categoryRepo = new FinanceCategoryRepository(jdbc);
        var accountRepo = new FinanceAccountRepository(jdbc,
                new com.muqiu.managentcenter.common.privacy.PrivacyCipher(
                        new com.muqiu.managentcenter.common.privacy.PrivacyKeyProvider("dev", KEY, KEY)));
        var bookService = new FinanceBookService(booksRepo, categoryRepo);
        var accountService = new FinanceAccountService(bookService, accountRepo,
                new FinanceEntryRepository(jdbc),
                new com.muqiu.managentcenter.common.privacy.PrivacyCipher(
                        new com.muqiu.managentcenter.common.privacy.PrivacyKeyProvider("dev", KEY, KEY)));
        authenticateAs(id);
        try {
            // 这条路径此前完全没有测试覆盖，SQL 列数错误才会逃过单元测试。
            var created = accountService.create(new com.muqiu.managentcenter.finance.dto.CreateAccountRequest(
                    "工资卡", 0, "100.00", "2024-01-01T00:00:00Z", null, null, 0, "含尾号信息的合成备注"));
            long createdId = Long.parseLong(created.id());
            // 明文列为空、密文列有值、服务回显原备注。
            assertThat(jdbc.queryForObject("SELECT remark FROM finance_account WHERE id=?", String.class,
                    createdId)).isNull();
            assertThat(jdbc.queryForObject("SELECT remark_cipher FROM finance_account WHERE id=?", byte[].class,
                    createdId)).isNotEmpty();
            assertThat(created.remark()).isEqualTo("含尾号信息的合成备注");
            // 名称同样只落密文 + 盲索引，明文列为空。
            assertThat(jdbc.queryForObject("SELECT name FROM finance_account WHERE id=?", String.class,
                    createdId)).isNull();
            assertThat(jdbc.queryForObject("SELECT name_cipher FROM finance_account WHERE id=?", byte[].class,
                    createdId)).isNotEmpty();
            assertThat(jdbc.queryForObject("SELECT name_hmac FROM finance_account WHERE id=?", byte[].class,
                    createdId)).isNotEmpty();
            assertThat(created.name()).isEqualTo("工资卡");
        } finally {
            org.springframework.security.core.context.SecurityContextHolder.clearContext();
        }
        cleanup(jdbc, id);
    }

    @Test
    void entryWriteFailureRollsBackWholeTransaction() {
        var jdbc = migrate();
        var service = service(jdbc);
        long id = seed(jdbc);
        var book = new BookContext(id, "synthetic", "CNY", "Asia/Shanghai", ZONE);
        // 删除账户使流水外键写入失败：整笔交易不得残留。
        jdbc.update("DELETE FROM finance_account WHERE id=?", id);

        assertThatThrownBy(() -> service.createIncomeOrExpense(book, new CreateTransactionRequest("rollback", 1,
                "10.00", Long.toString(id), Long.toString(id), Long.toString(id), "2024-02-01T01:00:00Z", null, null)))
                .isInstanceOf(RuntimeException.class);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM finance_transaction WHERE book_id=?", Long.class, id))
                .isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM finance_transaction_entry WHERE book_id=?",
                Long.class, id)).isZero();
        cleanup(jdbc, id);
    }
}
