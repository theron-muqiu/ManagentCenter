# 隐私明文列清除与回退流程（T019）

清列脚本：`backend/src/main/resources/db/manual/V19__privacy_clear_plaintext.sql`。
**它不在 `db/migration/` 下**，不会被应用启动自动执行——这是刻意的：清列是独立发布步骤，
与“扩展密文结构”的迁移绝不能同一次启动完成。

## 1. 前置条件（脚本内部逐条校验，不满足即 SIGNAL 失败）

1. `privacy_migration_gate.state = 4`（已切读写）。
2. `expected_rows = verified_rows`。
3. 待回填明文行数为 0：`finance_transaction(merchant, remark)`、`sys_user(phone, email)`、
   `finance_account(remark)` 三类都查。

任一条件不满足，脚本在任何 DDL 之前就抛错退出，**不会删掉任何列**。

## 2. 执行步骤

```sh
# 1) 确认 gate 与待回填行数（只读）
python3 tools/check_privacy_columns.py
python3 tools/run_privacy_backfill.py        # dry-run：只看计数，不写入

# 2) 若仍有待回填：先回填（维护流程，超管或维护账号）
#    交易：POST /api/finance/transactions/maintenance/privacy-backfill  {"dryRun": false}
#    用户：同一接口已包含 userRemainingBefore / userMigrated

# 3) 推进 gate 到 4（只能逐级，且行数必须与服务端计算一致）
#    注意：该接口默认**关闭**（privacy.gate.allow-api-advance=false），
#    因为“应用账号也能推进 gate”等于给了应用自行解锁清列的能力。
#    生产请在维护流程中直接改库或临时开启后立即关闭：
#    UPDATE privacy_migration_gate SET state=4, ... （需维护凭据）
#    本机演练可临时启动 PRIVACY_GATE_ALLOW_API_ADVANCE=true：
#    POST /api/finance/transactions/maintenance/privacy-gate  {"target": 4, "expectedRows": <核验行数>}

# 4) 在**维护专用账号**下执行清列（应用账号不得拥有 DDL 权限）
mysql -h <host> -u <maintenance-user> -p <db> < backend/src/main/resources/db/manual/V19__privacy_clear_plaintext.sql

# 5) 验证
#    列已消失：SHOW COLUMNS FROM finance_transaction LIKE 'merchant';
#    业务可用：tools/e2e_privacy_masked.py、tools/e2e_import_acceptance.py
```

## 3. 禁止事项

- 禁止把本脚本复制进 `db/migration/` 后随应用启动执行。
- 禁止应用账号拥有 `ALTER`/`DROP` 权限；gate 只能由维护流程推进。
- 禁止在仍有待回填行时“跳过校验”执行清列。
- 禁止删除或改写历史迁移（V1–V18）。

## 4. 回退（清列不可逆）

1. 回退**只能在清列前的备份上恢复**：清列前必须做一次加密备份，
   并在恢复后核对 `verified_rows` 与备份中的密文行数一致。
2. 恢复后应用仍可读（读路径优先解密密文列），但明文列已不存在——
   因此恢复只会回到“清列前一刻”的状态，不会产生新的明文。
3. 若无法恢复且密文丢失，视为数据销毁事件，按事故流程处理，不得以“重新导入”掩盖。

## 5. 演练（T080/T081 要求）

在专用 `rbac_test_*` 库上演练：

| 演练 | 期望 |
| --- | --- |
| gate=0 直接执行脚本 | SIGNAL 失败，列仍在 |
| 仍有待回填行 | SIGNAL 失败，列仍在 |
| expected ≠ verified | SIGNAL 失败，列仍在 |
| 三条全满足 | 列被删除，审计表新增一条 `system-privacy / 清除隐私明文列` |
| 删除后重跑 | 脚本因列不存在而报错（幂等性责任在执行侧，需人工判断） |

**演练结果（2026-11-19，真实执行）**：`tools/rehearse_privacy_clear.py` 在新建的 `rbac_test_clear_*` 库上
跑通四类场景，输出：

```json
{"CLEAR_REHEARSAL_OK": {
  "gate_not_ready":   {"failed": true, "message_matched": true, "merchant_still_there": true},
  "row_mismatch":     {"failed": true, "message_matched": true, "merchant_still_there": true},
  "pending_plaintext":{"failed": true, "message_matched": true, "merchant_still_there": true},
  "clean":            {"succeeded": true, "merchant_dropped": true, "phone_dropped": true,
                       "account_remark_dropped": true, "audit_rows": "1"}}}
```

即：三种门禁不满足都**明确失败且列未动**；全部满足后三张表的明文列被删除，并写入 **1 条审计**。
演练还暴露并修掉两个脚本缺陷：过程残留导致**无法重试**、审计插入缺少 NOT NULL 列。

**仍未执行**：生产环境的真实清列（需要维护凭据与备份）；演练库在一次运行后即删除。
