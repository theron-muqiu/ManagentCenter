# Phase 0 Research — 账单导入与全站暗色重构

日期：2026-11-12。结论来自仓库静态检查、两个只读研究代理与本地设计技能检索。
未读取真实账单、密钥或环境秘密；未运行应用测试，不将建议等同已验证能力。

## 1. 现有架构与接入点

**Decision**：沿用 Java21 / Spring Boot3.5.13 / Spring Security / JDBC / Flyway11.20.2、
MySQL8.4、Redis7；Vue3.5 / TypeScript5.9 / Element Plus2.11 / Router4 / Pinia3。
新增 finance/import 包；共用受控 PostingCommand 和 FinancePostingService，手工接口不改业务语义。
**Rationale**：现有 FinanceTransactionService 有事务、编号及 entry 构建，但 insert 硬编码 MANUAL，
V2 source CHECK 仅允许0；不能只新增控制器后直接调用旧写入而不改变模型。
**Alternatives considered**：独立微服务、浏览器解析、另建账本均增加隔离与一致性成本，拒绝。
**Evidence**：[后端依赖](<../../backend/pom.xml>)、[交易服务](<../../backend/src/main/java/com/muqiu/managentcenter/finance/service/FinanceTransactionService.java>)、
[原始模型](<../../backend/src/main/resources/db/migration/V2__finance_schema.sql>)。

## 2. 文件格式与解析

**Decision**：确定性服务端适配器。首期已获用户提供且结构核验过的格式为微信XLSX与支付宝CSV，
作为本期实现范围；微信CSV及其他导出变体未取得样例，不进入首期实现，也不承诺兼容。
每个已启用格式仍须用脱敏官方样例固定说明头、列名、状态与编码并登记到format-profiles。
这是选定实现边界，不是已经验证业务语义的声明；新增平台或格式需样例与任务支持。
采用 Apache Commons CSV 处理引号、多行与 CRLF；XLSX 采用 Apache POI event/SAX，
UTF-8 BOM/UTF-8/GB18030 仅对已确认版本严格解码。实施时通过官方发布记录/SCA锁定维护版本，
本阶段不伪造最新版本或漏洞检查结论。
**Rationale**：split(',') 会破坏备注，数值化来源编号会丢失前导零；XLSX不执行公式或外部链接，
拒绝宏、加密文件、用户压缩包、任意扩展名伪装。
**Alternatives considered**：OCR、AI识别、第三方平台登录或同步不在范围；通用任意列映射不作为首期必需。
限制20MiB（20×1024²字节）、10,000交易行、256列、每单元格8,192字符、
XLSX展开累计128MiB和最小压缩比0.01；超限整批失败，不允许截断后导入。
说明头/脚注只按格式白名单排除，每个候选交易行都有安全行号和结果。

## 3. 批次、并发与重复

**Decision**：上传先建批次，受控有界后台执行器解析，202返回后轮询状态；
解析、入账任务均持久化状态及租约，重启后孤儿任务标失败或恢复确认，不无限滞留。
不引入消息中间件。用户补充后确认，后台按条独立事务，允许部分成功。
每个事务同时写交易、entries、来源登记及item结果；外层不得持有整批长事务。
稳定来源编号按账本+平台+事件类型+编号产生HMAC盲索引，使用唯一约束防跨文件重复。
事件类型区分原交易/独立退款事件，不能把来源原支出号错误当退款唯一号。
无独立退款编号且无法区分分次退款时只标疑似，不造确定来源唯一键。
同文件摘要仅作提示；无稳定编号以同item幂等+相似提示+用户显式核对处理。
**Rationale**：现有 requestId 唯一只解决同本地请求，不是跨文件来源去重。
**Alternatives considered**：整批全有全无影响修复效率；仅文件名/金额时间判重会漏记真实交易。
同幂等键不同内容摘要返回冲突；唯一键竞争在回滚后另开事务读取赢家，不在rollback-only事务继续。
来源登记随交易硬删保留墓碑，不阻断30天清理；已删记录不以重导入复活。

