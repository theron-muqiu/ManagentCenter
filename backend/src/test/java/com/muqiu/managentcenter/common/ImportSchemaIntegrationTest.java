package com.muqiu.managentcenter.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.SQLException;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/**
 * 导入相关 schema 约束（专用 MySQL）：registry 平台/事件类型/唯一指纹、
 * operation kind/state/request_id 与唯一键、(book_id,kind,request_id) 幂等边界。
 */
class ImportSchemaIntegrationTest {
    private static JdbcTemplate jdbc;
    private static long bookId;

    @BeforeAll
    static void prepare() {
        String url = System.getenv("DB_URL");
        if (url == null || !url.contains("/rbac_test")) {
            throw new IllegalStateException("请配置专用 rbac_test 数据库环境，不允许使用业务数据库");
        }
        var source = new DriverManagerDataSource(url, System.getenv("DB_USERNAME"), System.getenv("DB_PASSWORD"));
        Flyway.configure().dataSource(source).load().migrate();
        jdbc = new JdbcTemplate(source);
        String tag = UUID.randomUUID().toString();
        bookId = System.currentTimeMillis();
        jdbc.update("INSERT INTO sys_user(id,username,display_name,password_hash,created_at,updated_at) "
                + "VALUES(?,?,?,'test-only-not-a-login',NOW(3),NOW(3))", bookId, tag, "synthetic");
        jdbc.update("INSERT INTO finance_book(id,owner_user_id,name,created_at,updated_at) "
                + "VALUES(?,?,'synthetic',NOW(3),NOW(3))", bookId, bookId);
    }

    private static long nextId() {
        return System.nanoTime() + (long) (Math.random() * 1000);
    }

    private String operationInsert() {
        return "INSERT INTO finance_import_operation(id,book_id,kind,request_id,payload_digest,state,created_at,updated_at) "
                + "VALUES(?,?,?,?,UNHEX(SHA2(?,256)),0,NOW(3),NOW(3))";
    }

    @Test
    void registryRejectsUnknownPlatformAndEventKind() {
        assertThatThrownBy(() -> jdbc.update("INSERT INTO finance_source_registry(book_id,platform,source_event_kind,"
                        + "fingerprint_version,external_id_hmac,state,created_at,updated_at) "
                        + "VALUES(?,3,0,1,?,0,NOW(3),NOW(3))", bookId, new byte[32]))
                .rootCause().isInstanceOf(SQLException.class)
                .satisfies(error -> assertThat(((SQLException) error).getErrorCode()).isEqualTo(3819));
        assertThatThrownBy(() -> jdbc.update("INSERT INTO finance_source_registry(book_id,platform,source_event_kind,"
                        + "fingerprint_version,external_id_hmac,state,created_at,updated_at) "
                        + "VALUES(?,2,9,1,?,0,NOW(3),NOW(3))", bookId, new byte[32]))
                .rootCause().isInstanceOf(SQLException.class);
    }

    @Test
    void registryKeepsSourceEventUnique() {
        byte[] fingerprint = new byte[32];
        fingerprint[0] = 42;
        String insert = "INSERT INTO finance_source_registry(book_id,platform,source_event_kind,"
                + "fingerprint_version,external_id_hmac,state,created_at,updated_at) VALUES(?,2,0,1,?,0,NOW(3),NOW(3))";
        jdbc.update(insert, bookId, fingerprint);
        assertThatThrownBy(() -> jdbc.update(insert, bookId, fingerprint))
                .isInstanceOf(DuplicateKeyException.class);
        jdbc.update("DELETE FROM finance_source_registry WHERE book_id=?", bookId);
    }

    @Test
    void operationKindStateAndRequestIdAreConstrained() {
        long id = nextId();
        // kind 只允许 0/1。
        assertThatThrownBy(() -> jdbc.update(operationInsert(), id, bookId, 2, "req-" + id, "req-" + id))
                .rootCause().isInstanceOf(SQLException.class);
        // 非法的过期状态编码由 CHECK 拦截（state 0..4）。
        jdbc.update(operationInsert(), id, bookId, 1, "req-" + id, "req-" + id);
        assertThatThrownBy(() -> jdbc.update("UPDATE finance_import_operation SET state=9 WHERE id=?", id))
                .rootCause().isInstanceOf(SQLException.class);
        jdbc.update("DELETE FROM finance_import_operation WHERE book_id=?", bookId);
    }

    @Test
    void operationRequestIdUniquePerBookAndKind() {
        long first = nextId();
        long second = nextId();
        String requestId = "req-" + first;
        jdbc.update(operationInsert(), first, bookId, 1, requestId, requestId);
        // 同书同 kind 同 request_id 必须冲突（幂等键）。
        assertThatThrownBy(() -> jdbc.update(operationInsert(), second, bookId, 1, requestId, requestId))
                .isInstanceOf(DataIntegrityViolationException.class);
        // 不同 kind 允许复用同一幂等键（上传与确认各自独立）。
        jdbc.update(operationInsert(), second, bookId, 0, requestId, requestId);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM finance_import_operation WHERE book_id=?",
                Long.class, bookId)).isEqualTo(2L);
        jdbc.update("DELETE FROM finance_import_operation WHERE book_id=?", bookId);
    }

    @Test
    void requestIdLongerThanSixtyFourIsRejected() {
        long id = nextId();
        String tooLong = "r".repeat(65);
        assertThatThrownBy(() -> jdbc.update(operationInsert(), id, bookId, 1, tooLong, tooLong))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
