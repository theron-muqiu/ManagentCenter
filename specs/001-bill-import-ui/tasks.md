---
description: "微信/支付宝账单导入与个人后台全站暗色重构实施任务"
---

# Tasks: 微信/支付宝账单导入与个人后台全站暗色 UI

**Input**: [规格](<spec.md>)、[计划](<plan.md>)、[模型](<data-model.md>)、[研究](<research.md>)、[公共契约](<contracts/common-contracts.md>)、[导入契约](<contracts/import-api.md>)、[参考分析](<reference-analysis.md>)、[验证指南](<quickstart.md>)。
**Governance**: 宪章1.1.0；当前Git分支develop。此清单不授权部署、生产数据迁移或复制真实账单。
**Tests**: 规格SC-001—SC-009及宪章明确要求验证，故包含测试任务；先建立失败测试再实现，记录真实执行结果。
**Organization**: Setup → Foundational → US1(P1) → US2(P1) → US3(P2) → US4(P2) → 跨场景验收。

## Format: `[ID] [P?] [Story] Description`

所有框初始未完成。[P]仅表示该组依赖均完成后可与同组不同文件任务并行，不意味着可跳过前置。
正文路径为仓库根相对路径；新文件是计划写入位置，不表示已存在。编号执行顺序以依赖章节为准。
不得将“已写测试/已构建/已静态检查”当作财务、安全、视觉或用户验收通过。

## Path Conventions

每条任务至少一个完整仓库相对路径；同任务后续只写文件名时，必须已给出该目录且本任务不跨目录，
跨目录的每个文件都要重写完整路径，不得让人从相邻文件名推断目录。
同一文件由一名执行者持有，遇同文件任务串行或由Lead整合。
T078—T089是`/speckit-analyze`后追加的修订任务；其执行位置由所属阶段和依赖章节决定，不以编号排在末尾为准。
迁移版本V4/V5/V6是当前拟定名，开始实施先确认实际最大Flyway版本后顺延，禁止修改V1—V3历史。

## Phase 1: Setup（范围、基线与样例）

**Purpose**: 冻结旧功能/财务口径，确认测试环境和文件结构，不创建新产品或替换技术栈。

- [x] T001 在 `specs/001-bill-import-ui/implementation-baseline.md` 建立计划页面操作矩阵、现有测试结果及存量缺口基线，确认个人后台定位、原权限与财务口径；未执行项明确标注，禁止将已有失败归入新功能成功。
- [x] T002 [P] 在 `specs/001-bill-import-ui/format-profiles.md` 固定微信XLSX与支付宝CSV结构规则：按列名找表头不硬编码行号，Excel日期/金额类型、CSV GB18030严格解码/尾空列/编号尾Tab规范化；列明平台状态组合与未知待核对，不记录真实用户值或本机私人路径。
- [x] T003 [P] 在 `backend/src/test/resources/finance/import/` 创建完全合成CSV/XLSX样例与生成说明，覆盖普通收支、退款原单、转账、未知中性项、多行引用、前导零、48位编号、尾Tab、关闭失败、重复/相似交易及损坏文件；禁止拷贝或改写真实账单行作为fixture。
- [ ] T004 在 `backend/pom.xml` 锁定经官方发布与SCA核验的Commons CSV、POI维护版本，在 `specs/001-bill-import-ui/dependency-review.md` 记录许可证及参考边界；不引入Python/Beancount/LLM运行依赖，不执行参考仓库脚本。
- [x] T005 在 `deploy/README.md` 记录专用MySQL/Redis、受控KMS工作负载身份、本地受信HTTPS准备及安全注入方式；测试数据库必须满足既有rbac_test保护，无生产连接、密钥文件、真实证书私钥或凭据入仓。

- [x] T078 在 `specs/001-bill-import-ui/format-profiles.md` 明确首期真实范围：微信XLSX与支付宝CSV为已核验交付格式，微信CSV及其他变体不承诺；同时将容量统一为20 MiB=20,971,520字节并同步前端提示/代理/服务端/边界测试的字节值，移除旧“20 MB”解释。
- [x] T079 [P] 在 `frontend/src/views/finance/` 与 `deploy/nginx/default.conf` 记录并验证上传大小提示文案、客户端预检与代理client_max_body_size一致采用20,971,520字节文件上限（总请求可略大于文件上限），超限提示不得声称已部分导入。

**Checkpoint**: T001—T005、T078/T079完成；样例只代表结构回归，尚不代表双平台全部格式/语义兼容。

## Phase 2: Foundational（所有故事的阻断前置）

**Purpose**: 公共契约、安全基础与共用财务规则。任何故事投入真实数据运行前必须全部完成。

### 公共库与统一契约

