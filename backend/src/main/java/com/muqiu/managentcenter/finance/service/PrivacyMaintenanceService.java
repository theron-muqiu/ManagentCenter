package com.muqiu.managentcenter.finance.service;

import com.muqiu.managentcenter.common.ApiException;
import com.muqiu.managentcenter.common.ErrorCode;
import com.muqiu.managentcenter.common.privacy.PrivacyBackfillService;
import com.muqiu.managentcenter.common.privacy.PrivacyMigrationGate;
import com.muqiu.managentcenter.system.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * 隐私回填维护入口：仅超级管理员可执行，返回计数而绝不返回任何隐私值。
 * 实际清列仍受迁移 gate 约束（T080），此处只做加密回填。
 */
@Service
public class PrivacyMaintenanceService {
    private static final Logger log = LoggerFactory.getLogger(PrivacyMaintenanceService.class);

    private final FinanceBookService bookService;
    private final UserRepository users;
    private final PrivacyBackfillService backfill;
    /** 迁移 gate。 */
    private final PrivacyMigrationGate gate;
    /** 已加密行数统计（服务端计算，不接受客户端声称）。 */
    private final org.springframework.jdbc.core.JdbcTemplate jdbc;
    /** 是否允许应用内推进 gate；默认关闭，仅维护流程显式开启。 */
    private final boolean gateApiEnabled;

    @org.springframework.beans.factory.annotation.Autowired
    public PrivacyMaintenanceService(FinanceBookService bookService, UserRepository users,
            PrivacyBackfillService backfill, PrivacyMigrationGate gate,
            org.springframework.jdbc.core.JdbcTemplate jdbc,
            @org.springframework.beans.factory.annotation.Value("${privacy.gate.allow-api-advance:false}")
            boolean gateApiEnabled) {
        this.bookService = bookService;
        this.users = users;
        this.backfill = backfill;
        this.gate = gate;
        this.jdbc = jdbc;
        this.gateApiEnabled = gateApiEnabled;
    }

    /** 兼容构造：默认不允许应用内推进 gate（与生产语义一致）。 */
    public PrivacyMaintenanceService(FinanceBookService bookService, UserRepository users,
            PrivacyBackfillService backfill, PrivacyMigrationGate gate,
            org.springframework.jdbc.core.JdbcTemplate jdbc) {
        this(bookService, users, backfill, gate, jdbc, false);
    }

    /** 回填结果：只有计数。 */
    public record Result(long remainingBefore, long migrated, long remainingAfter, boolean decryptable,
            /** 用户联系方式待回填数（回填前）。 */ long userRemainingBefore,
            /** 用户联系方式本次迁移数。 */ long userMigrated,
            /** 账户名称本次迁移数。 */ long namesMigrated) {}

    /** gate 推进结果：只返回状态与计数。 */
    public record GateResult(int state, long expectedRows, long verifiedRows) {}

    /**
     * 推进迁移 gate（仅超管）。verified 行数由服务端按库中密文行计算，
     * 客户端只能提供 expected；进入“回填完成”时若待回填行仍存在则拒绝。
     */
    public GateResult advanceGate(int target, long expectedRows) {
        // 门禁推进属维护流程动作：应用内接口默认关闭，避免“应用账号也能解锁清列”。
        if (!gateApiEnabled) {
            throw new ApiException(ErrorCode.FORBIDDEN, "迁移 gate 只能由维护流程推进");
        }
        long userId = bookService.currentUserId();
        var user = users.findById(userId);
        if (user == null || !user.superAdmin()) {
            throw new ApiException(ErrorCode.FORBIDDEN, "仅超级管理员可推进迁移 gate");
        }
        long verified = jdbc.queryForObject("SELECT COUNT(*) FROM finance_transaction "
                + "WHERE deleted_at IS NULL AND merchant_cipher IS NOT NULL", Long.class);
        if (target >= 2 && backfill.remaining() > 0) {
            throw new ApiException(ErrorCode.INVALID_INPUT, "仍有待回填行，不能进入回填完成阶段");
        }
        var state = gate.advance(target, expectedRows, verified);
        log.warn("[隐私] gate 推进 target={} state={} expected={} verified={}", target, state.state(),
                state.expectedRows(), state.verifiedRows());
        return new GateResult(state.state(), state.expectedRows(), state.verifiedRows());
    }

    /** 执行回填；dryRun 只统计不写入。 */
    public Result backfillCurrentBook(boolean dryRun) {
        long userId = bookService.currentUserId();
        var user = users.findById(userId);
        if (user == null || !user.superAdmin()) {
            throw new ApiException(ErrorCode.FORBIDDEN, "仅超级管理员可执行隐私回填");
        }
        long bookId = bookService.currentBook().id();
        long before = backfill.remaining();
        long userBefore = backfill.remainingUsers();
        long migrated = dryRun ? 0 : backfill.backfillAll(bookId);
        long userMigrated = dryRun ? 0 : backfill.backfillAllUsers();
        long namesMigrated = dryRun ? 0 : backfill.backfillAllAccountNames();
        long after = backfill.remaining();
        // 三类密文一起核验：交易、用户联系方式、账户备注。
        boolean decryptable = dryRun
                || (backfill.verifyDecryptable(bookId) && backfill.verifyUsersDecryptable()
                        && backfill.verifyAccountsDecryptable());
        log.warn("[隐私] 回填结果 bookId={} before={} migrated={} after={} dryRun={}",
                bookId, before, migrated, after, dryRun);
        return new Result(before, migrated, after, decryptable, userBefore, userMigrated, namesMigrated);
    }
}
