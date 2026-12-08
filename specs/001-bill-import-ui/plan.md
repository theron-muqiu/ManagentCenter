# Implementation Plan: 微信/支付宝账单导入与全站个性暗色 UI

**Branch**: `develop`（实际Git分支） | **Date**: 2026-11-12 | **Spec**: [spec.md](<spec.md>)

**Input**: `specs/001-bill-import-ui/spec.md`

初始化脚本返回逻辑BRANCH=001-bill-import-ui，但 `git branch --show-current` 为develop；
本轮未切换或创建分支，特性目录与Git分支独立。

## Summary

为单人单账本增加微信/支付宝官方文件导入，采用“上传→解析→预览补充→明确确认→逐条结果”流程。
稳定来源事件HMAC唯一登记、逐行事务及幂等操作防止跨文件重复入账；
共用财务写入模型，强化退款、删除恢复与并发校验，不另写余额。
产品定位为可扩展个人后台，记账仅是一个模块。全站保留 Vue3/Element Plus 与原权限语义，
采用 ManagentCenter 炭黑/暖白/酸橙暗色提案，不将登录与工作台包装为财务产品，
先交付四类代表页面审阅，再迁移所有系统与财务页面。
必须同时建设服务端字段加密脱敏、存量迁移、密钥供应和严格TLS，不把存量缺口延后为可选任务。
本次按宪章1.1.0修订：新增公共整型枚举清单、异常参数库与全局捕获接线、统一请求响应设计；
字符串状态设计全部改为整型；公共库优先于导入实现，现有同义/重码与宽泛DTO须一并收敛。
用户指定的beancount-daoru与bean-sieve仅作实现参考：采用平台适配/状态组合及映射思想，
不直接引入Python或Beancount依赖；差异、安全和许可边界见[参考项目分析](<reference-analysis.md>)。
本计划止于Phase1，不生成tasks、不实现代码、不宣称实际功能或合规测试已通过。

## Technical Context

**Language/Version**: Java21，TypeScript5.9，Vue3.5。

**Primary Dependencies**: Spring Boot3.5.13、Security、JDBC、Jakarta Validation、Flyway11.20.2；
Vue Router4、Pinia3、Element Plus2.11、Vite7；新增Commons CSV与POI event parser，
实施时选择受维护版本、锁定依赖并执行SCA，不在规划中虚报已核验版本。

**Storage**: MySQL8.4保存账本/导入/来源/操作记录；Redis7仅沿用认证，不缓存隐私明文；
受控加密临时对象区保存原件，外部KMS工作负载身份供钥，禁止密钥文件/env文件/数据库存钥。

**Testing**: JUnit5/Spring Test、真实专用MySQL/Redis集成测试；Vitest/Vue Test Utils、类型检查、构建。
现有无finance前端测试及事务集成覆盖，必须补齐。真实浏览器人工验证三宽度、键盘及视觉；
不默认引入E2E运行器，不把jsdom替身等同真实Select/Pagination交互通过。

**Target Platform**: HTTPS Web（桌面/移动浏览器375—1440px），Java服务+Nginx/MySQL/Redis容器或原生开发。

**Project Type**: 已有前后端分离Web应用，新增finance子能力，全站界面修订。

**Performance Goals**: 单文件<=20MiB/10,000行，1000行预览<=30秒、10,000行<=120秒；
50行预览分页，不挂载全部行表单；标准测量环境4 vCPU/8GiB、同区数据库、2个并行解析任务，
验收网络>=100Mbps，计时从用户提交开始，包含上传/排队/解析/首屏预览；分段耗时另行报告，
不通过剔除上传、冷启动或排队掩盖失败。

**Constraints**: CNY、原交易0..4类型、交易source显式ALTER允许0/1/2、单用户账本隔离；
operation带version并用StopRequest校验（不新增停止枚举）；原件立即清理且24h内必达上限；
单文件20 MiB(20,971,520字节)；预览到期强制拒绝但保留安全结果历史；划分“操作完成/批次完成”，
停止当前确认与取消草稿分离；疑似重复核对须服务端可验证；调整方向持久化；
服务端脱敏、受控KMS、TLS失败关闭；隐私清列走独立后续发布与数据库门禁；必须保留历史数据、权限和统计语义。

