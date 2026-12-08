# 实施基线（T001）

日期 2026-11-12。用于冻结旧功能与统计口径，并记录实施环境。**不是验收报告**；
未执行的检查已单独标注，不能据本文宣称任何安全、财务或视觉门禁通过。

## 环境实测

| 项目 | 结果 |
| --- | --- |
| Windows Java | 1.8.0_371（`JAVA_HOME=D:\DevTools\jdk`），**不满足 Java 21** |
| WSL Ubuntu | 运行中；OpenJDK 21.0.13 可用；Maven 9.3.12（经 `/mnt/d`）可用 |
| Node / pnpm | v22.22.0 / 11.23.0 |
| Docker | Windows 无；WSL Docker 29.7.2 可用 |
| 本机 MySQL/Redis | 13316/13317/13379/13380 均未监听；本轮未启动容器 |
| KMS / TLS 证书 | **未提供**；无外部密钥服务与受信证书 |
| 清单门禁 | `checklists/requirements.md` 16/16 通过 |

结论：后端构建/测试须在 WSL 使用 Java 21；涉及数据库的测试需要先起专用 MySQL/Redis。
**不得**用 Windows JDK 8 构建本项目。

## 现有资产

- 后端：147 个主源码文件、11 个测试文件、3 个 Flyway 迁移（V1—V3）。
- 前端：23 个 Vue 文件、11 个测试文件；现有测试不含 finance 分区。
- 建议构建命令：WSL 中 `cd /mnt/d/workspace/local/ManagetnmentControl/backend && mvn test`；
  前端 `pnpm test && pnpm typecheck && pnpm build`。

## 本轮实际执行与未执行

已执行：

- Java/Node/pnpm/Docker 可用性检查、端口监听检查、依赖版本元数据查询（Maven Central）。
- 生成合成样例并校验微信表头第 18 行/11 列、支付宝 GB18030/表头第 24 行/13 列/尾制表符。
- WSL Java 21 执行 `mvn -q -DskipTests compile` **通过**（含新增 commons-csv 1.14.1、poi-ooxml 6.0.0），
  仅证明编译可用，未运行测试、未执行 SCA。

**未执行**：`mvn test`、`pnpm test`、数据库集成测试、容器启动、浏览器验证、视觉审阅、
KMS/TLS 演练。原因见“门禁与阻断”。

## 旧功能与统计口径冻结

页面与操作矩阵以 [计划 §UI Scope](<plan.md>) 为准，本轮不重复抄录；实施时逐项勾选保留结果。
财务口径沿用既有实现与规格：月度收入=收入合计、月支出=支出合计、退款冲减、净支出=支出−退款、
结余=收入+退款−支出；转账与调整不计收支；总资产=账户余额合计；余额=初始余额+有效流水。
**本轮不得修改**这些含义、权限边界、历史数据与既有接口字段语义；如需变更先回设计。

## 已知缺口（实施前必须处理，不得静默忽略）

1. 隐私明文：sys 联系方式、finance 商户/备注/账户备注仍明文读写；无统一加解密/脱敏能力。
2. 传输：本机编排仍为 HTTP；`deploy/README.md` 已承认不满足加密要求。
3. 财务并发：退款基准、原支出减额、恢复校验存在不足（见 research §4）。
4. 契约：ErrorCode 40903 重码；OperationType.EXPORT=8 与查询上限不一致；前端有重复 Page 类型。
5. 测试：finance 无前端测试与事务集成覆盖。

## 门禁与阻断（本轮未解除）

| 门禁 | 状态 | 影响 |
| --- | --- | --- |
| 外部 KMS 工作负载身份 | 未提供 | 加密写入、回填、导入预览密文无法按设计运行 |
| 受信 HTTPS 证书/代理 | 未提供 | 敏感接口“失败关闭”无法实测 |
| 专用 MySQL/Redis | 未启动 | 集成/并发/迁移测试无法运行 |
| 真实账单脱敏样例 | 用户已提供结构，但原件不得入库 | 适配器只能先用合成样例开发 |
| 四代表页用户审阅 | 未反馈 | US4 视觉验收不能标记通过 |

