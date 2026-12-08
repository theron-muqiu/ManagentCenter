# 账单导入接口契约 v1（设计，遵循宪章1.1.0）

前缀 `/api/finance/imports`；要求登录、当前有效 `menu:finance`、有效加密通道。
账本从身份派生，不接受owner/book参数；跨本对象统一404，不暴露存在性。
所有字段类型、枚举整数、异常数字码、ApiResponse、PageData、BatchResult以
[公共契约](<common-contracts.md>)为唯一设计来源。英文枚举名仅用于解释，不是wire值。
响应Cache-Control:no-store，后端默认脱敏，无原件、原始来源号或完整对手方输出。

## 1. 端点及输入输出

| 方法与路径 | 显式请求DTO | ApiResponse.data及HTTP |
| --- | --- | --- |
| POST `/batches` | UploadBillRequest：multipart file、platform=1或2、requestId | 202 UploadAcceptedView `{batchId,operationId,operationVersion,state:1,expiresAt}`；state为ImportBatchState.PARSING |
| GET `/batches` | BatchQuery：page默认1,size默认20；可选state、platform整型枚举 | 200 PageData<BatchSummary> |
| GET `/batches/{batchId}` | IdPath | 200 BatchSummary |
| GET `/batches/{batchId}/items` | ItemQuery：page默认1,size默认20；可选validationState、processingState整数 | 200 PageData<ItemView>；预览UI显式传size=50 |
| PATCH `/batches/{batchId}/items/{itemId}` | ItemPatch | 200 ItemView |
| POST `/batches/{batchId}/items/{itemId}/duplicate-review` | DuplicateReviewRequest `{version,candidateToken,resolution}` | 200 ItemView；resolution=1核对为不同交易，绑定新version及候选摘要 |
| POST `/batches/{batchId}/items/bulk-mapping` | BulkMappingRequest `{items:[{itemId,version}],accountId?,categoryId?}` | 200 BatchResult<ItemView>，逐项outcome/code/issue，最多500项 |
| POST `/batches/{batchId}/confirm` | ConfirmRequest `{requestId,items:[{itemId,version}]}` | 202 ConfirmAcceptedView `{operationId,batchId,operationVersion,state:0}`；state为ImportOperationState.QUEUED |
| POST `/operations/{operationId}/stop` | StopRequest `{version}` | 200 OperationView；version不匹配或operation已终态返回40902；只停止本operation未开始项，已提交不撤销，剩余项保持待处理 |
| GET `/operations/{operationId}` | IdPath | 200 OperationView `{operationId,batchId,kind,state,version,counts,issue}` |
| POST `/batches/{batchId}/cancel` | CancelRequest `{version}` | 分阶段：解析中返回202并保留state=1（受理），清理完成后查询转7；待核对/部分成功且无活动operation返回200并立即清除预览；确认进行中返回40921，需先stop；已取消批次的items返回410/41021 |
| GET `/batches/{batchId}/results` | ResultsQuery：page默认1,size默认20 | 200 PageData<ItemResultView>；过期后仍可查裁剪历史 |

受理示例：`{"code":0,"message":"success","data":{"operationId":"12","batchId":"8","operationVersion":"0","state":0}}`。
operationVersion用于即刻stop，避免额外GET；它与GET OperationView.version同源、随状态变更递增。
取消草稿在解析阶段是**受理**而非立即完成：返回state=1且cancelRequested=true，
worker停止、立即删除原件并清除临时隐私后才转7；期间items不可读，重复cancel幂等返回当前状态。
同名state必须根据DTO区分BatchState和OperationState，不能因数字相同而混用枚举。
所有query/multipart整数按规范十进制词法解析，不接受WECHAT、PARSING或1.0；
JSON中不接受"1"代替1。上传额外元字段/多个file/未知枚举拒绝。
Multipart采用受控加密临时流，不先由容器默认落明文盘。
单文件硬上限20 MiB＝20,971,520字节（取代规格旧写法“20 MB”，前后端与代理同值），<=10,000行；
总请求限制例如22,020,096字节以容纳multipart头，但文件本体仍独立按20,971,520字节拒绝。
单批最多一个活动确认，items显式去重、1..500项。
分页page>=1,size1..100，公共默认20；现有预算历史默认12须迁移公共默认20，前端如需12显式传size=12。

## 2. DTO字段

