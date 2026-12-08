# 公共契约设计：枚举、异常与输入输出（宪章 v1.1.0）

本文件是本特性的公共契约设计基线，不表示公共库代码已建立。适用于个人后台所有模块，
业务按域登记，不能把财务枚举强加给系统管理或未来模块。
其他文档只能引用本文件编码，不另定义同义编码。大写名称仅为代码符号与文档助记，
状态入库/JSON/持久化任务必须为整型数值，不序列化为名称、数字字符串或枚举ordinal。

## 1. 公共枚举库及单一来源

实施时拟新增 `contracts/catalog/enums.json` 作为机器可读权威清单，按common/system/finance分域，
每项包含enumName、code、symbol、label、scope、deprecated；生成后端公共枚举包
`common/enums/{domain}`、前端 `src/shared/enums` 和文档字典。生成代码不得手改。
前后端可生成独立语言产物，含义只能来自同一清单；CI执行重生成无差异、编码唯一与契约快照检查。
现有Java业务枚举先导入清单，保持已发布编码，再迁移引用，不直接重排。
UI仅以code判断逻辑，label用于展示，不回传label；不把不同状态机合并为万能StatusEnum。

| 枚举 | 整型编码：符号（展示含义） |
| --- | --- |
| EnableStatus | 0 DISABLED（停用）；1 ENABLED（启用），复用既有状态 |
| TransactionType | 0 INCOME（收入）；1 EXPENSE（支出）；2 TRANSFER（转账）；3 REFUND（退款）；4 ADJUSTMENT（调整） |
| TransactionSource | 0 MANUAL（手工）；1 WECHAT（微信）；2 ALIPAY（支付宝） |
| ImportPlatform | 1 WECHAT（微信）；2 ALIPAY（支付宝），手工不是导入平台 |
| ImportBatchState | 0 UPLOADING；1 PARSING；2 PREVIEW；3 COMMITTING；4 COMPLETED；5 PARTIAL；6 FAILED；7 CANCELLED；8 EXPIRED |
| ImportValidationState | 0 READY（可处理）；1 NEEDS_INPUT（待补充）；2 DUPLICATE（已处理）；3 INVALID（无效） |
| ImportDecision | 0 IMPORT（新入账）；1 LINK（关联）；2 SKIP（跳过） |
| ImportProcessingState | 0 PENDING；1 CREATED；2 LINKED；3 SKIPPED；4 FAILED |
| SourceEventKind | 0 UNKNOWN；1 PAYMENT；2 REFUND；3 TRANSFER |
| SourceTransactionStatus | 0 UNKNOWN；1 SUCCEEDED；2 REFUNDED；3 CLOSED；4 FAILED；5 PENDING；6 PARTIALLY_REFUNDED |
| SourceRegistryState | 0 ACTIVE；1 SOFT_DELETED；2 TOMBSTONE |
| ImportOperationKind | 0 UPLOAD；1 CONFIRM |
| ImportOperationState | 0 QUEUED；1 RUNNING；2 SUCCEEDED；3 PARTIAL；4 FAILED |
| BatchItemOutcome | 0 SUCCEEDED（此次操作成功）；1 FAILED（此次操作失败）；2 UNPROCESSED（尚未处理） |
| DuplicateReviewResolution | 0 UNREVIEWED（未核对）；1 DISTINCT_CONFIRMED（核对为不同交易） |
| PrivacyMigrationState | 0 PREPARED（准备）；1 BACKFILLED（已回填）；2 SWITCHED（已切换）；3 CLEANUP_APPROVED（准许清理） |

现有分域枚举也必须完整纳入清单并保持编码：LogResult=0失败/1成功，PermissionType=0菜单/1页面/2操作，
TargetType=0用户/1角色，OperationType=0新增/1编辑/2状态变更/3删除/4本人改密/5重置密码/6分配角色/7分配权限/8导出；
AccountType=0现金/1银行卡/2电子钱包/3其他，CategoryType=0收入/1支出，EntryDirection=0流入/1流出，
AdjustmentDirection=0增加/1减少，BudgetScope=0总预算/1分类预算，BudgetStatus=0正常/1接近/2超出。
UserStatus与EnableStatus同为0停用/1启用，由公共定义生成兼容消费，不重定义。
LogResult成功1与响应code成功0是不同语义，严禁合并。日志OperationType已有EXPORT=8，
但查询控制器上限仍7，实施时必须同步为清单校验，覆盖8筛选测试，禁止只迁移枚举类。
每个新枚举须在机器清单补齐中文label；上述无括号符号的中文含义来自对应模型及界面场景，
例如UPLOADING=上传中、PARSING=解析中、PREVIEW=待核对、COMMITTING=入账中，
COMPLETED/SUCCEEDED=完成/成功、PARTIAL=部分成功、FAILED=失败、CANCELLED=已取消、EXPIRED=已过期。
UNKNOWN=未识别，不是接口收到任意值后自动回落的兜底：只有适配器对已验证格式中的未知源含义可以产出0，
客户端传入99、"READY"、"0"、0.5均拒绝。REFUNDED/PARTIALLY_REFUNDED不等于一条退款事件，
原支付已退款仍需保留原支付并根据独立退款行关联处理，不因该状态跳过原始支出。