因此：Phase 1 可完成；Phase 2 起凡依赖 KMS/DB 的任务在环境到位前**一律视为阻塞**，
不得用明文、硬编码密钥或跳过测试替代。

## 增量实施记录：公共契约（T006—T012，2026-11-12）

已落地：

- `contracts/catalog/enums.json`、`errors.json` 成为唯一权威；生成器 `tools/generate_contracts.py`
  产出 `backend/.../common/enums/{system,finance,imports,privacy}/*.java`、`common/ErrorCode.java`、
  `frontend/src/shared/{enums,errors}.ts`；`tools/check_contracts.ps1 --check` 可检出漂移。
- 旧 `system/enums`、`finance/enums` 已迁移并删除，引用统一指向公共包；`TransactionSource` 增加 1/2。
- 修复 40903 重码：角色保留 40903，财务目标停用改为 **40914**；新增 import/privacy 异常码。
- 公共 DTO：`Issue`、`ErrorData`、`PageRequest`、`BatchResult`、`BatchItemResult`；`ApiResponse.failure`
  只接受公共错误负载。
- `ApiExceptionHandler`、`SecurityConfiguration`、`TokenAuthenticationFilter` 统一经 `ApiErrorWriter`
  输出 `code/message/data(traceId,issues)`；业务异常 detail 不再回显。
- 前端 `ApiResponse/Issue/ErrorData/BatchResult` 类型统一，删除 finance 内重复 `Page`；
  操作记录筛选上限改为 8。

实际执行结果：

| 命令 | 结果 |
| --- | --- |
| `python tools/generate_contracts.py --check` | 通过（30 文件同步） |
| WSL Java21 `mvn -Dtest=PublicCatalogTest,PublicContractIntegrationTest test` | **通过** |
| WSL Java21 `mvn -q test-compile` | **通过**（全部测试源码编译） |
| `pnpm exec vitest run src/api/http.spec.ts src/shared/catalog.spec.ts` | 4/4 通过 |
| `pnpm typecheck` | 通过 |

**未执行/失败项**：`mvn test` 全量（需专用 MySQL/Redis，未启动）；`pnpm test` 全量有
`styles.spec.ts` **2 个基线失败**（`.finance-tabs > .el-tabs__header: margin-bottom` 不在布局白名单），
本轮未改 `styles.css`，该失败属既有问题，留待 US4 样式任务处理。

## 导入预览切片（2026-11-16）

已实现并实测：上传 → 解析 → 预览 → 取消，**不含确认入账**（US2 起未实现）。

| 项 | 结果 |
| --- | --- |
| 迁移 V4（批次/条目/操作/来源登记） | 已在开发库应用，Flyway 记录 V4=success |
| 微信 XLSX / 支付宝 CSV 解析 | 合成样例分别 7 行 / 6 行，金额 `12.00`、方向与状态映射通过 |
| 上传与预览接口 | 202 受理、批次轮询至待核对、分页条目、取消、操作状态查询 |
| 加密与脱敏 | 条目商户/编号/备注为 AEAD 密文；接口只返回 `样例***`、`SYN-****0001`；库内明文匹配 0 行 |
| 传输门禁 | HTTP 301 → `https://localhost:18443`；直连后端导入接口返回 403/40320 |
| 密钥供应 | 开发密钥改为 docker secret 挂载（`file:/run/secrets/...`），已从 `.env` 移除，`.dev-secrets/` 忽略入库 |
| 文件边界 | 20 MiB、10,000 行、256 列、8,192 字符、XLSX 展开/压缩比、公式与宏/外链拒绝 |

验证命令与结果：`mvn -Dtest=BillParserTest,PrivacyCipherTest,PublicCatalogTest,PublicContractIntegrationTest test` 通过；
`python3 tools/e2e_import_check.py https://localhost:18443 <fixture> .env 2 6` 与 `… 1 7` 均输出 `E2E_OK`。

**已知偏差（不得当作已满足）**：