- [x] T006 在 `contracts/catalog/enums.json` 和 `contracts/catalog/errors.json` 建立公共权威清单，逐项落实公共契约所有分域枚举/稳定编码/中文label及异常HTTP/模板/参数；状态不得字符串或ordinal，原交易type“0收入/1支出/2转账/3退款/4调整”及MANUAL=0不改义；40903角色保留、财务停用迁至40914，认证40101/40301/50301不变。
- [x] T007 在 `tools/generate_contracts.py` 实现确定性生成器，生成 `backend/src/main/java/com/muqiu/managentcenter/common/enums/`、`frontend/src/shared/enums/` 与公共错误映射，迁移原system/finance引用并去除重复手写映射；生成物不得手改，枚举未知值不回落默认。
- [x] T008 [P] 在 `backend/src/test/java/com/muqiu/managentcenter/common/PublicCatalogTest.java`、`frontend/src/shared/enums/catalog.spec.ts` 和 `tools/check_contracts.ps1` 建立重生成无差异、同域编码唯一、旧码快照和错误重码检查；覆盖LogResult成功1与响应code成功0分离及OperationType.EXPORT=8，不自行创建相互矛盾字典。
- [x] T009 在 `backend/src/main/java/com/muqiu/managentcenter/common/ApiResponse.java`、`backend/src/main/java/com/muqiu/managentcenter/common/PageData.java`、`backend/src/main/java/com/muqiu/managentcenter/common/dto/` 与 `frontend/src/api/types.ts` 定义公共ApiResponse/Issue/ErrorData/PageRequest/BatchResult及显式业务DTO；“page>=1，size1..100”、默认1/20，ID“正十进制字符串<=19位且<=有符号BIGINT最大值”、version非负同界，时间UTC毫秒Z，金额字符串，集合[]与null/缺省语义固定。
- [x] T010 在 `backend/src/main/java/com/muqiu/managentcenter/common/ErrorCode.java`、`backend/src/main/java/com/muqiu/managentcenter/common/ApiException.java`、`backend/src/main/java/com/muqiu/managentcenter/common/ApiExceptionHandler.java`、`backend/src/main/java/com/muqiu/managentcenter/common/ApiErrorWriter.java` 集成生成异常库和受约束模板，取消任意detail对外覆盖；处理校验/类型/未知字段/业务/未预期异常，复用40902版本冲突和40910退款超限，禁止唯一键一概误报账号重复。
- [x] T011 在 `backend/src/main/java/com/muqiu/managentcenter/system/security/TokenAuthenticationFilter.java`、`backend/src/main/java/com/muqiu/managentcenter/system/config/SecurityConfiguration.java` 统一认证/权限入口错误结构、HTTP与traceId安全日志；在 `backend/src/main/java/com/muqiu/managentcenter/system/controller/OperationLogController.java` 将操作筛选改公共枚举验证以接受8；在 `frontend/src/api/http.ts` 及 `frontend/src/api/finance.ts` 消费统一响应/显式请求，移除重复Page和宽泛Record，保留会话失效逻辑与CSV响应例外。
- [x] T012 在 `backend/src/test/java/com/muqiu/managentcenter/common/PublicContractIntegrationTest.java` 与 `frontend/src/api/http.spec.ts` 验证HTTP/数字码/错误shape及分页/批量/异步语义，拒绝JSON“READY”“0”、0.5、99，允许query/multipart合法十进制整数词法；覆盖40903兼容、字段缺省/null/替换及未知字段，不将顶层0当作逐项成功。

### 加密、迁移与通道

- [ ] T013 [P] 在 `backend/src/main/java/com/muqiu/managentcenter/common/privacy/` 实现AES-256-GCM envelope、随机nonce、keyVersion与实体/账本/字段AAD，独立AEAD/HMAC用途密钥经外部KMS工作负载身份供应；配置仅含非秘密引用，无密钥则拒绝读写，统一服务端不可逆脱敏，不新增全值接口。
- [ ] T014 [P] 在 `backend/src/main/java/com/muqiu/managentcenter/system/security/SecureChannelFilter.java`、`deploy/nginx/https.conf.example`、`compose.yml` 与 `deploy/README.md` 实施所有敏感API的TLS失败关闭、可信代理边界及本地受信证书接线，跨主机内部链路加密；不安全POST不靠重定向补救、不接受伪造转发头，不存证书私钥。
- [x] T015 在 `specs/001-bill-import-ui/privacy-field-inventory.md` 盘点sys联系方式/姓名、finance商户/备注/账户自由文本及日志IP/UA/摘要等隐私读写链路；为每字段明确加密、脱敏、编辑、查询及导出/备份策略，不只保护新增import表。
- [x] T016 在 `backend/src/main/resources/db/migration/V4__privacy_envelopes.sql` 与 `backend/src/main/java/com/muqiu/managentcenter/common/privacy/PrivacyBackfillService.java` 新增密文结构及受控幂等回填，按T015清单验证数量/可解密性、保留业务含义；“Flyway文件不能包含密钥或生产数据”，回填失败阻止切读写，禁止改历史迁移或直接执行生产回填。
- [ ] T017 在 `backend/src/main/java/com/muqiu/managentcenter/system/repository/`、`backend/src/main/java/com/muqiu/managentcenter/system/service/`、`backend/src/main/java/com/muqiu/managentcenter/finance/repository/`、`backend/src/main/java/com/muqiu/managentcenter/finance/service/` 与对应DTO/VO切换隐私密文读写、默认masked响应及“缺省保留/null清除/新值替换”，不回传备注原文、不接受masked回写；同字段跨接口统一脱敏，查询期内不保存明文索引。
- [x] T018 在 `backend/src/main/java/com/muqiu/managentcenter/finance/controller/FinanceTransactionController.java`、`backend/src/main/java/com/muqiu/managentcenter/system/controller/` 与 `frontend/src/api/` 将敏感检索迁至显式POST查询体，服务端受限集合解密匹配后准确计数分页；旧GET敏感keyword拒绝且有迁移说明，预算历史默认20、需要12由前端显式传，不用分页后过滤伪造完整查询。
- [ ] T019 【发布阶段D，不属于Phase 2阻断；在A/B/C与门禁演练通过后的独立发布执行】在 `backend/src/main/resources/db/migration/` 的后续独立清列版本（版本号实施时确定，不得与扩展迁移同次启动）与 `deploy/privacy-migration.md` 编写已核验回填后的明文清除及回退/备份隔离重加密或销毁流程，清理日志缓存消息导出旁路；首句破坏性DDL前校验T080的gate，以专用测试库演练，不能仅新增密文列即标完成。
- [ ] T020 在 `backend/src/test/java/com/muqiu/managentcenter/common/PrivacyBoundaryIntegrationTest.java` 与 `backend/src/test/java/com/muqiu/managentcenter/system/SecureChannelIntegrationTest.java` 验证密文DB、默认脱敏、masked禁写、KMS断开/篡改拒绝、日志无原文、HTTP/证书/伪造头拒绝及跨用户隔离；使用合成标记，禁打印数据库隐私值。

### 共用财务前置

