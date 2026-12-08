# Phase 1 Data Model

依据：[规格](<spec.md>)、[研究](<research.md>)。下列是设计，不是已执行DDL。
金额 DECIMAL(18,2)，业务上限999,999.99；ID以十进制字符串对外，时间UTC DATETIME(3)，
账单无偏移时间按账本 Asia/Shanghai 解析后转UTC；不擅自移动到今天或账户基准之后。
修订依据宪章1.1.0；所有状态、类型、决策字段使用整型，编码唯一来源为
[公共枚举与异常契约](<contracts/common-contracts.md>)。本文英文状态名只是助记，不是字符串存储值。
所有error_code为公共异常库INT，field为安全字段标识字符串，不得把符号码存入error_code。

## 1. 现有实体与变更边界

保留 finance_book/account/category/transaction/transaction_entry/budget 及其关联。
交易type编码保持0收入/1支出/2转账/3退款/4调整；source扩展0 MANUAL、1 WECHAT、2 ALIPAY。
既有finance_transaction的`chk_finance_transaction_source CHECK (source IN (0))`必须通过新增Flyway
ALTER扩展为允许0/1/2；该ALTER与导入表迁移分开说明，不得只建导入表而漏改既有约束，
否则source=1/2的入账会在数据库层失败。不改V1—V3历史迁移文件。
导入通过共用入账命令同时写交易与流水，余额仍由初始余额和有效流水聚合，不新建余额缓存。
账户/分类/预算的原业务字段语义与version不变。

## 2. finance_import_batch

| 字段 | 类型/约束 | 说明 |
| --- | --- | --- |
| id / book_id | BIGINT UNSIGNED / FK | 当前账号账本派生，不接受客户端owner |
| platform | TINYINT 1/2 | WECHAT / ALIPAY |
| format_version | VARCHAR(64) nullable | 仅已验证适配器可用 |
| file_digest | BINARY(32) | HMAC文件内容，只作重传提示，不以文件名判重 |
| state | TINYINT UNSIGNED CHECK 0..8 | ImportBatchState：0上传/1解析/2预览/3入账/4完成/5部分成功/6失败/7取消/8过期 |
| total_count / ready_count / needs_input_count / duplicate_count / invalid_count | INT >=0 | 互斥预览分类，合计=total |
| created_count / linked_count / skipped_count / failed_count | INT >=0 | 处理结果；以items为权威可重算 |
| version | BIGINT >=0 | 乐观锁 |
| lease_owner / lease_until | 内部安全任务标识/UTC | 执行器租约，不输出主机信息 |
| cancel_requested | BOOLEAN NOT NULL DEFAULT false | 解析中请求取消，清理后转取消态；不用于停止确认 |
| created_at / updated_at / expires_at / completed_at | UTC | 草稿expires=创建+24h，不因编辑无限延期 |
| error_code | INT nullable | 公共异常数字码，无错误为null，不写文件原文 |

索引(book_id,created_at,id)、(state,lease_until)、(expires_at,state)；UNIQUE(id,book_id)供复合引用。
数据库计数初值0仅为内部值，解析未完成时API对尚未知的计数输出null；预览终态后才输出完整已确认计数。
原件对象标识只在加密临时对象登记中保存；无原始文件名字段。
上传requestId及内容摘要在独立操作登记中幂等，不能把file_digest设唯一而禁止合法重新核对。

## 3. finance_import_item

