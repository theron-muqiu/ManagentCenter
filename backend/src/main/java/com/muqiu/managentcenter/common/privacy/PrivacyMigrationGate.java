package com.muqiu.managentcenter.common.privacy;

import com.muqiu.managentcenter.common.ApiException;
import com.muqiu.managentcenter.common.ErrorCode;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * 隐私迁移 gate：把“结构已备→已回填→已切读写→准许清列”固化为状态机。
 * 清列前的任何破坏性操作都必须先通过 {@link #requireCleanable()}。
 * 说明：生产环境推进 gate 应使用仅维护流程持有的凭据；应用账号不应具备推进权限。
 */
@Service
public class PrivacyMigrationGate {
    /** 状态：0 初始、1 结构就绪、2 回填核验完成、3 读写已切换、4 准许清列。 */
    public static final int READY_FOR_DROP = 4;

    private final JdbcTemplate jdbc;

    public PrivacyMigrationGate(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** gate 当前状态。 */
    public record State(int state, long expectedRows, long verifiedRows) {
        /** 是否允许执行清列。 */
        public boolean cleanable() {
            return state >= READY_FOR_DROP && expectedRows == verifiedRows;
        }
    }

    /** 读取当前状态。 */
    public State current() {
        return jdbc.queryForObject("SELECT state, expected_rows, verified_rows FROM privacy_migration_gate "
                        + "WHERE id=1", (rs, index) -> new State(rs.getInt(1), rs.getLong(2), rs.getLong(3)));
    }

    /** 推进到目标状态；必须逐级推进且回填行数一致。 */
    public State advance(int target, long expectedRows, long verifiedRows) {
        State now = current();
        if (target != now.state() + 1) throw new ApiException(ErrorCode.INVALID_INPUT, "gate 只能逐级推进");
        if (target >= 2 && expectedRows != verifiedRows) {
            throw new ApiException(ErrorCode.INVALID_INPUT, "回填行数与预期不一致");
        }
        jdbc.update("UPDATE privacy_migration_gate SET state=?, expected_rows=?, verified_rows=?, updated_at=NOW(3) "
                + "WHERE id=1 AND state=?", target, expectedRows, verifiedRows, now.state());
        return current();
    }

    /** 清列前校验：不满足即失败关闭。 */
    public State requireCleanable() {
        State now = current();
        if (!now.cleanable()) {
            throw new ApiException(ErrorCode.INVALID_INPUT, "gate 未准许清列或回填行数不一致");
        }
        return now;
    }
}