- [x] T021 在 `backend/src/test/java/com/muqiu/managentcenter/finance/FinancePostingIntegrationTest.java` 建立真实MySQL规则与事务失败测试：金额“>0、<=999999.99、最多2小数”、CNY、时间不晚于当前且不早于账户基准、退款到账基准/原支出时间/累计上限、修改减额、恢复与负余额允许，流水异常必须整笔回滚。
- [x] T022 在 `backend/src/main/java/com/muqiu/managentcenter/finance/service/FinancePostingService.java`、`backend/src/main/java/com/muqiu/managentcenter/finance/service/FinanceTransactionService.java` 与账户/分类/回收站写路径统一PostingCommand及锁序“账本→item/来源→账户/分类/交易各ID升序”；锁后重读、退款各路径共校验、转账两流水、来源显式传入，手工API/统计口径不变，requestId加内容摘要冲突校验。
- [x] T023 在 `backend/src/test/java/com/muqiu/managentcenter/finance/FinancePostingConcurrencyTest.java` 运行退款并发、原支出改额/退款改关联/删除恢复竞争及账户基准变更测试，校验余额/预算/报告一致；事务冲突有限重试仅针对未提交项，记录失败证据，不用金额浮点近似比较。
- [x] T089 在 `backend/src/main/resources/db/migration/` 新增迁移ALTER既有`chk_finance_transaction_source`为允许0/1/2（V2原约束只允许0），在 `backend/src/test/java/com/muqiu/managentcenter/common/SchemaIntegrationTest.java` 验证迁移前source=1/2被拒、迁移后成功、source=0手工不受影响、回滚/重复执行安全，并在 `specs/001-bill-import-ui/quickstart.md` 记录约束验证结果；禁止只扩展枚举而不改既有数据库约束。

- [ ] T080 在 `backend/src/main/resources/db/migration/` 与 `backend/src/main/java/com/muqiu/managentcenter/common/privacy/PrivacyMigrationGate.java` 实现分阶段发布：A只加密文结构与gate存储；B暂停写入回填并核对行数/空值/可解密；C切换密文读写与脱敏；D单独后续版本清列。清列SQL在任何破坏性语句前检查gate=准许清理、expected_rows=verified_rows且无待回填，否则SIGNAL失败；gate只能由维护流程推进，应用账号无权推进。禁止扩展与清列同一次启动。
- [ ] T081 在 `backend/src/test/java/com/muqiu/managentcenter/common/PrivacyMigrationGateTest.java` 与 `deploy/privacy-migration.md` 验证未回填/行数不一致/状态不足时清列失败且数据不变、回填中断可重跑、切换失败回退不开放明文、新安装0行核验、清列后仅加密备份可恢复；以专用库演练并记录真实结果。

**Checkpoint**: 阻断集合（Phase 2除T019外的任务）通过，尤其真实TLS/KMS、A/B/C迁移与gate演练、
source约束迁移；T019属后续发布阶段D，不阻断US1，但其在发布前必须完成。环境不足须记录阻断，不用明文替代。

## Phase 3: User Story 1 — 解析账单并预览（Priority: P1，首个可演示增量）

**Goal**: 两平台文件转换为可追踪、安全的待确认记录，不改变账本。
**Independent Test**: 两平台合成代表样例逐行核对时间/金额/方向与数量；损坏/超限拒绝，取消后原交易和余额不变。

### Tests for User Story 1

- [x] T024 [P] [US1] 在 `backend/src/test/java/com/muqiu/managentcenter/finance/importer/WechatParserTest.java` 与 `backend/src/test/java/com/muqiu/managentcenter/finance/importer/AlipayParserTest.java` 按T002/T003建立格式测试，覆盖日期数值类型、严格编码、多行CSV、尾Tab/空列/长编号、表头移动、状态组合、未知/关闭/失败/退款，断言不静默吞行或自动合单。
- [x] T025 [P] [US1] 在 `backend/src/test/java/com/muqiu/managentcenter/finance/importer/ImportPreviewContractTest.java` 建立上传/批次详情/分页items契约、跨本404、无权拒绝、未知字段/整数枚举及“单文件20MiB、10,000行、256列、单元格8,192字符、XLSX展开128MiB/最小压缩比0.01”边界测试。

### Implementation for User Story 1