BatchSummary：`id,platform,formatVersion,state,version,createdAt,expiresAt,completedAt,
counts:{total,ready,needsInput,duplicate,invalid,created,linked,skipped,failed},issue`。
platform、state是整数；completedAt、issue可null，其他规定字段不任意缺失。
解析期间counts中尚未知的数值为null，完成后为非负整数，口径见[模型](<../data-model.md>)。
issue为公共Issue或null，不再使用string safeErrorCode字段。

ItemView：`id,rowNo,version,sourceEventKind,sourceIdMasked,counterpartyMasked,
sourceStatus,amount,occurredAt,proposedType,validationState,processingState,decision,selected,
categoryId,fromAccountId,toAccountId,originalTransactionId,originalItemId,targetTransactionId,targetVersion,
adjustmentDirection,merchantMasked,remarkMasked,similarCandidates,candidateToken,reviewResolution,issues,resultTransactionId`。
未确定/不适用字段为null，集合始终数组；similarCandidates最多10项，
候选形状`{transactionId,version,occurredAt,amount,type,merchantMasked}`，仅本人交易。
sourceEventKind/sourceStatus/proposedType/validationState/processingState/decision全部整型枚举。
sourceStatus依据公共SourceTransactionStatus，不把平台原文直接写字段；未知原文只能在加密payload中。
adjustmentDirection使用公共AdjustmentDirection(0增加/1减少)；proposedType=4必填，其他类型必须null。
reviewResolution为公共DuplicateReviewResolution(0未核对/1核对为不同交易)，只由核对动作改变。
candidateToken仅在存在疑似重复、无确定来源重复时返回，是受控无隐私签名摘要；不得由客户端伪造，
编辑匹配相关字段或候选交易变化后服务端重算使其失效。22个普通字段与candidateToken均不入URL。

ItemResultView（过期后仍可查的历史裁剪视图）：`id,rowNo,processingState,issues,resultTransactionId`。
不含金额、时间、商户、备注、来源编号或掩码原文；历史与预览使用不同VO，不以全null ItemView冒充。

DuplicateReviewRequest：必填`version`、`candidateToken`、`resolution=1`；
服务端校验token绑定账本/item/version/候选及规则版本，原子写入核对版本/操作者/时间/摘要并增version。
任何匹配相关字段编辑使核对回到未核对；确定来源重复不得通过该动作新增。

ItemPatch明确不允许`reviewResolution`、`candidateToken`、`processingState`；这些只能由专门动作或worker改变。

ItemPatch：必填version；可选`decision`(0新入账/1关联/2跳过)、selected(boolean)、type(0..4)、
amount、occurredAt、categoryId、fromAccountId、toAccountId、originalTransactionId、originalItemId、
targetTransactionId、targetVersion、merchantReplacement、remarkReplacement、adjustmentDirection(0增加/1减少)。
来源身份/状态/行号不可改写；masked字段不属于输入白名单。
隐私替换缺省保留、null清除、新字符串替换；不能以masked占位值回写。
普通映射缺省不改、null清空；目标类型不适用字段必须清空，selected不是状态码。
OperationView.kind/state使用ImportOperationKind/ImportOperationState，counts沿公共BatchResult计数，
issue为公共Issue|null。异步state=4失败时即使查询HTTP200/code0，也必须显示任务失败及issue，
不能把成功查询等同任务成功。

## 3. 字段与财务校验

- ID/version为受限十进制字符串；金额字符串>0、<=999999.99、最多2小数，不收指数/千分位/JSON number。
- 时间输入带偏移，输出UTC毫秒Z；交易不得未来且不得早于账户基准；源本地时间按账本时区转换。
- merchantReplacement<=128字、remarkReplacement<=200字，先长度校验后加密，不截断。
- 收入/支出需对应启用分类与本人账户；转账两个不同启用账户，无分类。
- 退款需有效原支出、到账账户基准、原支出时间及累计上限；两个原支出引用互斥。
- 关联decision=1只追加来源、核对目标version，不改金额/类型/账户、不新增entries。
- 源关闭/失败仅decision=2跳过；源已退款/部分退款不是独立退款事件，须保持原支出与独立退款关联。
- 调整type=4必须单账户并显式给adjustmentDirection(0增加/1减少)；不得由正金额或收支方向推断。
  由调整改为其他类型、或其他类型改为调整时，按目标类型清空/补齐方向，方向随item持久化并回显，异步恢复重读。