1. 微信解析使用 POI DOM 读取，未实现计划中的 SAX 流式；10,000 行/20 MiB 下内存占用未压测。
2. 解密密钥来自开发 secret 文件，不是外部 KMS；生产路径未实现，密钥轮换/双版本未实现。
3. 原件在内存中解析、不落盘，因此没有“加密临时文件”实现；未上传大文件内存上限做独立压测。
4. 重复仅在同一批次内按来源指纹识别；来源登记表尚未在确认时写入，跨文件去重（US3）未实现。
5. 确认入账、补充账户/分类、关联已有记录、疑似重复核对（US2/US3）均未实现；界面只有只读预览。
6. 本地 HTTPS 为自签证书，浏览器会提示不受信任；生产证书与 HSTS 策略未验证。
7. 前端仅手工走查，未新增 `ImportSection.spec.ts`；T037/T038 仍未勾选。

### 第二轮加固（2026-11-16）

- 新增公共错误码 `41021 IMPORT_CANCELLED`（同步 catalog、生成物、契约与验证指南）。
- 取消语义闭合：解析中取消返回 202 受理；待核对取消立即清除条目；已取消批次读取条目返回 410/41021。
- 读取时惰性过期：过期批次直接转 8，不需要等每小时任务；条目返回 410/41020。
- 操作查询返回真实 `kind`，不再固定为 0。
- 验证：`tools/e2e_import_lifecycle.py` 输出
  `LIFECYCLE_OK {"cancel":41021,"expired":41020,"kind":0}`；后端契约/解析/加密测试仍全绿；
  `generate_contracts.py --check` 同步 30 个文件。

仍属部分实现：取消仅覆盖预览与解析，**没有确认入账**；来源登记/跨文件去重未写入；
KMS 仍为开发 secret；T031 的流式 SAX、T034 的租约恢复、T036 的原件加密临时区均未实现。

### 第三轮增补：安全结果历史（2026-11-16）

- 取消/过期不再删除条目：改为清除来源编号、商户、备注、对手方与映射字段的密文载荷，
  保留行号、处理状态、错误码和本地交易 ID。读取时对历史取消/过期批次幂等补清。
- 新增 `GET /api/finance/imports/batches/{id}/results`，分页返回安全结果，不含金额/时间/隐私字段。
- 前端增加“最近批次”列表与“安全结果历史”对话框；取消/过期后仍可查看结果。
- 实测：`LIFECYCLE_OK`；取消后 items 410/41021、详情 200、results 200；
  过期后 items 410/41020、results 200；数据库中 state∈{7,8} 的批次加密载荷计数均为 **0**。
- 仍未实现：结果重试与本地交易跳转（US3 其余部分）。

### 第四轮：收入/支出确认入账（US2 首段，2026-11-16）

已实现：

- `PATCH /batches/{id}/items/{itemId}`：补充账户、分类、类型（仅 0/1）、金额、时间与选中状态，
  版本乐观锁；未提供字段保持原值；保存后重算 READY/NEEDS_INPUT。
- `POST /batches/{id}/confirm`：显式选集（≤500）逐条确认，复用既有
  `FinanceTransactionService.createIncomeOrExpense`（金额、时间、账户基准、分类方向校验），
  每条独立事务，允许部分成功；本地 requestId 为 `imp-{itemId}`，重复确认不会重复入账。
- 入账后写 `finance_source_registry`（HMAC 盲索引 + 来源编号密文 + 交易引用），
  预览解析时据此把已入账来源标为“已处理”，实现**跨文件重复提示**。
- 前端增加勾选、账户/分类选择、“批量指定”和“确认入账”。

实测：

```text
CONFIRM_OK {"created": 3, "duplicateOnReupload": 3}
```

- 6 条合成交易入账（两轮各 3 条），账户基准与类别校验生效；
- `finance_transaction` 共 6 行，`merchant`/`remark` 均为 NULL（未把明文带入账本）；
- `finance_source_registry` 6 条；条目 processing_state=1 共 6 条；
- 同文件重传时 3 条已入账来源被标为重复，确认时返回 40922 拒绝再次入账。

**偏差与未完成（重要）**：

1. 确认接口已改为 **202 + operation 轮询**（第五轮完成），与契约一致；同步 200 的旧偏差已消除。
2. 仅支持收入/支出；转账、退款、调整仍返回 NEEDS_INPUT，未接入对应写入路径。
3. 商户/备注未写入账本（现有列仍明文），待 T017 加密改造后再迁入，避免制造新的明文隐私。
4. 5xx/部分失败的“仅重试失败项”、SKIP 的界面入口、来源 LINK 到既有手工交易均未实现。
5. 跨文件去重存在“预检查通过后并发入账”的窄竞态；单用户开发环境可接受，生产前需改为来源登记先行事务。
6. 前端仍无组件测试；多批次分段确认场景仍未覆盖（每批一次确认，剩余条目可再次确认）。


