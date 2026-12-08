-- 明文列清除（发布阶段 D，**手动执行**，不要直接放进 db/migration 随应用启动）
--
-- 前置条件（任一不满足都必须失败，不得“尽力而为”）：
--   1. privacy_migration_gate.state = 4（切读写完成）
--   2. expected_rows = verified_rows（回填行数与核验行数一致）
--   3. 不存在待回填行（交易、用户联系方式、账户备注三类都为 0）
--
-- 执行方式见 deploy/privacy-migration.md。

DELIMITER //
-- 先清理同名过程：上一次执行若在 SIGNAL 处中止，会残留过程导致无法重试。
DROP PROCEDURE IF EXISTS clear_finance_plaintext_if_ready//
CREATE PROCEDURE clear_finance_plaintext_if_ready()
BEGIN
    DECLARE gate_state INT DEFAULT 0;
    DECLARE expected BIGINT DEFAULT 0;
    DECLARE verified BIGINT DEFAULT 0;
    DECLARE pending_transactions BIGINT DEFAULT 0;
    DECLARE pending_users BIGINT DEFAULT 0;
    DECLARE pending_accounts BIGINT DEFAULT 0;

    SELECT state, expected_rows, verified_rows INTO gate_state, expected, verified
      FROM privacy_migration_gate WHERE id = 1;

    SELECT COUNT(*) INTO pending_transactions FROM finance_transaction
     WHERE deleted_at IS NULL
       AND ((merchant IS NOT NULL AND merchant_cipher IS NULL)
         OR (remark IS NOT NULL AND remark_cipher IS NULL));
    SELECT COUNT(*) INTO pending_users FROM sys_user
     WHERE (phone IS NOT NULL AND phone_cipher IS NULL)
        OR (email IS NOT NULL AND email_cipher IS NULL);
    SELECT COUNT(*) INTO pending_accounts FROM finance_account
     WHERE remark IS NOT NULL AND remark_cipher IS NULL;

    IF gate_state < 4 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '隐私迁移 gate 未推进到阶段 4，禁止清列';
    END IF;
    IF expected <> verified THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '回填行数与核验行数不一致，禁止清列';
    END IF;
    IF pending_transactions + pending_users + pending_accounts > 0 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '仍存在待回填明文，禁止清列';
    END IF;

    ALTER TABLE finance_transaction DROP COLUMN merchant, DROP COLUMN remark;
    ALTER TABLE sys_user DROP COLUMN phone, DROP COLUMN email;
    ALTER TABLE finance_account DROP COLUMN remark;

    -- 审计表多个列为 NOT NULL 且无默认值，必须显式给值。
    INSERT INTO sys_operation_log (module, feature, operation_type, target_type, request_method, request_path,
                                   summary, request_id, occurred_at, result, error_code, duration_ms, created_at)
    VALUES ('system-privacy', '清除隐私明文列', 3, 2, 'SQL', 'db/manual/V19__privacy_clear_plaintext.sql',
            JSON_OBJECT('gateState', gate_state, 'expectedRows', expected, 'verifiedRows', verified),
            UUID(), UTC_TIMESTAMP(3), 1, 0, 0, UTC_TIMESTAMP(3));
END //
DELIMITER ;

CALL clear_finance_plaintext_if_ready();
DROP PROCEDURE clear_finance_plaintext_if_ready;

-- 回退：清列不可逆。回退依赖“清列前”的加密备份（见 deploy/privacy-migration.md 第 4 节），
-- 不能通过 DDL 反向恢复明文。