## 4. 财务规则强化是前置，不是可选优化

**Decision**：统一锁顺序为账本→当前item/来源→账户按ID→分类按ID→交易按ID，
所有写交易/账户/分类/回收站操作遵守，必要时依靠账本锁串行化单人账本写入。
退款锁原支出后重新读，校验有效支出、到账账户基准、退款不早于原支出与累计上限；
原支出减额、退款改关联、恢复都复用同规则。跨原支出按ID升序锁。
同批关联支出先成功入账再处理退款；不能找到原支出时待补，不自动记收入。
本人账户间转账一交易两entries；对外个人转账、充值、提现、手续费需人工核对。
双平台镜像可经明确核对关联同一转账，不重复资金变化。
**Rationale**：原服务 createRefund 在加锁前读原支出，未检查到账账户基准；
update退款/原支出和restore的校验不足以证明并发安全。
**Alternatives considered**：仅预览时校验会在确认前变更引用状态；直接SQL写余额破坏现有聚合余额模型。

## 5. 隐私与编辑契约

**Decision**：保护新导入同时整改受影响存量：sys_user联系方式、finance商户/备注、账户自由文本，
以及身份、日志IP/UA等个人数据做字段清单和迁移，不将全站UI误当作纯CSS工作。
服务端 AES-256-GCM 随机nonce、字段/账本/版本AAD，密文含keyVersion；
外部受控KMS通过工作负载身份提供独立AEAD与HMAC用途密钥，无密钥则拒绝写入。
配置仅能包含非秘密key引用/服务地址，不含密钥本体。数据库无明文、备份只保留受控密文。
自由文本不使用“正则检测到手机号才加密”：全字段加密；商户及备注默认使用安全遮蔽摘要，
未经审查不输出个人名称原文。以null表示删除、字段缺省表示保留，禁止脱敏字符串回写。
不新增完整值查看接口，因此无需为了预览默认授予全值权限。
**Rationale**：原 UserRepository 和 FinanceTransactionRepository 直接写入及返回原值；未找到统一加密脱敏能力。
**Alternatives considered**：前端遮挡、无盐普通摘要、密钥写env文件、只保护导入新表均不合规。
关键词旧语义不能用明文索引保留：受账本/月过滤后服务端受控解密匹配原子串，输出仍脱敏；
改用POST查询体以避免关键词进入URL。以分页正确性和性能验收；不把分页后过滤当完整查询。
迁移需新增版本，先加密回填并核对，再切读写、清明文列；旧备份隔离销毁/重加密后才通过。

## 6. 原件、生命周期和加密传输

**Decision**：配置上传入口避免Servlet multipart明文落盘；原件进入受限加密临时存储，
随机对象名，不落原始文件名；解析成功/失败/取消立即删除，孤儿对象最长24小时。
未确认预览密文24小时到期清除，批次安全摘要和必要来源墓碑长期保留。
HTTP仅重定向无敏感请求；敏感API直接拒绝不安全通道，不允许HTTP POST后再重定向。
同机也使用受信本地证书；跨主机代理到应用TLS，可信转发头只接受明确代理，不能任意X-Forwarded-Proto放行。
**Rationale**：现有安全配置没有强制加密门禁，旧README纯HTTP不能视作宪章豁免。
**Alternatives considered**：仅前端加密、仅TLS但明文临时盘、异步消息附原件均拒绝。

## 7. UI检索与选型

**Decision**：ManagentCenter 是可扩展个人后台，记账仅为一个模块。全站保留Vue和Element Plus，
以官方暗色变量为基底，语义tokens统一覆盖Teleport弹层；炭黑/暖白/酸橙与系统中文字体。
全站使用中性模块化构图，登录与工作台不使用财务产品文案；等宽金额与账簿式构图仅用于财务模块。
原“夜航账簿”全站命名因用户产品定位纠正而撤回，未作为新品牌保留。
先审阅登录/工作台/交易/预览四类代表页面，再推广全站；保持旧MASTER不被本轮覆盖。
**Rationale**：明确个性暗色需求优先于旧浅色；仍保留默认控件与独立权限树等不冲突约束。
**Alternatives considered**：替换组件库/大屏/营销Hero/手写字体/大量发光均不适合高密度中文账务。