### 第五轮：确认异步化与停止（2026-11-16）

- 新增迁移 V5：`finance_import_operation` 增加加密选集与失败码。
- `POST /confirm` 改为 202 受理：校验选集版本后，将 `[{itemId,version}]` 加密存入 operation，
  批次转“入账中”，交由有界线程池执行；operation 终态 2 成功 / 3 部分成功 / 4 失败。
- 后台线程用 `FinanceBookService.contextOf(bookId)` 重建账本上下文，复用
  `FinanceTransactionService.createIncomeOrExpense(book, request)`；每条独立事务，失败只影响该条。
- 后台逐条重新鉴权：账号启用且具备 `menu:finance` 才执行；否则 operation=4、批次回到待核对。
- `POST /operations/{id}/stop`：校验 operation.version，只停止未开始条目；已终态返回 40902。
- 前端确认后轮询 operation，结束后刷新批次与条目，并提供“停止确认”。

实测：

```text
CONFIRM_OK {"created": 3, "duplicateOnReupload": 3}
LIFECYCLE_OK {"cancel": 41021, "expired": 41020, "kind": 0}
E2E_OK
STOP_DONE 409 40902        # 已完成 operation 拒绝停止
```

数据库：Flyway V5=success；确认 operation `kind=1,state=2` 且选集密文已清空；
入账交易 merchant/remark 仍为 NULL（未引入明文隐私）。

仍未完成：转账/退款/调整入账、仅重试失败项、SKIP 界面、LINK 既有交易、
跨文件判重的并发竞态、US4 全站 UI 重构；前端无组件测试。


### 第六轮：失败重试闭环（2026-11-16）

- 允许对 `processing_state=4` 的失败条目再次补充映射并重新确认；成功条目（1/2/3）仍不可重做。
- 前端在批次存在失败项时显示“重试失败项”，只提交失败条目（最多当前 100 行）。
- 幂等仍由 `imp-{itemId}` 与来源登记保证：已入账条目不会被重复写入。

实测：

```text
RETRY_OK {"failedBefore": 1, "createdAfter": 1}
CONFIRM_OK {"created": 3, "duplicateOnReupload": 3}
LIFECYCLE_OK {"cancel": 41021, "expired": 41020, "kind": 0}
```

仍未完成：仅重试已越过 100 条分页时只处理当前页；LINK 既有手工交易；
转账/退款/调整入账；US4 全站 UI；前端组件测试。


### 第七轮：关联既有手工交易（2026-11-16）

- 条目补充新增 `decision=1`（LINK）：校验目标交易属于本账本、版本一致后，
  确认时只登记来源并标记“已关联”，**不新增交易、不改变金额/账户/类型**。
- 目标失效或已删除返回 INVALID_REFERENCE；同一来源重复登记返回 SOURCE_ALREADY_PROCESSED。
- 前端支持勾选单条后“关联既有交易”：输入本地交易 ID，读取版本后提交。

实测：

```text
LINK_OK {"linked": 1, "transactions": 1}
```

- 关联后批次 linked=1；同月交易总数在关联前后**不变**（未新增资金）；
- 重传同文件时该来源被标为已处理；
- 四链路回归：CONFIRM_OK / RETRY_OK / LIFECYCLE_OK / E2E_OK 全部通过。

修复记录：`patch` 中 `Long` 与 `long` 混用三元表达式会触发自动拆箱 NPE，
已改为显式分支；该类问题需在后续代码中避免。

仍未完成：转账/退款/调整入账、来源登记先行事务（消除判重竞态）、
确认逐条结果视图、US4 全站 UI、前端组件测试。


### 第八轮：来源占位先行，消除判重竞态（2026-11-16）

- 入账/LINK 前先向 `finance_source_registry` 插入“占位”行（`transaction_id=NULL`），
  由唯一约束保证同一来源事件跨批次只能成功一次；成功后再绑定交易，失败则释放占位。