`selected`仍为布尔选择标志，不是业务状态码；ID/version/金额保留字符串契约。
停止确认不新增操作状态：ImportOperationState仍为0..4，停止以operation.stop_requested布尔
与version乐观锁表达，终态按本次已处理结果取2/3/4；不得为“按钮文案”新增同义枚举值。
formatVersion、section路由名、字段名/错误field、源列标题是标识或展示文本，不属于状态字符串。
SourceEventKind与TransactionType不是同一概念，不按数值相同做隐式转换。

## 2. 请求与响应结构

复用现有ApiResponse/PageData并形成公共类型，禁止每个接口复制自己的变体：

```text
ApiResponse<T> = { code: integer, message: string, data: T | null }
PageRequest = { page: integer = 1, size: integer = 20 }  // page>=1，size1..100
PageData<T> = { items: T[], total: integer, page: integer, size: integer }
VersionedRequest = { version: decimal-string }
RequestIdentity = { requestId: string }  // 1..64字符，受控ASCII请求标识，不含个人信息
ErrorData = { traceId: string, issues: Issue[] }
Issue = { code: integer, message: string, field: string|null, rowNo: integer|null }
BatchResult<T> = { counts:{total,succeeded,failed,unprocessed}, items:BatchItemResult<T>[] }
BatchItemResult<T> = { itemId: decimal-string, outcome: integer(BatchItemOutcome),
                      code: integer, message: string, data: T|null, issues: Issue[] }
```

普通成功code=0，message="success"；单条成功data为业务VO，无内容成功data=null。
同步错误code为异常库整型，message来自安全模板，data=ErrorData；无明细则issues=[]，
同一异常只在顶层message表达一次，需要字段定位时再列issues。
HTTP状态必须匹配异常库，认证/权限错误不能返回200。未知异常HTTP500/code50000，
只返回通用提示和traceId，原异常仅在安全日志内部记录。
批量映射请求整体被合法接受可返回HTTP200/code0，必须在BatchResult逐条表示失败，
UI检查counts和outcome，不把顶层0解释为每项成功；整体失败则返回对应非2xx。
异步受理HTTP202/code0不是任务成功，后续OperationView.state为整型，失败原因使用Issue。

所有输入显式DTO/白名单，未知字段和错误类型拒绝；JSON中整数禁止字符串/浮点强制转换。
查询参数和multipart元字段本质为文本传输，只接受规范十进制整数词法（例如platform=1），
解析后必须是枚举整型值；禁止platform=WECHAT或"1.0"。不把JSON数字字符串规则误用为禁止合法URL查询整数。
ID为正十进制字符串<=19位且<=有符号BIGINT最大值；version为非负同范围字符串。
时间RFC3339带偏移，输出统一UTC毫秒Z；金额是十进制字符串，保持原精度/业务边界。
缺省/清空/替换规则见导入契约；用对象字段存在性表达，不把null当缺省。

## 3. 公共异常参数库

实施时拟新增 `contracts/catalog/errors.json`，统一code/symbol/httpStatus/template/allowedParams，
生成或驱动现有ErrorCode、ApiException及前端安全错误映射。
不另建一套与原ErrorCode并行的异常体系；模板参数只能取此处白名单，禁止直接自定义message覆盖。
以下是设计分配，实施前须再次检查仓库占用；已发布且不冲突的code保持不变。