| 字段 | 类型/约束 | 说明 |
| --- | --- | --- |
| id / book_id / batch_id / row_no | BIGINT / INT>0 | UNIQUE(batch_id,row_no)，批次复合外键确保同账本 |
| source_event_kind | TINYINT UNSIGNED CHECK 0..3 | SourceEventKind：0未知/1支付/2退款/3转账，不以原支付号合并分次退款 |
| source_id_cipher / payload_cipher | AEAD envelope binary nullable | 来源编号与对手方、原备注等隐私，仅密文 |
| source_fingerprint | BINARY(32) nullable | 稳定来源事件HMAC；缺编号为null |
| amount / occurred_at / proposed_type / source_status | DECIMAL / UTC / TINYINT 0..4 / TINYINT 0..6 | source_status用SourceTransactionStatus；未知为0，仅适配器可产出；无法解析进入待补或无效 |
| validation_state | TINYINT UNSIGNED CHECK 0..3 | 0可处理/1待补/2已处理/3无效 |
| decision | TINYINT UNSIGNED CHECK 0..2 | 0新入账/1关联/2跳过；不自动提交 |
| selected | BOOLEAN | 默认仅建议，不代表确认授权 |
| adjustment_direction | TINYINT nullable CHECK 0..1 | proposed_type=4时必填0增加/1减少，其他类型必须null，ItemView回显 |
| review_resolution | TINYINT NOT NULL CHECK 0..1 | DuplicateReviewResolution：0未核对/1核对为不同交易；只能经独立核对动作更新 |
| reviewed_item_version / reviewed_by / reviewed_at | BIGINT nullable / 当前用户ID nullable / UTC nullable | 绑定核对成功后的条目version及操作者；未核对时全null |
| reviewed_candidate_digest | BINARY(32) nullable | 服务端HMAC候选ID/version、匹配规则及范围内交易修订版本，不含明文；提交前重算 |
| category_id / from_account_id / to_account_id / original_transaction_id | 可空ID | 所有引用同本；仅适用字段允许非空 |
| original_item_id | 可空ID | 同批原支出依赖；与original_transaction_id互斥 |
| target_transaction_id / target_version | 可空ID/version | LINK手工记录校验依据 |
| merchant_cipher / remark_cipher | 可空AEAD | 用户补充同样加密，长度对解密明文校验128/200字 |
| processing_state | TINYINT UNSIGNED CHECK 0..4 | 0待处理/1已入账/2已关联/3已跳过/4失败 |
| result_transaction_id | 可空ID | 交易硬清除后置空，不阻断回收站 |
| error_code / error_field | INT nullable / VARCHAR(64)安全字段标识nullable | 公共异常数字码；field不是业务状态，不存原行文本错误 |
| version / expires_at / created_at / updated_at | version/UTC | 逐条并发与清理 |

索引(batch_id,validation_state,id)、(book_id,batch_id,processing_state,id)。
INVALID原交易字段不可自动“修复”为收入；源关闭/失败只能SKIP。
到期后清payload/预览映射，仅保留安全行号、结果和来源关联必要摘要；批次保留结果计数。
提交中的批次租约受控，expires前冻结开始，执行截止为创建后24小时与开始后15分钟的较早值；
到截止点中断未提交条目、清除预览隐私，已提交结果保留。不得因COMMITTING延长24小时期限。
临近截止无法安全完成的条目不开始事务，新确认请求在expires之后拒绝。
proposed_type可空且非空时CHECK 0..4；source_status非空CHECK 0..6，其他状态均非空。
selected为布尔选择标志，不因状态整型原则而改成字符串或万能状态。
新表直接采用整数；如部署中发现旧字符串数据，按公共契约迁移映射逐项核对后切换，不允许隐式转换。

## 4. finance_source_registry

| 字段 | 类型/约束 | 说明 |
| --- | --- | --- |
| id / book_id / platform / source_event_kind | ID / ID / TINYINT 1..2 / TINYINT 0..3 | 事件级来源，公共枚举定义 |
| fingerprint_version / external_id_hmac | 版本/BINARY(32) | 唯一(book_id,platform,source_event_kind,fingerprint_version,external_id_hmac) |
| external_id_cipher | AEAD envelope | 必需来源编号密文，不存对手方全文 |
| transaction_id | nullable FK SET NULL | 关联正式交易；同账本由服务校验 |
| origin_batch_id / origin_item_id | nullable FK SET NULL | 安全来源追踪 |
| state | TINYINT UNSIGNED CHECK 0..2 | SourceRegistryState：0有效/1软删/2墓碑，不自动删除来源登记 |
| created_at / updated_at | UTC | 关联留痕 |