执行记录：
- `personal finance dark editorial --design-system --variance 8 --density 7`：营销Product Demo、Brutalism、手写字体，拒绝作为布局。
- 一次收窄 `finance dashboard dark dense --design-system`：Dark Mode可用，但Enterprise Gateway仍营销化，舍弃该模式。
- 同查询 `--persist -p "ManagentCenter Nocturne" --output-dir <feature-dir>`，随后评估改写候选MASTER，去除无关内容。
- `error summary validation --domain ux`：命中Focusable Error Summary，采用错误摘要+字段错误。
- `forms table reactive state --stack vue`：采用状态隔离建议，不盲目禁止ref对象或增加表单库。

## 8. 宪章1.1.0增量研究：公共枚举、异常与契约

**Decision**：建立按域机器清单并生成Java/TypeScript公共枚举；显式整型code为数据库和接口唯一表示，
大写名称仅为代码符号。全部映射及异常数字分配见[公共契约](<contracts/common-contracts.md>)。
现有分域枚举编码保留，不使用ordinal、不把LogResult成功1与ApiResponse成功0合并。
**Rationale**：既有Java枚举虽显式code，但前端独立number映射；导入旧设计使用字符串状态，与新宪章冲突。
OperationType已有EXPORT=8而查询上限仍7，必须同步校验消费者；不是搬动枚举类就完成统一。
**Alternatives considered**：手抄前后端定义、字符串兼容双格式、按同名Status合并不同状态机均拒绝。

**Decision**：复用现有ErrorCode/ApiException/ApiExceptionHandler/ApiResponse/PageData，
增加受约束模板参数库、公共Issue/ErrorData及安全边界ApiErrorWriter，不另建平行异常体系。
原27个异常项中40903重复给角色引用与财务目标停用；保留角色码、财务修正40914并显式发布迁移说明，
现有http客户端硬编码认证码40101/40301/50301保持不变。新增导入错误码使用未占用设计编码。
**Rationale**：已有Advice及过滤器错误包装，但ApiException.detail允许任意文案直接输出，
尚不构成受约束参数库；唯一键异常一概映射账号/角色重复码也需按语义在业务边界转换。
**Alternatives considered**：重复控制器try/catch、动态拼接文案、字符串异常名持久化、HTTP200包装错误均拒绝。

**Decision**：统一显式Request/Response DTO、ApiResponse<T>、PageData<T>、BatchResult<T>，
page从1、默认size20/范围1..100；财务预览50及预算历史12由调用方显式传参。
全局异常、过滤器、异步逐条结果复用数字错误与安全模板；CSV成功和TLS握手失败明确协议边界。
**Rationale**：已有finance重复Page、Record<string,unknown>输入、前端无公共ApiResponse类型；
应收敛而非引入第三份结构。分页、批量、异步有不同含义但相同公共语义，不强迫所有请求加外层JSON。
**Alternatives considered**：所有请求改POST或强塞统一request外壳、仅顶层success掩盖部分失败不采用。

UI增量检索：`live badge count screen reader --domain ux` 命中Contextual Live Badge Updates（Web）；
采用单一状态区域播报完整中文含义和数量、不移焦点。UI消费公共整型映射，不能直接朗读原始码或比较标签。
本次不新选全站风格，不覆盖MASTER或静态原型。全部决策为设计，未执行生成器/应用契约测试。

## 9. 分析修订决策（2026-11-12）

**Decision：批次完成与操作完成分离。** operation只表达本次显式选集结果，
batch按其全部条目重算：仍有待处理→2待核对可继续；有失败→5部分成功；
全部终态（入账/关联/跳过）→4完成。解决“501条分段确认后剩余项无合法路径”的闭合缺口。
停止当前确认与取消草稿拆为两个接口，取消不再复用“停止未提交项”语义。
**Rationale**：单一批次状态无法同时表达“本次成功”和“整批未完成”，必须由全批聚合派生。