- [x] T026 [US1] 在 `backend/src/main/resources/db/migration/V6__finance_import_schema.sql` 建立batch/item/operation/source_registry共享表（本迁移只管导入表；既有finance_transaction.source约束扩展见T089），并落实模型字段：batch“format_version VARCHAR(64) nullable”“file_digest BINARY(32)”“state TINYINT UNSIGNED CHECK 0..8”“计数 INT >=0”“version BIGINT >=0”“error_code INT nullable”“草稿expires=创建+24h”；operation含“version BIGINT >=0”“stop_requested BOOLEAN NOT NULL DEFAULT false”；配置所有时间UTC DATETIME(3)、账本FK及索引，不用文件摘要唯一阻止合法重传。
- [x] T027 [US1] 在同一 `backend/src/main/resources/db/migration/V6__finance_import_schema.sql` 完成item“UNIQUE(batch_id,row_no)”“row_no INT>0”、同账本复合引用、“source_event_kind CHECK 0..3”“source_fingerprint BINARY(32) nullable”“proposed_type可空且非空CHECK 0..4”“source_status非空CHECK 0..6”“validation_state CHECK 0..3”“decision CHECK 0..2”“processing_state CHECK 0..4”、selected BOOLEAN、隐私AEAD可空、error_field VARCHAR(64) nullable、result交易FK SET NULL；ID/version/时间及所有nullable按模型逐列核对。
- [x] T028 [US1] 在同一 `backend/src/main/resources/db/migration/V6__finance_import_schema.sql` 完成registry“platform TINYINT 1..2”“state CHECK 0..2”、唯一“(book_id,platform,source_event_kind,fingerprint_version,external_id_hmac)”、交易及origin引用nullable SET NULL；operation“kind 0..1”“state 0..4”“request_id<=64”、唯一“(book_id,kind,request_id)”、确认集合密文/租约/时间；在 `backend/src/test/java/com/muqiu/managentcenter/common/SchemaIntegrationTest.java` 验证CHECK/FK/索引及Flyway重复执行，不用迁移假设现有新表。
- [x] T029 [P] [US1] 在 `backend/src/main/java/com/muqiu/managentcenter/finance/importer/NormalizedBillRow.java`、`BillReader.java`、`BillFormatAdapter.java` 和 `BillRowValidator.java` 实现读取/归一化/校验分离，来源编号文本上限128字符、金额精确BigDecimal、平台时间Asia/Shanghai转UTC；平台原状态转公共整数，源行与规则版本可追踪，未知安全Issue不含原文。
- [x] T030 [P] [US1] 在 `backend/src/main/java/com/muqiu/managentcenter/finance/importer/EncryptedUploadStore.java` 与上传配置实现受限加密临时流，阻止Servlet/代理明文缓冲盘、随机对象名、成功失败取消立即删除、孤儿最长24h；独立严格file<=20MiB及总multipart例如21MiB，拒多file/宏/外链/公式执行/ZIP伪装和展开炸弹。
- [x] T031 [US1] 在 `backend/src/main/java/com/muqiu/managentcenter/finance/importer/WechatXlsxAdapter.java` 按T002及参考分析实现POI event读取和列名定位、日期/金额类型处理、支付方式建议、收支/类型/状态组合；原支付全额退款不等于独立退款行，对外转账不自动当本人转账，手续费/未知中性项待核对不丢弃。
- [x] T032 [US1] 在 `backend/src/main/java/com/muqiu/managentcenter/finance/importer/AlipayCsvAdapter.java` 实现Commons CSV严格编码/引号/多行/头尾说明白名单，订单尾Tab与允许尾空列规范化，来源分类仅建议；不计收支/退款号关联只生成待确认关系，不计收入、关闭失败不自动入账，不按同秒同卡合单清ID。
- [x] T033 [US1] 在 `backend/src/main/java/com/muqiu/managentcenter/finance/repository/FinanceImportBatchRepository.java`、`FinanceImportItemRepository.java`、`FinanceImportOperationRepository.java` 实现当前账本过滤、逐列密文持久化、version及状态转换，计数互斥合计正确；未知计数对外null不伪造0，所有error_code INT公共码，原文件名不入库。
- [x] T034 [US1] 在 `backend/src/main/java/com/muqiu/managentcenter/finance/importer/ImportParseWorker.java` 与 `ImportExecutorConfiguration.java` 实现2并行/有界队列20、容量满42920、202受理、上传requestId 1..64幂等及同键异payload40920、租约/孤儿解析失败与原件清理；解析失败整批拒绝，不截断10,000行后的内容。解析中收到cancel_requested必须停止解析、立即删除原件并清除临时隐私后才转7，cancel接口在清理前只返回受理（state=1），重复cancel幂等返回当前状态。
- [x] T035 [US1] 在 `backend/src/main/java/com/muqiu/managentcenter/finance/controller/FinanceImportController.java`、`backend/src/main/java/com/muqiu/managentcenter/finance/dto/` 和 `backend/src/main/java/com/muqiu/managentcenter/finance/vo/` 实现上传、批次列表/详情、items分页及仅预览阶段取消、operation查询的显式DTO/VO；完整履行契约no-store、menu:finance、当前账本、公共响应/整数状态、默认page1/size20和安全Issue。
- [x] T036 [US1] 在 `backend/src/main/java/com/muqiu/managentcenter/finance/job/FinanceImportCleanupJob.java` 实现“清理周期<=1小时”“创建+24h不因编辑延期”、原件立即删除与异常残留上限、预览payload清除及到期读/确认41020同步拒绝；完成结果/来源必要摘要保留，不让定时器延迟延长访问权限。
- [x] T037 [US1] 在 `frontend/src/api/finance-import.ts`、`frontend/src/views/finance/ImportSection.vue`、`frontend/src/views/finance/ImportPreviewTable.vue` 实现单文件选择/上传/轮询/来源计数/异常过滤/50行分页只读预览/取消草稿；不存敏感localStorage，不伪造进度，不提供未实现的确认按钮，使用公共类型和整数label映射。
- [x] T038 [US1] 在 `frontend/src/views/finance/ImportSection.spec.ts` 与 `backend/src/test/java/com/muqiu/managentcenter/finance/importer/ImportPreviewIntegrationTest.java` 验证US1完整路径及解析期间/取消/失败/过期财务不变、成功失败删原件、默认输出无隐私、未知组合可定位；逐页合成样本计数一致并记录平台格式支持范围到 `specs/001-bill-import-ui/format-profiles.md`。

**Checkpoint**: 可独立演示解析/预览，尚非可入账MVP；US2前不得开放写交易入口。

## Phase 4: User Story 2 — 补全、关联与确认入账（Priority: P1）

**Goal**: 补全预览记录、关联已有手工记录、明确选集确认，保持所有财务口径。
**Independent Test**: 合成20条普通收支补全、排除、关联及确认后逐项核对交易/entries/余额/预算/报告；失败行无资金变化。

### Tests for User Story 2

- [x] T039 [P] [US2] 在 `backend/src/test/java/com/muqiu/managentcenter/finance/importer/ImportConfirmationContractTest.java` 建立PATCH/bulk-mapping/confirm/取消契约测试，覆盖“items 1..500项”、version、同批单活动任务、字段缺省/null/新值、商户128字/备注200字及type互斥字段，确认返回202而非全部成功。
- [x] T040 [P] [US2] 在 `backend/src/test/java/com/muqiu/managentcenter/finance/importer/ImportPostingIntegrationTest.java` 建立收支/转账/退款/调整/关联与流水失败回滚用例，验证当前账本、分类匹配、账户基准、退款上限、负余额允许和原支出失败导致退款待补；比较入账前后完整财务汇总。

### Implementation for User Story 2

