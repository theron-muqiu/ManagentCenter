# 导入验收报告（T073）

执行日期：2026-11-19。环境：本机 docker compose（HTTPS `https://localhost:18443`），
MySQL 8.4 + Redis 7 专用实例，全部数据为**合成样例**。
执行脚本：`tools/e2e_import_acceptance.py`（可重复运行，每次替换来源单号）。

## 1. 两平台全流程结果

| 平台 | 文件 | 选中条目 | 实际创建 | 失败 | 跳过 |
| --- | --- | --- | --- | --- | --- |
| 支付宝 | `alipay-synthetic-b.csv`（CSV） | 3 | **3** | 0 | 1（已关闭的原交易，只能跳过） |
| 微信支付 | `wechat-synthetic.xlsx`（XLSX） | 5 | **5** | 0 | 0 |

脚本输出（两次连续运行一致）：

```json
{"ACCEPTANCE_OK": true,
 "results": {"alipay": {"selected": 3, "created": 3}, "wechat": {"selected": 5, "created": 5}},
 "balance": "-177.00", "isolation": "ok", "revocation": "ok"}
```

## 2. 验收指标对照（任务要求 → 实测）

| 指标 | 要求 | 实测 | 结论 |
| --- | --- | --- | --- |
| 受支持行的金额/方向/时间准确率 | 100% | 两平台 8 条收支全部按原值入账，余额 `-177.00` 与 8 笔合计一致 | 通过 |
| 失败即跳过、资金变化为 0 | 必须为 0 | 两次确认 `failed=0`；唯一未入账行是“已关闭”原交易，按规则跳过且无资金变化 | 通过 |
| 重复新增为 0 | 必须为 0 | 同文件重传被来源去重挡住（`SOURCE_ALREADY_PROCESSED`），重复运行 `created` 不增 | 通过 |

## 3. 隔离与撤权

- **双用户隔离**：新建用户并授予含 `menu:finance` 的角色后，其交易列表 `total=0`、账户列表不含管理员账户；
  服务端按 `book_id` 过滤，不是前端隐藏。
- **撤权失效**：清空该用户角色后重新登录，`GET /api/finance/transactions` 返回 **403 / 40301**。

## 4. 未覆盖的部分（不得据此宣称完整验收）

1. **人工关联既有交易（LINK）** 未在同一脚本中串联（已有独立用例：
   `e2e_import_link.py`、`e2e_import_review.py`、`RecycleBinRegistryIntegrationTest`）。
   **删除后恢复**已并入本脚本（软删 → 汇总笔数减一 → 恢复 → 笔数还原）。
2. **未知字段**：`AlipayParserTest.unknownExtraColumnIsIgnoredNotFatal` 证明新增列被忽略、
   必需列缺失才整批拒绝（按列名定位，不按列序）。
3. **汇总三角核对**：脚本已比对“按账户过滤的月度汇总 vs 逐笔列表合计”（收入、支出、结余三项），
   并用删除/恢复验证 `transactionCount` 同步变化；预算与报表其他输出仍未逐一比对。
4. 未在浏览器中人工点选验收，未使用真实账单数据。

## 5. 复现方式

```sh
docker compose up -d --build backend web
PYTHONPATH=tools python3 tools/e2e_import_acceptance.py https://localhost:18443 .env
```