**Scale/Scope**: 每账号一本账；单任务最多500条确认、一个批次一次活动确认、
解析执行器2并行/有界队列20，容量满429且不遗留原件。全站9个现有路由页面、3类主要业务弹窗、
7个财务分区、新导入/预览/结果及全局组件状态。并发规模是初始设计基线，不宣称现有压测能力。

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| 宪章条款 | Phase0前设计门禁 | Phase1后设计复核 | 实施验收必须提供 |
| --- | --- | --- | --- |
| I 加密入库 | PASS：已识别新增和存量隐私缺口，要求先建设能力 | PASS：AEAD、KMS、HMAC及明文清理已在模型/研究设计，无豁免 | 密文DB断言、回填核对、密钥不可用拒绝、备份处置 |
| II 脱敏展示 | PASS：默认服务端脱敏，不做前端遮挡 | PASS：ItemView/替换输入契约、不提供全值接口 | 无原文输出、masked不回写、跨接口一致性 |
| III 加密传输 | PASS：拒绝旧本机HTTP豁免 | PASS：可信代理与本地TLS、上传链路与回调拒绝明文 | 直接HTTP、伪造转发头、无效证书拒绝实测 |
| IV 一致校验 | PASS：前后端共用字段契约为必需 | PASS：金额/时间/引用/未知字段与错误路径明确 | 手工构造绕过、未知字段和边界契约测试 |
| V 交付合规 | PASS：缺口与证据不可省略 | PASS：验证矩阵及发布阻断列明 | 财务一致性/安全/浏览器证据及未执行项说明 |
| VI 公共整型枚举 | 原设计字符串状态不通过，须修订 | PASS：模型全部整数，公共映射与合法转换统一 | 生成物无差异、未知/字符串/小数拒绝、迁移核对 |
| VII 公共异常及全局捕获 | 现有40903冲突/任意detail未满足，禁止沿用 | PASS：异常数字清单、受约束模板、Advice/安全边界/异步统一 | 重码扫描、HTTP映射、安全参数、过滤器一致性 |
| VIII 统一入出参 | 存量重复Page/宽泛请求需收敛 | PASS：公共DTO、分页、ErrorData、BatchResult与协议例外明确 | JSON形状/显式请求/批量部分失败/下载错误测试 |

PASS仅指设计没有批准违反宪章，不代表现有仓库已经合规。
明确存量整改：联系方式/商户/备注明文、旧HTTP说明、退款基准及并发不足、
财务前端校验/测试不足必须列入后续tasks；发现更多个人字段应一并盘点，不能静默遗漏。
用户审阅四代表页面、真实账单样例核验、KMS和TLS环境到位是实施发布前门禁，不是本轮已完成的验收。
2026-11-12一致性分析6项设计修订（分段确认、调整方向、核对门禁、迁移分期、历史边界、容量单位）
已回落至spec/模型/契约/任务，未修改宪章；未发现需放宽宪章原则的项。
二次复审5项（operation缺version、既有交易source约束无迁移、停止语义无枚举、清列被放入阻断阶段、
旧“取消”措辞）已修订：operation增version、新增source ALTER任务T089与测试、
停止以stop_requested+version表达、T019标注为后续发布阶段D并移出Phase2检查点。

## Project Structure

### Documentation (this feature)

```text
specs/001-bill-import-ui/
├── spec.md
├── plan.md
├── research.md
├── data-model.md
├── quickstart.md
├── contracts/import-api.md
├── contracts/common-contracts.md
├── ui-preview.html
├── design-system/managentcenter-nocturne/MASTER.md
└── checklists/requirements.md
```

后续tasks.md由 `/speckit-tasks` 生成，本命令不创建。

### Source Code (repository root)