- [x] T041 [US2] 在 `backend/src/main/java/com/muqiu/managentcenter/finance/service/ImportMappingService.java` 实现逐条修正与最多500项显式批量映射，所有引用本人且启用、乐观version及依类型清空字段；“merchant/remark明文长度128/200字”、金额>0<=999999.99/两小数、未来/基准时间、masked禁回写，源关闭失败仅可跳过；bulk按公共BatchResult表达部分冲突。
- [x] T042 [US2] 在 `backend/src/main/java/com/muqiu/managentcenter/finance/repository/FinanceSourceRegistryRepository.java` 与 `backend/src/main/java/com/muqiu/managentcenter/finance/service/ImportSourceService.java` 实现事件级HMAC来源登记、无稳定编号的安全候选、LINK目标版本与同账本校验；只追加来源不改金额/类型/账户或新增entry，同一稳定事件仅一个目标，事件/退款编号不混用，来源唯一冲突回滚后读赢家。
- [x] T043 [US2] 在 `backend/src/main/java/com/muqiu/managentcenter/finance/service/ImportPostingService.java` 通过独立Spring Bean/TransactionTemplate逐条事务，锁账本→item/来源→账户/分类/交易升序、锁后重新校验，原子写交易/entries/来源/item结果；无整批长事务，稳定派生本地requestId<=64，已成功项不重复，失败回滚后独立记录公共码。
- [x] T044 [US2] 在 `backend/src/main/java/com/muqiu/managentcenter/finance/importer/ImportConfirmWorker.java` 实现确认选集/versions冻结密文、原支出依赖拓扑无环、逐行最新账号权限校验、退款先支出后退款、取消停止未提交项、持久结果重算计数；执行截止为“创建后24小时与开始后15分钟较早值”，不开始无法安全完成的条目，过期不延长隐私保存。
- [x] T045 [US2] 在 `backend/src/main/java/com/muqiu/managentcenter/finance/controller/FinanceImportController.java` 接通PATCH/bulk/confirm及入账阶段取消，统一40902/40920/40921/41020及422待补语义；operation返回公共整数kind/state和结果Issue，confirm幂等payload不一致拒绝，查询成功不掩盖任务失败。
- [x] T046 [US2] 在 `frontend/src/views/finance/ImportItemDrawer.vue`、`frontend/src/views/finance/ImportMappingToolbar.vue`、`frontend/src/views/finance/ImportConfirmDialog.vue`、`frontend/src/api/finance-import.ts` 实现逐行/批量补充、IMPORT/LINK/SKIP、本人候选选择、调整方向输入、确认笔数金额、保存中防误关/重复提交/错误摘要；禁将脱敏值回写，不将第三方姓名或搜索放URL。
- [x] T047 [US2] 在 `frontend/src/views/finance/shared.ts`、`TransactionSection.vue`、`AccountSection.vue`、`BudgetSection.vue` 与 `FinanceView.vue` 接入一致输入规则、原手工补记、隐私保留/替换、写后相关分区失效刷新及旧响应防回盖；保留5交易类型/筛选/改删/回收站语义，不自动修改初始余额掩盖导入差异。
- [x] T048 [US2] 在 `frontend/src/views/finance/ImportConfirmation.spec.ts` 与 `backend/src/test/java/com/muqiu/managentcenter/finance/importer/ImportPostingIntegrationTest.java` 验证补全/排除/LINK/失败退款/转账/逐行事务及手工补记回归，检查账户余额/总资产/月退款/净支出/预算全部精确一致；取消未提交项不撤销已提交资金。

- [x] T082 [US2] 在 `backend/src/main/java/com/muqiu/managentcenter/finance/service/ImportPostingService.java`、`backend/src/main/java/com/muqiu/managentcenter/finance/service/ImportBatchStateService.java`、`backend/src/main/java/com/muqiu/managentcenter/finance/controller/FinanceImportController.java` 实现“操作完成≠批次完成”：确认结束按全批条目重算批次（有失败→部分成功；有待处理→待核对可继续；全部终态→完成并写completed_at），新增stop接收StopRequest.version并校验operation.version（递增，不匹配或已终态40902），只中止本operation未开始项且剩余项保持待处理，operation终态取2/3/4而不新增STOPPED枚举；cancel草稿才终止批次（解析中返回受理并在清理后转7；待核对/部分成功且无活动operation直接转7；入账中返回40921须先stop），两动作不得共用语义或按钮。
- [x] T083 [US2] 在 `backend/src/main/resources/db/migration/` 新增后续导入迁移版本（不改已执行迁移）与 `backend/src/main/java/com/muqiu/managentcenter/finance/service/ImportMappingService.java`、`backend/src/main/java/com/muqiu/managentcenter/finance/vo/ItemView.java` 增加adjustment_direction可空CHECK 0..1：type=4必填、其他类型必须null，PATCH/确认/回显/冻结恢复全程持久化，禁止由金额符号推断；Change type时按目标类型清空或补齐。
- [x] T084 [US2] 在 `backend/src/test/java/com/muqiu/managentcenter/finance/importer/ImportSegmentedConfirmTest.java` 与 `frontend/src/views/finance/ImportConfirmation.spec.ts` 验证501条两段确认、10,000条多段、首段全成功仍有剩余项时批次可继续、部分失败继续、stop当前确认后继续、cancel草稿后不可确认；并验证调整方向增加/减少/缺失/非法编码/改类型及确认任务重启恢复。

**Checkpoint**: US1+US2形成可入账功能增量；公开交付仍必须通过US3的重复/恢复安全门禁。

## Phase 5: User Story 3 — 去重、重试与结果追踪（Priority: P2，写入发布阻断）

**Goal**: 跨文件重复、并发、响应丢失与删除后重导均不新增重复交易，结果可解释可追踪。
**Independent Test**: 同文件/重叠文件/双击确认/响应丢失重试、软删及硬清理再导入，重复新增为0；相似真实不同交易不漏记。

### Tests for User Story 3

- [x] T049 [P] [US3] 在 `backend/src/test/java/com/muqiu/managentcenter/finance/importer/ImportDedupConcurrencyTest.java` 建立同item并发、不同批次同来源、LINK竞争、同键不同payload、撤权和租约恢复真实MySQL用例；同金额同时间不同编号必须保留，禁止仅abs金额/5分钟窗口自动丢行。
- [x] T050 [P] [US3] 在 `backend/src/test/java/com/muqiu/managentcenter/finance/importer/ImportSourceTombstoneTest.java` 建立软删/恢复/30天物理清理后来源登记测试与HMAC双版本回填去重测试；确保FK不阻断清理且换keyVersion不让同源重入账。

### Implementation for User Story 3