- 崩溃遗留占位由清理任务删除（超过 15 分钟且未绑定），避免永久阻塞重试。
- 预览仍用同一唯一键标记“已处理”；即使判重条目被补全并强行确认，也会被约束拒绝且不产生资金变化。

实测：

```text
CONFIRM_OK {"created": 3, "duplicateOnReupload": 3}   # 含“判重条目确认被拒、交易数不变”断言
RETRY_OK / LINK_OK / LIFECYCLE_OK / E2E_OK
遗留占位：0
```

仍未完成：刷新/过期下 operation 的逐条结果视图、跨页重试、
转账/退款/调整入账、US4 全站 UI、前端组件测试。


### 第九轮：转账与账户调整入账（2026-11-16）

- 条目映射支持 `type=2` 转账（转出/转入账户，必须不同）与 `type=4` 账户调整（账户 + 方向）。
- 后台确认复用 `createTransfer(book, req)` / `createAdjustment(book, accountId, req)`，
  仍逐条独立事务、来源占位先行、失败释放。
- 前端增加“转出/转入账户”“指定为转账”“调整方向”“指定为调整”。
- 退款（type=3）仍拒绝，需先支持选择原支出；当前返回 INVALID_REFERENCE。

实测：

```text
TRANSFER_OK {"transfer": "12.00", "adjust": "28.50"}
```

- 两账户余额分别等于“调整增加 − 转账转出”与“转账转入”；
- 批次 created=2；确认与关联、重试、取消/过期、预览全部回归通过。

仍未完成：退款入账（原支出选择/累计退款上限）、operation 逐条结果视图、
跨页重试、US4 全站 UI、前端组件测试。


### 第十轮：退款入账（2026-11-16）

- 条目映射支持 `type=3` 退款：指定原支出与退款到账账户，确认时调用
  `createRefund(book, originalId, req)`，继承原支出分类并由既有行锁校验累计退款上限。
- 原支出必须是本账本未删除支出；时间不得早于原支出；超额返回 REFUND_EXCEEDED 并只标记该条失败。
- 前端增加“指定为退款”（输入原支出 ID，使用已选账户作为到账账户）。

实测：

```text
REFUND_OK {"refunded": "12.00", "overLimitRejected": true}
```

- 退款到账账户余额 +12.00；对同一原支出再退 100（剩余仅 88）被拒，余额不变；
- 确认、重试、关联、转账/调整、取消/过期、预览六条链路全部回归通过。

仍未完成：operation 逐条结果视图、跨页重试、US4 全站 UI、前端组件测试。


### 第十一轮：批量映射端点（2026-11-16）

- 新增 `PATCH /batches/{id}/items`：单次最多 500 项，逐条乐观版本校验，
  返回公共 `BatchResult`（total/succeeded/failed/unprocessed + 逐条 code/message）。
- 单条 PATCH 保留；前端批量指定、转账、调整、退款改走一次请求，部分失败给出提示。
- 语义：某条版本冲突/校验失败不影响其他条目；成功条目返回最新 ItemView。

实测：

```text
CONFIRM_OK {"created": 3, "duplicateOnReupload": 3}   # 含 4 项批量中 3 成功 1 失败的断言
BULK_PARTIAL {'total': 2, 'succeeded': 1, 'failed': 1, 'unprocessed': 0}
```

其余六条链路回归通过。

仍未完成：operation 逐条结果视图、跨页重试、US4 全站 UI、前端组件测试；
批量映射未在 PATCH 阶段校验分类/账户是否启用（推迟到确认时校验）。


### 第十二轮：映射阶段引用校验（2026-11-16）

- PATCH（单条与批量）现在立即校验显式提供的分类与账户：
  分类必须属于本账本、启用且方向匹配；账户必须属于本账本且启用。
- 无效引用在保存阶段返回公共错误码，不再拖到确认时才失败；其余条目仍可部分成功。

实测：

```text
CONFIRM_OK {"created": 3, "duplicateOnReupload": 3}   # 含“不存在分类在 PATCH 阶段失败”断言
RETRY_OK / LINK_OK / TRANSFER_OK / REFUND_OK / LIFECYCLE_OK / E2E_OK
```