一个交易允许多个已人工核对的来源事件（例如两个平台的同一转账），一个稳定来源事件只能关联一个交易。
HMAC密钥独立于加密密钥；常规轮换只轮换AEAD/包裹密钥，不随意换盲索引键导致重复绕过。
盲索引键确需轮换时使用新旧版本双查，先回填新指纹别名表并保持旧唯一登记，切换后仍跨版本查重；
不得仅因version不同而把相同事件视为新交易。相关回填纳入专门维护作业与并发测试。
软删同步标记，恢复回ACTIVE，硬清理设TOMBSTONE并保留唯一指纹；无需保留已删除交易隐私全文。

## 5. finance_import_operation

字段id、book_id、batch_id nullable、kind(TINYINT 0上传/1确认)、request_id(<=64)、
payload_digest(HMAC)、state(TINYINT 0排队/1执行/2成功/3部分成功/4失败)、
version(BIGINT >=0，每次stop等状态变更递增，供StopRequest与并发校验)、
selected_item_versions_cipher（确认集合，仅内部密文）、stop_requested BOOLEAN NOT NULL DEFAULT false、
lease_until、created_at、updated_at；stop只作用于当前operation不改变其他未选条目。
唯一(book_id,kind,request_id)。同键不同payload=409；同键同payload返回相同operation。
确认集合上限500项/请求，同批最多一个运行确认任务；10,000行分段处理，可停止未开始部分。
终态operation保留安全摘要，冻结选择集合等密文24h内清理；结果从items及来源登记核对。

## 6. 状态转换与事务

批次整数状态：0上传→1解析→2待核对；2或5可确认转3入账。每个操作结束后按全批条目重算：
- 有processing_state=4失败项：批次5部分成功（亦包含本次全失败但可修复的情况）。
- 无失败但有0待处理项（包括未选、未补全）：批次2待核对，允许继续确认下一段。
- 全部条目为1入账/2关联/3跳过：批次4完成，completed_at才写入。确定重复需明确关联或跳过后才终结。
格式/容量不可恢复失败→6失败；主动放弃整个草稿→7取消；未完成草稿到期→8过期。
仅2/5且无活动operation可取消整个批次，保留已提交结果，不再恢复此批次。
停止当前确认不是取消整个草稿：stop请求校验operation.version并写stop_requested=true、
version+1，不新增STOPPED枚举；operation终态仍按本次结果取2（停止时恰好全部完成）
或3（有未开始项未处理），零项完成且终止取4。剩余未开始条目仍为0，批次按规则回2或5；
已提交资金不撤销。旧version或已终止operation返回40902。
解析期间cancel只设批次cancel_requested BOOLEAN并返回受理（state仍1），worker停止、立即删原件并清临时隐私后转7；
不能假装仍可继续解析，也不能在清理前声称已取消。
待核对/部分成功且无活动operation时cancel直接转7并同步清预览；
入账进行中cancel返回40921，必须先stop再cancel，避免把“停止当前确认”与“放弃草稿”混为一谈。
重复cancel幂等返回当前状态，已转7后不得再接受预览或确认。
条目processing_state：0→1/2/3/4；4修复后可再确认，1/2/3为终态不可重做；未选项不自动变SKIPPED。
operation：0→1→2成功/3部分成功/4失败；2仅表示本次显式选集全处理成功，
有中止未处理且未全失败时为3，零项完成且终止/失败为4，counts.unprocessed必须准确。
来源：0有效↔1软删→2墓碑。状态合法转换由服务校验，CHECK拒绝范围外码。
原件丢失的孤儿1解析转6失败；孤儿3入账按租约恢复，仅处理本次冻结选集中非终态项。

疑似重复核对：无稳定来源且存在候选时，默认decision=0或selected=true不能代替核对。
核对动作携带item.version与服务端签发的candidateToken；token是受控无隐私摘要，
绑定账本/item/version/候选集合与交易修订/规则版本，有效期不超过草稿expires。
核对成功原子增加item.version并绑定新version、候选摘要、当前用户及时间，review_resolution=1。
编辑金额/时间/账户/类型等匹配相关字段或候选范围交易变化使核对失效；
确认时锁账本后重算摘要，不匹配返回40902并要求重核对。确定来源重复永远不能用核对动作强制新增。
本地字段编辑及核对操作在活动确认时拒绝40921；不允许worker读取已改变的冻结版本。
核对记录只存本地ID和HMAC摘要，24h后清除，不保留隐私原文。