- [x] T051 [US3] 在 `backend/src/main/java/com/muqiu/managentcenter/finance/service/ImportDedupService.java` 完善跨文件来源确定重复与最多10项疑似候选、精确账户/币种/方向/事件核对及人工关联理由；文件摘要仅提示，未知编号不造自动唯一键，不复制参考项目同秒合单/绝对金额模糊自动删除。
- [x] T052 [US3] 在 `backend/src/main/java/com/muqiu/managentcenter/finance/service/FinanceTransactionService.java`、`backend/src/main/java/com/muqiu/managentcenter/finance/job/FinanceRecycleBinJob.java` 与 `FinanceSourceRegistryRepository.java` 接入来源0有效↔1软删→2墓碑、交易FK SET NULL及保留唯一指纹；不因软删或物理清除放开重导，也不让导入永久阻断原30天清理。
- [x] T053 [US3] 在 `backend/src/main/java/com/muqiu/managentcenter/finance/job/ImportRecoveryJob.java` 与 `backend/src/main/java/com/muqiu/managentcenter/finance/service/ImportRetryService.java` 实现租约超时/进程重启恢复、成功终态不重做、仅失败项有效期内重试、全局截止、有限死锁重试与计数重算；原件遗失解析任务安全失败，权限撤销停止未提交项。
- [x] T054 [US3] 在 `backend/src/main/java/com/muqiu/managentcenter/common/privacy/SourceFingerprintRotationService.java` 与 `deploy/privacy-migration.md` 实现独立HMAC用途、常规仅轮换AEAD、必要盲索引轮换的新旧双查和先回填别名再切换，跨版本保持事件唯一；维护作业只在专用库演练，不读取真实密钥入文档。
- [x] T055 [US3] 在 `frontend/src/views/finance/ImportBatchList.vue`、`ImportResultPanel.vue` 与 `ImportSection.vue` 接入历史批次、逐项成功/关联/跳过/失败、安全错误、查看本地交易、仅失败重试及operation恢复；HTTP200/顶层0不得误显示全部成功，失去权限清数据。
- [x] T056 [US3] 在 `backend/src/main/java/com/muqiu/managentcenter/system/audit/AuditCaptureFilter.java`、`AuditBodyAdvice.java` 与 `contracts/catalog/enums.json` 登记新增导入/确认/关联/取消的稳定操作编码并重生成消费者，记录本地ID/计数/公共错误码，不记录原件名/来源号/原行；既有审计失败语义不作为资金幂等依据。
- [x] T057 [US3] 在 `frontend/src/views/finance/ImportResultPanel.spec.ts` 与 `backend/src/test/java/com/muqiu/managentcenter/finance/importer/ImportRecoveryIntegrationTest.java` 跑完整重复/中断/部分失败/到期/删除重导回归，报告所有成功项资金只变一次，计数由持久结果恢复，默认输出及审计无隐私明文。

- [x] T085 [US3] 在 `backend/src/main/java/com/muqiu/managentcenter/finance/service/ImportReviewService.java`、`backend/src/main/java/com/muqiu/managentcenter/finance/controller/FinanceImportController.java` 与新增后续迁移版本实现疑似重复显式核对：独立端点接收item.version与受控candidateToken，原子写review_resolution=1、核对版本/操作者/时间/候选HMAC摘要并增version；编辑匹配字段或候选交易变化使核对失效，确认时锁后重算、不匹配返回40902；确定来源重复不可通过核对强制新增，活动确认期间禁止编辑核对。
- [x] T086 [US3] 在 `backend/src/main/java/com/muqiu/managentcenter/finance/controller/FinanceImportController.java`、`backend/src/main/java/com/muqiu/managentcenter/finance/vo/ItemResultView.java` 实现到期/取消后生命周期分流：预览/编辑/核对/确认/stop统一410，批次列表/详情/results/operation仍200；results只返回itemId、rowNo、processingState、数字issues、resultTransactionId，不含金额/商户/备注/来源编号；清除核对token与摘要、待确认映射及临时隐私。
- [x] T087 [US3] 在 `backend/src/test/java/com/muqiu/managentcenter/finance/importer/ImportReviewGateTest.java` 与 `backend/src/test/java/com/muqiu/managentcenter/finance/importer/ImportExpiryHistoryTest.java` 验证未核对直接confirm被拒绝、核对后改金额/时间/账户/类型需重核对、候选变化使token失效、同额同时间不同来源可保留、确定重复无法强制新增；并验证过期/取消后隐私字段读取为0、历史安全可查、txId可回源本人交易；解析中取消须在清理完成后转7且原件无残留，入账中取消返回40921。

**Checkpoint**: 去重、恢复与追踪闭环完成；即便优先级P2，此阶段仍是所有入账功能的发布前置。

## Phase 6: User Story 4 — 个人后台全站暗色重构（Priority: P2）

**Goal**: 个性暗色统一全站，不把系统定位为记账产品，不丢原功能与权限。
**Independent Test**: 不依赖导入实现即可回归登录/工作台/系统管理/原财务操作；导入接入后补验其三阶段，四类代表页面须用户审阅。

### Tests for User Story 4

- [x] T058 [P] [US4] 在 `frontend/src/styles.spec.ts`、`frontend/src/layouts/AdminLayout.spec.ts`、`frontend/src/components/PermissionTree.spec.ts` 建立根级主题、导航深层叶高亮、aria-controls、键盘焦点/抽屉、权限父子独立及样式护栏测试；不以测试替身证明真实Select/Pagination浏览器通过。
- [x] T059 [P] [US4] 在 `frontend/src/views/finance/FinanceViews.spec.ts` 建立7分区操作回归、URL section白名单/按需挂载、筛选与分页恢复、撤权清数据及请求竞态测试，冻结原5类型/预算/报告/回收站语义，不引入虚假财务指标。

### Implementation for User Story 4