说明：仅校验本次显式提交的引用；历史映射中后来被停用的账户/分类仍由确认阶段兜底。
仍未完成：operation 逐条结果视图、跨页重试、US4 全站 UI、前端组件测试。


### 第十三轮：跨页重试与组件测试（2026-11-16）

- “重试失败项”改为跨页收集（每页 100，最多扫描 5000 行），按每次 500 条分批确认，
  不再局限于当前页。
- 新增 `frontend/src/views/finance/ImportSection.spec.ts`：
  1) 渲染最近批次并打开安全结果（断言不含金额/商户字段的展示路径）；
  2) 失败项在第 2 页时仍会被收集并仅提交失败条目。

实测：

```text
ImportSection.spec.ts  2 passed
前端全量：25 passed，2 failed（均为既有 styles.spec.ts 的 .finance-tabs 布局白名单基线失败）
RETRY_OK / CONFIRM_OK / web:200
```

仍未完成：operation 逐条结果视图、US4 全站 UI、其余组件测试；
`styles.spec.ts` 的两个基线失败仍未处理。


### 第十四轮：operation 级逐条结果（2026-11-16）

- 迁移 V6：`finance_import_item` 增加 `operation_id` 与索引；确认线程处理条目时写入该操作。
- 新增 `GET /operations/{id}/results`：按行号分页返回 itemId、rowNo、processingState、数字 issues、
  resultTransactionId，不含金额/商户/备注/来源编号。
- 前端确认完成后可“查看本次结果”，展示逐条成功/失败与交易标识。

实测：

```text
CONFIRM_OK {"created": 3, "duplicateOnReupload": 3}   # 含 operation results total=3、无隐私字段断言
RETRY_OK / LINK_OK / TRANSFER_OK / REFUND_OK / LIFECYCLE_OK / E2E_OK
Flyway V6=success；operation_id 已写入 10 条
```

仍未完成：US4 全站 UI、styles 基线失败、其余组件测试；
结果接口一次最多 200 行、前端仅展示第一页。


### 第十五轮：样式红测清理与生命周期 410 覆盖（2026-11-16）

- 修复 `styles.spec.ts` 两个既有失败：`.finance-tabs` 改用 `margin` 简写；
  预算表单标签改用 `.finance-field` 类，不再用原生 `label` 选择器。
- 生命周期脚本新增断言：取消后编辑/确认返回 410/41021，过期后编辑/确认返回 410/41020。
- 修复不支持的 Content-Type 落到 50000 的问题，统一返回 400/40001。

实测：

```text
前端全量：27 passed / 14 files（无失败）
LIFECYCLE_OK {"cancel": 41021, "expired": 41020, "kind": 0}   # 含编辑/确认 410 断言
MEDIA_TYPE 400 40001
```

仍未完成：US4 全站 UI、结果分页、其余组件测试；T086 的 stop 在取消/过期后的 410 尚未覆盖。


### 最终验证快照（2026-11-16）

```text
E2E_OK（支付宝）
E2E_OK（微信）
LIFECYCLE_OK {"cancel":41021,"expired":41020,"kind":0}
CONFIRM_OK {"created":3,"duplicateOnReupload":3}
RETRY_OK {"failedBefore":1,"createdAfter":1}
LINK_OK {"linked":1,"transactions":1}
TRANSFER_OK {"transfer":"12.00","adjust":"28.50"}
REFUND_OK {"refunded":"12.00","overLimitRejected":true}
前端全量：27 passed / 14 files
后端解析/加密/契约测试：通过
契约生成物：30 文件同步
容器：backend/mysql/redis/web 全部 healthy（web 健康检查改为 HTTPS 探测）
传输：https 200、http 301、直连后端导入 403/40320
任务：17/89 已勾选，72 项未完成并保持未勾选
```

导入能力范围：微信 XLSX / 支付宝 CSV 上传解析、加密预览、取消/过期历史、批量映射、
收入/支出/转账/调整/退款/关联既有交易、跨文件判重、异步确认与停止、operation 逐条结果；
商户/备注未写入账本（避免明文），退款原支出为手输 ID，US4 全站 UI 与其余任务未完成。