每条事务：锁账本 → item/来源登记 → 账户/分类/交易（各ID升序） → 当前读重新验证 →
争取来源唯一键 → 共用入账或LINK → 写来源和条目成功结果 → 一并提交。
所有原手工写路径、账户基准修改、退款/删除/恢复也须遵循相同锁序，避免跨路径死锁。
整批无外层事务；失败回滚后独立记录FAILED；计数最终从条目重算，不依赖重复累加。

退款需同时满足到账账户基准、原支出时间、累计金额上限；同批依赖采用拓扑顺序，禁止循环；
前置支出失败则退款保持待补。LINK仅加来源、不改财务字段且核对目标version。

## 7. 保护存量字段与迁移

新增密文列替代sys用户phone/email、finance merchant/remark/account remark；
全站自由输入的个人名称、IP/UA、审计摘要等先完成字段盘点，纳入同一加密/脱敏管道，
不能以“只有新导入需要加密”豁免。二进制envelope记录算法版本、keyVersion、nonce、ciphertext、tag；
AAD绑定实体类型、所属账本或用户、字段、schemaVersion。
迁移采用分阶段独立发布：A只新增密文结构及迁移控制表；B维护窗口暂停相关写入，KMS供钥回填并核对数量/空值/可解密性；
C切到仅密文读写及默认脱敏，回归并确认无旧明文消费者；D单独后续发布才包含清列迁移。
禁止将扩展与清列SQL同时装入首个启动制品；导入表迁移可在C后先行，清列版本必须高于此前全部迁移。
数据库控制表privacy_migration_gate记录migration_version、state TINYINT使用公共PrivacyMigrationState(0准备/1已回填/2已切换/3准许清理)、
expected_rows、verified_rows、verified_at及安全证据引用，不存个人数据/密钥。
D的SQL在任何DROP前检查state=3、expected_rows=verified_rows、无待回填记录；不满足用SIGNAL失败且不执行任何DDL，
MySQL DDL非事务回滚，故所有检查必须在第一条破坏性语句之前，禁止先删后查。
发布控制进一步核对旧消费者撤除及备份隔离/重加密或销毁证据，数据库gate只能由维护流程推进，应用账号无推进权限。
新安装空库也需明确完成0行核验，不能跳过gate。版本按实施时最大已用版本递增，不预占V5作为自动清列。
回退不重新开放明文写入；清列后恢复只用已验证加密备份和兼容应用版本。
Flyway不含密钥或生产数据；回填、KMS失败和清列门禁失败均阻止切换，生产动作需独立授权。

服务端默认返回masked展示字段；更新隐私字段采用“缺省保留/null清除/新值替换”，
禁止用masked字段更新。备注原文不输出给编辑页面，用户可保留或明确替换。
关键词在服务端受控解密匹配并准确计算分页，不持久化明文检索索引。

## 8. 审计与删除

新增上传结果、确认结果、关联、取消等安全事件，仅记actor、batch/item/local transaction ID、
数量和错误码，不记录来源编号、原件名、原行、merchant、备注或Token。
业务审计失败沿现有安全告警机制；来源登记和operation结果必须与业务事务原子，不能依赖可丢失日志判重。
清理作业周期<=1小时，TTL/加密对象生命周期必须保证24h内清除，不以轮询周期放宽硬上限。
expires后items预览/编辑/核对/confirm统一410；批次列表/详情、operation查询和独立results历史继续200，
不返回预览payload或masked原字段。历史仅保留itemId、rowNo、processingState、数字issue、resultTransactionId和计数；
交易内容通过独立本人交易接口查询，核对token/摘要/人员记录、待确认映射和临时隐私均清除。
取消整个草稿也立即禁止预览并清隐私，已有成功结果仍可查；历史与预览响应使用不同VO而非返回一串null。