```text
backend/src/main/java/com/muqiu/managentcenter/
├── common/                         加密/脱敏/公共DTO、分域枚举与ApiExceptionHandler（拟扩展）
├── system/                         联系资料与隐私输出整改、传输与审计
└── finance/
    ├── controller/                 新导入控制器
    ├── service/                    共用入账与退款/恢复强化
    ├── repository/                 导入、来源、操作存储
    ├── dto/ + vo/ + enums/         显式输入/脱敏输出
    ├── importer/                   格式适配、标准化、受控任务（拟新增）
    └── job/                        租约恢复及过期清理
backend/src/main/resources/db/migration/  新迁移，不修改V1—V3
backend/src/test/java/com/muqiu/managentcenter/finance/  规则、解析、集成并发
frontend/src/
├── api/                            导入契约与安全编辑/查询
├── views/ + views/finance/          全站页面与新导入分区
├── components/                     表单、权限、反馈保留
├── layouts/ + router/ + ui/         授权导航、分区深链、主题
└── styles.css                      语义tokens，拆分时保持护栏测试
frontend/src/**/*.spec.ts             新增finance和导入测试
 deploy/                              实施时TLS/上传限制/密钥身份集成
 design-system/managent-center/       实施经审阅后同步，不在本轮覆盖
```

**Structure Decision**: 不新增仓库/微服务/账号/组件库；业务代码仍按现有模块分层。
实施时新增根级contracts/catalog/enums.json及errors.json权威清单，生成common/enums分域Java产物、
frontend/src/shared/enums和公共请求响应类型；以CI重生成/快照检查防漂移。
异常复用现有ApiExceptionHandler而非新建同名平行处理器，安全边界共用ApiErrorWriter。
细节以[公共契约](<contracts/common-contracts.md>)为准；本轮只设计，不创建这些代码文件。
特性设计规范并存，旧文件完整保留；本轮所有新文档和原型置特性目录。

## Complexity Tracking

无获准的宪章例外。新增持久化操作/来源表与加密基础设施直接解决幂等、隐私与恢复要求，
不是引入无关架构。存量安全整改不能用“UI项目”作为跳过理由。

## UI/UX Design Plan

### 1. UI Scope

用户：有授权的后台账号，各自记账；系统管理仍保留细粒度RBAC。
受影响页面与必须保留的操作见以下矩阵；新增导入不能替代手工入口。

| 页面/组件 | 保留操作与行为 |
| --- | --- |
| 登录 | 账号大小写、密码字节上限、密码管理器/粘贴、显示切换、提交/失败清密码 |
| 工作台 | 真实统计、按权最近操作/登录、重试刷新、快捷入口、身份与到期 |
| 用户 | 筛选/分页/详情/增改/启停/重置密码/角色分配，超管保护、自重置退出 |
| 角色 | 筛选/分页/增改/删除/授权及版本冲突 |
| 用户角色/角色权限弹窗 | 完整显式集合、可清空、父子check-strictly独立、加载失败禁保存 |
| 本人改密 | 原/新/确认、密码规则、成功重登、失败保登录、防保存中误关 |
| 操作/登录日志 | 筛选、UTC时间边界、查询重置/分页/安全详情 |
| 受限/不可用 | 返回工作台/重新检查，不伪装成新404体系 |
| 财务总览 | 月份/月汇总导出、资产/收支/退款/分类/预算/最近记录 |
| 交易 | 筛选/分页、5类型创建、详情entries、改删、负余额提示、版本和requestId |
| 账户 | 增改、初始余额基准、启停/删除、余额调整、流水分页 |
| 分类 | 收支两级维护/排序/启停/引用保护/系统类保护 |
| 预算 | 整月总额+一级分类预算、历史、进度/警告、分类合计超总额仅提示 |
| 分析报告 | 月范围、日周月趋势、分类/月汇总、账户、年度、两类汇总导出 |
| 回收站 | 分页/剩余天数、恢复及重算、30天说明 |
| 导入/预览/结果 | 上传、判重、选择补充、关联、确认、取消、部分失败、重试、过期 |
| 全局壳 | 折叠、移动抽屉、面包屑、权限刷新、退出失败反馈、焦点/skip-link |