**Decision：调整方向成为持久化命令字段。** item保存adjustmentDirection(0增加/1减少)，
仅type=4必填并回显，异步按冻结版本读取；禁止由正金额或收支符号推断。
**Rationale**：只给PATCH输入而没有存储/回显，确认与崩溃恢复会丢失资金方向。

**Decision：疑似重复核对为服务端可验证动作。** 独立接口接收item.version与受控candidateToken，
原子写核对版本/操作者/时间/候选摘要；编辑匹配字段或候选变化即失效，确认时重校验。
确定来源重复不受该动作影响，只能关联或跳过。
**Rationale**：原设计只有selection/decision，无法区分“默认选中”与“已人工核对”，可被构造请求绕过。

**Decision：隐私迁移分阶段独立发布并有数据库门禁。** A扩展、B回填核对、C切换、D单独清列；
清列前用gate表校验状态、行数一致与无待回填，MySQL DDL不可回滚故检查必须先于任何破坏性语句。
**Rationale**：把清列与加列放同一迁移制品会在回填前删列，任务文字“未满足禁止”无法在SQL层保证。

**Decision：容量单位统一为20 MiB=20,971,520字节**；前端提示、代理、服务端与测试同值。
规格原“20 MB”不再作为十进制1000×1000解释，避免边界不一致。

**Decision：过期后预览拒绝、历史保留。** 批次列表/详情/results/operation仍200，
但只返回安全行号、处理状态、数字问题码与本地交易ID；交易内容回源本人交易接口。

**Decision：operation增加version，stop以version校验。** 停止是可并发触发的状态变更，
必须有乐观锁；OperationView输出version，版本不匹配或已终态返回40902。
**Rationale**：接口契约要求StopRequest.version，而模型无version字段会无法实现且易重复停止；
不为停止新增STOPPED枚举，避免同义状态与按钮文案耦合。

**Decision：显式迁移既有交易source约束。** V2的`chk_finance_transaction_source`只允许0，
必须在新增迁移中ALTER为允许0/1/2，并与导入表迁移分开任务与验证；
仅把source枚举扩到1/2而不改数据库约束，会在真实入账时被CHECK拒绝。
**Rationale**：分析发现原任务清单只有“source CHECK 0/1/2”一句且位于导入表任务，
既可能只覆盖新表，也无法证明既有表已放开。

**Decision：解析阶段取消是异步受理，入账中取消被拒绝。** cancel在PARSING返回202+state1+cancelRequested，
worker停止并清原件后才转7；PREVIEW/PARTIAL且无活动operation直接转7；COMMITTING返回40921，须先stop。
**Rationale**：不这样定义会出现“声明已取消但仍持有原件/仍在解析”，与FR-021的清理要求冲突。

**Decision：清列（阶段D）不属于导入开发阻断集合。** 它按FR-029在后续独立发布执行，
Phase 2检查点只要求A/B/C、gate与门禁测试；否则会让“单独后续发布”名存实亡。

## 10. 用户指定参考项目

已静态审查用户提供的beancount-daoru与bean-sieve，固定提交和采用/拒绝项见
[参考项目分析](<reference-analysis.md>)。不安装、不执行第三方导入器，不提交用户原件。
采用Reader/Parser分离、状态组合规则与可解释映射；保持本地财务模型、整型枚举、
HMAC来源去重、人工确认及隐私约束，不直接引入Beancount、LLM或扩大业务范围。

## 11. 研究关闭与待执行验证

技术选择均已作出，无 NEEDS-CLARIFICATION 阻止文档设计。
外部交付门禁不是研究未知项：两平台样例核验、KMS/证书准备、静态原型用户审阅、
真实MySQL并发及浏览器验证必须实施时完成；未完成不得宣称功能或合规验收通过。

后续文档：[实施计划](<plan.md>)、[模型](<data-model.md>)、[接口契约](<contracts/import-api.md>)、
[验证指南](<quickstart.md>)、[设计规范](<design-system/managentcenter-nocturne/MASTER.md>)。