| code | 符号 | HTTP | 安全模板 / 允许参数 |
| --- | --- | --- | --- |
| 40001 | INVALID_INPUT | 400 | 参数错误 / 无；字段细节使用issues安全field |
| 40101 | UNAUTHENTICATED | 401 | 登录凭证无效或已失效 / 无 |
| 40301 | FORBIDDEN | 403 | 无操作权限 / 无 |
| 40401 | NOT_FOUND | 404 | 数据不存在 / 无 |
| 40902 | CONFLICT | 409 | 数据已变化，请刷新后重试 / 无 |
| 40910 | REFUND_EXCEEDED | 409 | 退款金额超过剩余可退金额 / 无 |
| 50000 | INTERNAL_ERROR | 500 | 服务暂时不可用 / 无 |
| 50301 | REDIS_UNAVAILABLE | 503 | 认证服务暂时不可用 / 无 |
| 40020 | UNKNOWN_FIELD | 400 | 请求包含未知字段 / 无，不反射任意未知键名 |
| 40021 | UNSUPPORTED_FORMAT | 400 | 不支持该账单格式 / 无 |
| 40022 | INVALID_ENCODING | 400 | 账单编码无效 / 无 |
| 40023 | INVALID_ENUM | 400 | 枚举编码或类型不合法 / 无 |
| 40024 | IMPORT_INTERRUPTED | 503 | 解析已中断，请重新上传 / 无 |
| 40320 | INSECURE_CHANNEL | 403 | 请使用有效的加密通道 / 无 |
| 40920 | IDEMPOTENCY_CONFLICT | 409 | 重复请求内容不一致 / 无 |
| 40921 | BATCH_BUSY | 409 | 该批次正在处理 / 无 |
| 40922 | SOURCE_ALREADY_PROCESSED | 409 | 来源交易已处理，请核对已有记录 / 无 |
| 41020 | PREVIEW_EXPIRED | 410 | 预览已过期，请重新上传 / 无 |
| 41021 | IMPORT_CANCELLED | 410 | 批次已取消，请重新上传 / 无 |
| 41320 | FILE_TOO_LARGE | 413 | 文件超过大小限制 / 无 |
| 41321 | ROW_LIMIT_EXCEEDED | 413 | 账单超过交易行数限制 / 无 |
| 41322 | EXPANSION_LIMIT | 413 | 文件展开超过安全限制 / 无 |
| 42220 | NEEDS_INPUT | 422 | 请补充必要信息 / 无 |
| 42221 | INVALID_REFERENCE | 422 | 关联记录不可用于当前操作 / 无 |
| 42920 | IMPORT_CAPACITY | 429 | 导入繁忙，请稍后重试 / 无 |
| 50320 | KEY_UNAVAILABLE | 503 | 数据保护服务暂时不可用 / 无 |

ITEM_VERSION_CONFLICT不另分配：同义复用40902 CONFLICT，以issue.field="version"定位。
原库其它已发布码仍保留，不以上表为由删减；类型、金额、日期等继续复用已有40003—40006等语义。
现有40903同时用于ROLE_IN_USE与FINANCE_TARGET_DISABLED，属于存量编码冲突，不允许继续扩散：
保留40903原先角色语义，将财务目标停用修正为40914，并在公共错误清单登记旧冲突记录和迁移说明，
客户端过渡期对旧40903只展示后端安全模板，不按其猜测财务分支；新端上线后财务只输出40914。
这是显式缺陷修复/兼容切换，不是把40903重新分配给新含义。

## 4. 全局异常捕获与适用边界

复用/扩展现有ApiExceptionHandler统一处理ApiException、Bean Validation、绑定/类型错误，
不另建平行GlobalExceptionHandler；
未知字段和未预期异常。认证过滤器、AuthenticationEntryPoint、AccessDeniedHandler复用
同一个ApiErrorWriter及ErrorData，不经过Advice的入口不能各写一套响应。
全局异常处理后仅记录安全code、traceId、必要本地ID；不记录完整请求、原行或模板敏感参数。
异步worker将公共code持久化为INT；item/batch的issue与实时错误来自同一异常定义，
不能把异常类名/字符串符号码写入error_code，也不把HTTP状态当作业务code。
代理拒绝上传413尽可能配置同一JSON格式与traceId；TLS握手失败发生在HTTP前，不存在JSON响应，
客户端按安全网络失败展示，不能为了统一JSON而接受无效TLS或降级。

文件下载成功保留原text/csv媒体类型及Content-Disposition，不强塞JSON；
开始输出前的错误使用统一JSON/非2xx，响应已提交后中断并留traceId安全日志，不拼接JSON进CSV。
无完整隐私明细或原件下载功能。multipart上传仍用明确文件结构，不强行改JSON传输。

## 5. 兼容与迁移门禁

旧设计中的PARSING等字符串只作为历史说明，不是运行双格式协议；新接口首发只接收/输出整数。
若实际部署发现已有字符串数据，则新增整数列按映射回填、核对全量分布并约束未知值，
冻结写入或双写校验后切换，仅在全量完成后移除旧字段；禁止字符串与整数混用。
同一发布同步前后端、公共清单、SQL约束和测试；受影响接口兼容变更须有切换与回退演练。
至少测试：每个枚举双向映射、同概念跨模块一致、生成物无差异、拒绝未知/字符串/小数、
状态转换、重复错误码、异常参数泄露、Advice与过滤器结构一致、分页与批量/异步错误准确表达。