- [ ] T060 [US4] 在 `specs/001-bill-import-ui/ui-preview.html`、`specs/001-bill-import-ui/design-system/managentcenter-nocturne/MASTER.md` 和 `specs/001-bill-import-ui/design-review.md` 完善登录/工作台/交易/预览四类代表页面并取得真实用户审阅记录；保留ManagentCenter多模块个人后台定位、个性暗色，不以“夜航账簿”包装全站；未答复则记录待审阅且禁止标视觉通过。
- [ ] T061 [US4] 在 `frontend/src/main.ts`、`frontend/src/styles.css` 与 `frontend/src/ui/theme.ts` 实施html.dark+Element Plus官方暗色变量及三层语义token，沿已审阅规范使用炭黑/暖白/强调色，正文16px辅助14px、默认控件尺寸；覆盖Teleport弹层与所有旧白底硬编码，保留样式护栏，不深改组件DOM。
- [ ] T062 [US4] 在 `frontend/src/layouts/AdminLayout.vue`、`components/SystemNavigation.vue`、`ui/navigation.ts` 与 `router/index.ts` 重构模块中立壳、授权菜单树递归高亮、折叠/移动抽屉/面包屑/退出与改密、skip-link/路由main聚焦，支持未来模块接入但不造未实现菜单或改变RBAC。
- [ ] T063 [US4] 在 `frontend/src/views/LoginView.vue` 与 `HomeView.vue` 重构登录及跨模块工作台构图，保留账号大小写/密码字节规则/管理器粘贴/失败清密码、真实按权计数与活动/身份/到期/快捷入口，禁止全站财务标语、假健康评分或假趋势。
- [ ] T064 [US4] 在 `frontend/src/views/UserView.vue` 与 `RoleView.vue` 统一列表/筛选/分页/详情/增改/启停/重置/删除/授权状态与移动“更多”，保留超管保护、独立写权限与version；隐私编辑使用保留/替换，不显示完整联系方式。
- [ ] T065 [US4] 在 `frontend/src/components/UserRoleDialog.vue`、`RolePermissionDialog.vue`、`PermissionTree.vue` 与 `ChangePasswordDialog.vue` 统一弹窗/保存反馈/错误焦点/防误关，保留父子check-strictly独立、完整显式ID集合可清空、改密成功退出与失败保登录。
- [ ] T066 [US4] 在 `frontend/src/views/OperationLogView.vue`、`LoginLogView.vue`、`ForbiddenView.vue` 与 `UnavailableView.vue` 完成暗色状态/详情/日期筛选与重试，保留UTC含开始不含结束、查询重置/分页、受限返回及不可用检查，公共异常安全提示不吐内部文本。
- [ ] T067 [US4] 在 `frontend/src/views/finance/FinanceView.vue`、`shared.ts` 与 `TransactionSection.vue` 完成section白名单深链/按需挂载/缓存失效及交易构图，保留筛选/5类型/entries详情/改删/负余额警告/手工入口，修复快速切换旧响应回盖及撤权清数据。
- [ ] T068 [US4] 在 `frontend/src/views/finance/AccountSection.vue`、`CategorySection.vue` 与 `BudgetSection.vue` 重构账户流水/调整、两级分类排序启停/引用保护、整月预算/历史/警告；窄屏不以超宽固定操作列挤满375px，保留所有操作及公共字段校验。
- [ ] T069 [US4] 在 `frontend/src/views/finance/DashboardSection.vue`、`ReportSection.vue` 与 `RecycleBinSection.vue` 重构真实总览/趋势分类账户年度表格及30天回收站，保留月份切换、退款统计、两类汇总CSV和恢复，不擅自增加银行/投资/多币种/明细导出。
- [x] T088 [US4] 在 `frontend/src/views/finance/` 的导入组件与 `frontend/src/views/finance/ImportSection.spec.ts` 增加“核对为不同交易”显式交互、停止当前确认与取消草稿的区分文案、逐段继续入口及过期后历史/结果只读视图；核对失效需可重新发起，禁止以勾选冒充核对，不用全null ItemView 展示历史。
- [ ] T070 [US4] 在 `frontend/src/views/finance/ImportSection.vue`、`frontend/src/views/finance/ImportPreviewTable.vue`、`frontend/src/views/finance/ImportItemDrawer.vue`、`frontend/src/views/finance/ImportBatchList.vue`、`frontend/src/views/finance/ImportResultPanel.vue` 按审阅规范整合上传/预览补充/结果历史，统一整数状态label、单一live区域播报完整语义、错误摘要/字段链接、禁重复提交及到期反馈；不改变US1—US3资金与隐私规则。
- [ ] T071 [US4] 在 `specs/001-bill-import-ui/ui-validation.md` 对计划全部页面/弹层逐项执行375/768/1440px真实浏览器、键盘Tab/Enter/Escape/焦点限制归还、reduced-motion及状态验证；正文/辅助文字>=4.5:1、必要边界焦点>=3:1、移动主要命中区44 CSS px，表格独立滚动且操作可达；记录截图仅用合成数据。
- [ ] T072 [US4] 在 `design-system/managent-center/MASTER.md` 经审阅后同步全站个人后台暗色规范，并运行原11项测试文件及新增finance/import测试、typecheck/build，结果写 `specs/001-bill-import-ui/ui-validation.md`；区分组件/构建/浏览器/用户审阅，不删除旧功能以凑通过。

**Checkpoint**: 计划操作矩阵保留率100%，四代表页用户审阅和全站浏览器门禁通过；不是“只改背景色”。

## Phase 7: Polish & Cross-Cutting Concerns

**Purpose**: 汇总所有故事的财务、安全、性能与真实使用证据，阻断未经验证的发布。

- [x] T073 在 `backend/src/test/java/com/muqiu/managentcenter/finance/ImportAcceptanceIntegrationTest.java` 执行两平台全流程、退款/转账/调整/已有手工关联/删除恢复/双用户隔离/撤权/未知字段与全部财务汇总核对，将结果写 `specs/001-bill-import-ui/acceptance-report.md`；受支持时间金额方向准确率100%，失败跳过资金变化0，重复新增0。
- [x] T074 在 `tools/benchmark_bill_import.py` 和 `specs/001-bill-import-ui/performance-report.md` 用合成1000/10,000行及20MiB边界压测，4vCPU/8GiB/同区DB/2并行、网络>=100Mbps、5轮从用户提交含上传排队到可用预览，目标30/120秒，不剔除不利耗时，超限整批拒绝不截断。
- [ ] T075 在 `specs/001-bill-import-ui/usability-report.md` 组织至少5名代表用户，至少4名无指导5分钟内完成20条普通收支预览/补充/确认，记录失败原因与四代表页面审阅；无真实参与者则标未执行，不用代理模拟评价冒充用户。
- [ ] T076 在 `specs/001-bill-import-ui/security-validation.md` 执行KMS断开、密文篡改、原件/24h清理/备份日志/代理缓冲盘/客户端存储检查、跨用户与TLS伪造头、公共枚举/异常/分页批量语义及40903兼容发布演练；所有适用宪章项有证据，缺项不得标合规通过。
- [x] T077 在 `README.md`、`deploy/README.md`、`specs/001-bill-import-ui/quickstart.md`、`specs/001-bill-import-ui/contracts/` 与 `specs/001-bill-import-ui/implementation-record.md` 同步真实支持格式、公共契约生成/迁移、HTTPS/KMS要求、许可致谢及验证结果；移除本机HTTP豁免冲突，不发布私人路径/账单或密钥；只列实际完成内容与明确未执行项，不自动部署或提交代码。