### 2. Existing Design System

实查 Vue3 + Element Plus；旧[规范](<../../design-system/managent-center/MASTER.md>)为浅色工作区，
当前导航是ElTree而非旧段落ElMenu；财务7分区在一个/finance页面中且非lazy挂载。
[现有样式](<../../frontend/src/styles.css>)白底与13px财务文字硬编码多，需语义化；
[样式测试](<../../frontend/src/styles.spec.ts>)禁止控件内部覆盖，继续保留，不为暗色直接删护栏。
本特性用户暗色要求优先；保留默认控件结构/尺寸、中文16/14px、父子独立授权等约束。
全局主题放html.dark并加载官方dark vars，保证Teleport的Dialog/Select/日期/MessageBox同主题。

### 3. Information Architecture

桌面授权菜单树分组但仍来自服务端；/finance保留入口，使用section查询白名单保存分区。
新imports分区包含新导入、历史批次、预览与结果；安全batchId可深链，不将原件名/来源号/搜索词写URL。
改造导航当前叶高亮为递归匹配，不假定只有一级子菜单。
记账分区按需挂载，返回保留本人内存筛选；写后失效相关总览/交易/账户/预算/报告缓存，
generation/AbortController防旧响应回盖，撤权/退出清理数据，不把账单草稿存localStorage。
每页一个主要动作：交易“记一笔”，预览“确认入账”；系统页面沿用其主要新增/保存。

### 4. Visual Design Direction

ManagentCenter 个人后台暗色提案：canvas #111315、surface #1B1E22、文字 #F3F0E7、次级 #B4B8B2、
accent #D4F77D搭深色按钮文字；正文16px辅助14px，金额36/48px等宽数字。
系统中文字体，无外部字体请求；4/8px节奏，桌面24px移动16px边距。
全站通过编号、精细分隔、模块化分区和有限不对称形成个人辨识度；金额排版和账簿语义仅用于财务模块。
登录使用中性个人后台文案，工作台作为跨模块入口与授权信息汇总；后续模块复用壳、主题及导航契约，
不预建未实现的功能入口，不加行情大屏、重霓虹、营销Hero。
详细[新规范](<design-system/managentcenter-nocturne/MASTER.md>)与[四页静态预览](<ui-preview.html>)待审阅；
原型为独立设计文件、虚构数据，不是业务组件或已连接系统。

### 5. Components and Interactions

| Component | Purpose | Interaction | Design Notes |
| --- | --- | --- | --- |
| ElTree导航/授权 | 分组导航/精确授权 | 展开、路由、独立勾选 | 复用既有库，保留父子独立 |
| ElUpload+按钮 | 选择单账单 | 点击选择为主，拖拽可选 | 不自动提交正式交易，显示容量 |
| ElSteps+状态摘要 | 导入定位 | 可回退编辑，状态可查询 | 无真实总数不伪造百分比 |
| ElTable+分页 | 安全预览50行 | 选择、异常过滤、编辑抽屉 | 不渲染全部10,000行，批量明确选集 |
| ElForm/Drawer | 单条补充 | 类型联动、字段错误、保留/替换隐私 | masked不可编辑回写 |
| 确认摘要 | 入账授权 | 明确笔数、金额、已跳过/待补 | 最多500/次，可恢复operation |
| 结果面板 | 部分成功与追踪 | 查看本地交易、仅重试失败 | 不撤销已提交项，不笼统成功 |

### 6. UI States

加载：布局预留骨架，后台处理有安全状态轮询（初始1秒、最长5秒、离页暂停）；
空态：无数据/无筛选结果/无权限不同文案；错误：安全行号、可聚焦摘要、行内原因和修复入口；
成功：分别列入账/关联/跳过/失败；禁用：清楚解释原因，保存中禁止误关，网络错误不伪装完成。
状态配图标文字，UI仅消费公共整型枚举，展示label不作为业务判断；动态结果只用一个live区域，
播报完整中文状态和数量，不朗读裸数字编码、不移动焦点。错误提示使用公共异常模板与安全参数，
区分HTTP请求成功和批次/逐条处理成功；到期可重传，不复活已删除来源。