- 未定义整数、状态字符串、小数、非法转换、未知字段全部拒绝；内部命令同样独立校验。
- 无稳定编号的疑似重复必须经duplicate-review显式核对才能decision=0新增；跨用户引用拒绝。

## 4. 确认与恢复

requestId在同账本同操作类型唯一，同payload重用结果，不同payload HTTP409/code40920。
冻结显式items/versions，逐条重新鉴权与引用校验，交易/entries/来源/item成功结果同一事务。
成功项不可再次改变资金；版本冲突统一40902 CONFLICT，issue.field="version"，不自创同义错误。
批次忙40921；已删除来源40922；草稿过期41020。新确认只能在expires前，处理不延长24h隐私期限。

一次确认结束不同等于整个批次完成，批次状态按全批条目重算（规则见[模型](<../data-model.md>)）：
- 本次选集全成功且仍有未选/待补项 → operation=2成功，batch=2待核对，可继续下一段确认。
- 本次有失败项 → operation=3或4，batch=5部分成功；修复失败项后可继续。
- 全批条目均为已入账/已关联/已跳过 → batch=4完成，写completed_at。
因此501条分两次确认是合法流程；不接受“首段成功后批次直接完成”而丢掉剩余条目。

停止与取消分离：`POST /operations/{id}/stop` 只停止该operation未开始项，
剩余item保持0待处理、batch回2或5，可再次确认；已提交资金不变。
stop只置stop_requested=true并增version，不新增STOPPED枚举：operation终态仍取2（恰好全部完成）
或3（有未开始项），零项完成且终止取4；页面据stop_requested与counts区分“用户停止”和“自然部分成功”。
`POST /batches/{id}/cancel` 放弃整个草稿，batch→7取消，之后所有预览/编辑/确认410或拒绝，
已成功结果仍可经results查询；两者不得共用一个按钮语义。

响应丢失查询operation；孤儿租约只恢复非终态条目，status=4失败时issue必须有数字code。
并发编辑/核对与活动确认互斥：活动确认期间PATCH/bulk/duplicate-review返回40921，worker读取冻结版本。

## 5. 异常处理与部分结果

所有错误数字码、HTTP、安全模板取公共异常参数库；完整列表及旧40903冲突迁移见
[公共契约](<common-contracts.md>)。复用ApiExceptionHandler与安全边界ApiErrorWriter，控制器不重复try/catch包装。
示例：`{"code":40902,"message":"数据已变化，请刷新后重试","data":{"traceId":"safe-id","issues":[]}}`。
退款上限复用现有40910/HTTP409，不再写422 REFUND_EXCEEDED。
异步与逐条issues也仅用公共整型code，不持久化符号码/异常类名/第三方原文；
rowNo与field是安全定位，message由受约束模板产生，不回显未知键名、原件名或个人原文。
批量映射整体合法可HTTP200/code0，但data.counts与逐项outcome明确成功/失败/未处理；
异步确认返回202只表示受理，OperationView和ItemView状态才是业务结果。

## 6. 存量契约统一与特殊响应

迁移交易/用户隐私为masked输出和显式replacement输入，不保留明文接口供新UI访问。
敏感检索改POST `/api/finance/transactions/search`请求体，沿用原过滤和准确分页；
用户/日志可识别检索同理，参数不进URL/访问日志。所有请求改显式DTO，禁止Record<string,unknown>作为业务契约。
前端统一消费ApiResponse/PageData类型，不重复finance Page；40903冲突按公共契约显式兼容切换。
现有汇总CSV成功保留text/csv，不JSON包装；输出前失败统一JSON非2xx，输出中断安全记录，
不新增交易明细或原件下载。TLS握手失败不可能返回JSON，客户端按网络安全错误处理，不降级。

## 7. 生命周期与历史查询边界

草稿有效期为“创建+24h”，不因编辑或入账延长；清理须保证24h内完成。
过期后：上传、items预览/编辑、bulk-mapping、duplicate-review、confirm、operation stop统一HTTP410/code41020。
仍返回200的安全历史：批次列表、批次详情（只含计数/状态/时间/数字issue）、已完成operation查询；已取消批次详情保留，items返回410/41021。
results不含预览隐私字段，仅itemId、rowNo、processingState、issues、resultTransactionId；
交易内容经本人交易接口按resultTransactionId查询，不通过导入接口回放原文。
取消整个草稿同样立即禁止预览并清隐私，已完成结果仍可查。