## Dependencies & Execution Order

### Phase Dependencies

```text
T001 → (T002 || T003) → T004/T005 → Phase2
公共库: T006 → T007 → T008/T009 → T010 → T011 → T012
安全:   (T013 || T014) + T015 → T016 → T017 → T018 → T080 → T081 → T020；T019属发布阶段D，另行执行
财务:   T021 → T022 → T023；T089(既有交易source约束)须在T043前完成
范围:   T078 → T079（须在T002/T003/T074前定稿20MiB与格式范围）
上述三线全部完成 → US1 → US2 → US3 → 最终验收
                         ↘ US4(可并行原有页面；导入界面等US3完成)
```

T008依赖T007，T013/T014仅在公共契约冻结后开始；T021可在公共库完成后与隐私实现并行，T022与T017修改同一finance服务时串行。
T003按既有规格和参考结构独立造样，T002最终规则变化须回对；T004在样例与格式范围冻结后锁依赖。
公共库生成器/清单/迁移按单一所有者串行，禁止多代理并发修改同一生成产物或SQL。

### User Story Dependencies

- **US1**：依赖完整Phase2；测试T024/T025可并行，迁移T026→T027→T028必须串行；T029/T030可并行；适配器T031/T032在统一接口冻结后可分人；T033→T034→T035→T036→T037→T038集成。
- **US2**：依赖US1；T039/T040可并行；T089→T041→T083→T082→T042→T043→T044→T045→T046→T047→T048→T084。T042已包含最小精确来源去重，不能等US3才加唯一约束；T082状态重算与T083方向字段须在确认联调前完成。
- **US3**：依赖US2；T049/T050可并行；T085→T051→T052→T053→T054→T055→T056→T057→T086→T087。T086的stop版本冲突与T087一并覆盖40902。前置安全必需：US2不得在US3未验收时对真实数据宣布可发布。
- **US4**：基础完成后可先做T058/T059和T060审阅；T061/T062主题与壳完成后，T063—T066可分文件并行，T067—T069需与US2/US3共享finance文件串行；T070/T088依赖US1—US3集成。T071/T072必须覆盖全站和真实组件。
- **Final**：T073—T077依赖全部用户故事完成；性能、用户研究、安全验证可在独立环境并行，但共用接受报告按单一作者整合。

### Within Each User Story

测试先建并确认失败原因，再模型/服务/端点/UI集成；验收通过后才勾选任务。
若需改变金额/退款/状态含义或扩大支持范围，先更新授权的规格/设计，不在实现中猜测。
真实样本只用于受控本地结构核验；合成fixtures不得包含任何真实行、局部改名行或用户交易日期金额组合。

### Parallel Opportunities and Examples

- **US1**：T024写两个parser测试、T025写HTTP预览契约测试；依赖接口冻结后T031微信适配与T032支付宝适配写不同文件，Lead统一检查归一化结果。
- **US2**：T039请求契约与T040财务事务测试可并行；后端T041—T045期间可在契约已冻结后制作T046组件分支，但提交集成前等待真实端点，禁止以mock完成冒充联调通过。
- **US3**：T049并发测试与T050墓碑/轮换测试可并行；T055前端结果组件可在后端恢复工作进行时按契约开发，接入T057前必须实际联调。
- **US4**：T058壳/样式与T059财务分区测试可并行；主题/壳完成后T063登录工作台、T064用户角色、T065弹窗、T066日志错误页按文件分工并行。T063等与其对应测试修改者协商所有权。

## Implementation Strategy

### MVP First

1. 完成Setup和Foundation，安全/公共契约不因MVP省略。
2. US1形成**仅解析预览演示**，无资金写入，可独立验收，不称完整记账导入。
3. US1+US2形成可入账闭环；面向真实使用前必须补齐US3去重/恢复门禁。
4. 全站重构US4可并行推进，但四代表页必须用户实际审阅，不能自动视为批准当前候选色值。
5. 本次用户请求为任务生成，以上实施均未开始；下一步使用 `/speckit-analyze` 或 `/speckit-implement`。

### Incremental Delivery

公共契约/安全 → 解析预览 → 补充入账 → 防重复与追踪 → 全站视觉与回归 → 全部发布门禁。
每个增量保留原手工记账和后台权限。未来模块兼容壳与公共契约，但不预做银行/LLM/投资/多币种或Beancount账本。

## Requirement Coverage

| 需求 | 主要任务 |
| --- | --- |
| FR-001—FR-003、FR-022 | T002—T004、T024—T038、T074、T078、T079 |
| FR-004—FR-007 | T021—T023、T089、T039—T048 |
| FR-008—FR-010 | T042—T057 |
| FR-011 | T022—T023、T047—T048、T052、T067—T069 |
| FR-012 | T011—T012、T020、T025、T035、T044、T049、T073 |
| FR-013—FR-016 | T001、T058—T072、T075 |
| FR-017—FR-019 | T013—T020、T030、T036、T076 |
| FR-020 | T009—T012、T024—T025、T039—T048 |
| FR-021 | T030、T036、T044、T053、T076 |
| FR-023—FR-025 | T006—T012、T026—T028、T056、T076 |
| FR-026 | T082、T084、T088 |
| FR-027 | T085、T087、T088 |
| FR-028 | T036、T086、T088 |
| FR-029 | T016、T019、T080、T081、T076 |
| SC-001/SC-004/SC-007/SC-009 | T012、T020、T023、T038、T048、T057、T073、T076 |
| SC-002/SC-003/SC-005/SC-006/SC-008 | T049—T057、T060、T071—T075 |
| SC-010 | T082、T084、T073 |
| SC-011 | T085、T087 |
| SC-012 | T080、T081、T086、T076 |

## Notes

- 所有任务初始未完成；文档勾选是实现证据，不是计划审批。
- KMS/证书及真实参与者不足不能用硬编码秘密、明文通道或虚构用户评价替代。
- 默认只借鉴参考设计；若未来复制上游代码先核对许可并保留声明，bean-sieve仅README/元数据声明MIT尚需补核许可全文。
- 本清单不启动构建、数据库变更、文件导入、部署或代码提交。外部原件始终保持不变。