### 7. Responsive and Accessibility

375/768/1440验收，兼顾1024桌面布局；宽屏侧栏，<=900沿用抽屉；窄屏双列变单列。
表格内部滚动、移动行级“更多”保留全部操作，不能用290—340px固定操作列挤满375屏。
关键操作44 CSS px命中区；保存弹窗支持Enter、错误摘要聚焦、Esc/遮罩在保存中禁用。
抽屉焦点限制/归还，路由main聚焦，修复aria-controls实际目标及当前叶语义。
文字>=4.5:1，必要边界/焦点>=3:1；不以颜色区分收支或错误，尊重reduced-motion。

### 8. Design Decisions and Rationale

| Decision | Rationale | Alternatives Considered |
| --- | --- | --- |
| 默认暗色，暂不做明暗切换 | 用户确认，不扩大范围 | 旧浅色保留不符合新需求 |
| 官方主题变量+布局重构 | 兼容Element Plus/弹层/测试护栏 | 深层DOM样式覆盖易碎 |
| 全站代表页先审阅 | 将“个人风格”转成可验收规范 | 全站盲做后再返工 |
| 原有权限与财务语义冻结 | UI不能变业务或隐藏功能 | 删低频功能换简洁不合规 |
| 保留系统字体与低动效 | 中文可读、无外网请求 | 手写字/霓虹/营销模板不适配 |

### 9. UI Acceptance Criteria

以下勾选代表已定义设计准则，不代表运行验收完成：
- [x] 信息层级明确：主要金额/筛选/列表/主操作按页面定义。
- [x] 全站依据同一新提案规范，旧规范保留且优先级已明确。
- [x] 核心导入流程与原操作矩阵可追踪。
- [x] 加载、空、错误、成功、禁用与部分失败已定义。
- [x] 三宽度和表格/抽屉响应规则已定义。
- [x] 键盘、焦点、对比度和状态播报已定义。

视觉验收本身仍待用户审阅四类代表页面与真实浏览器实测，不标通过。

### 10. UI/UX Pro Max Validation

已实际加载技能并运行design-system、一次收窄重试、UX与Vue栈检索，见[研究](<research.md>)。
采用暗色层级/等宽数字/聚焦错误摘要，拒绝两次营销布局、手写字体、默认生成的白弹窗和hover位移。
通过--persist保存到特性目录新命名系统后人工评估改写，不覆盖旧MASTER或页面覆盖。
本轮增量检索live badge count screen reader命中Web可访问状态播报，采用完整语义单live区域；
只更新整型状态消费与错误表达，不重新生成视觉系统，保留已有个人后台暗色提案。
限制：本地检索不是浏览器或用户审阅；没有把“finance”的营销匹配强行当应用架构。

## Phase 0 / Phase 1 Completion and Delivery Gates

Phase0研究与Phase1模型/契约/验证指南已形成；设计选择无未决技术澄清。
2026-11-12 分析修订：补齐分段确认/批次完成判定、停止与取消分离、调整方向持久化、
疑似重复核对动作、过期后历史裁剪、隐私迁移分阶段发布与数据库门禁、20 MiB字节统一、
格式范围收窄为微信XLSX与支付宝CSV；任务清单已追加T083—T093承接。
实施建议顺序：冻结操作/统计基线 → 公共枚举/异常参数库/输入输出与兼容迁移 →
加密/迁移/TLS与共用财务写入 → 解析与批次去重 →
四页设计审阅 → 全站分组迁移及导入联调 → 并发安全/财务/浏览器/隐私发布门禁。
本阶段不启动实施。样例、KMS及证书是必须准备的环境依赖，不从本地秘密文件推测或自动采购。
