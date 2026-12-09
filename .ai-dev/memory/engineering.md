# ManagentCenter 工程规范（L2）

## 规则填写格式

以下每条规则按五字段填写，规则编号在工程、架构、安全规范间保持唯一且稳定：

| 字段 | 内容 |
| --- | --- |
| 规则编号 | 唯一编号（如 `ENG-001`） |
| 约束强度 | `MUST` / `MUST NOT` / `SHOULD` / `MAY`（`SHOULD` 写明偏离条件） |
| 适用范围 | 适用范围 |
| 具体要求 | 明确、可执行的具体限制与指导 |
| 验证方式 | 验证方式 |

## 编码规范

| 字段 | 内容 |
| --- | --- |
| 规则编号 | `ENG-001` |
| 约束强度 | `MUST` |
| 适用范围 | 后端 Java 21 / Spring Boot 3.5 代码（`backend/`） |
| 具体要求 | 全面使用 `jakarta.*` 命名空间，禁止混用 `javax.*`；类名大驼峰、方法与变量小驼峰、常量全大写下划线；依赖注入使用构造器注入（`private final`），禁止字段注入；禁止使用 `Executors` 默认无界线程池，异步执行器必须显式配置核心线程数、队列上限与拒绝策略。 |
| 验证方式 | 代码审查与 `mvn test` 编译及测试验证。 |

| 字段 | 内容 |
| --- | --- |
| 规则编号 | `ENG-002` |
| 约束强度 | `MUST` |
| 适用范围 | 前端 Vue 3 / TypeScript / Element Plus 代码（`frontend/`） |
| 具体要求 | 开启 TypeScript `strict: true`，禁止滥用 `any`；组件统一使用 `<script setup lang="ts">`，`v-for` 必须绑定稳定唯一 `:key` 且禁止与 `v-if` 同元素混用；UI 控件优先使用 Element Plus 官方组件并遵循 `frontend/design-system/managent-center/MASTER.md`；状态仅全局共享数据放入 Pinia，局部状态保留在组件内；生命周期中注册的监听器或定时器必须在卸载时清理。 |
| 验证方式 | 执行 `pnpm typecheck` 与 `pnpm test` 验证类型与组件行为。 |

## 代码质量

| 字段 | 内容 |
| --- | --- |
| 规则编号 | `ENG-003` |
| 约束强度 | `SHOULD` |
| 适用范围 | 前后端所有业务源码 |
| 具体要求 | 禁止复制粘贴重复业务逻辑，同类校验、转换、加解密或状态流转应提取为公共辅助函数或通用组件；函数保持单一职责与浅层嵌套。仅在原型验证或独立测试用例中允许局部重复，合并前须消除。 |
| 验证方式 | 代码走查与变更 diff 检查。 |

## 测试规范

| 字段 | 内容 |
| --- | --- |
| 规则编号 | `ENG-004` |
| 约束强度 | `MUST` |
| 适用范围 | 后端测试、数据库集成测试、前端测试与端到端脚本 |
| 具体要求 | 后端数据库集成测试必须连接专用隔离库（`rbac_test_*`）与专用 Redis，严禁对业务库运行包含事务故障与并发的测试；缺依赖时不得静默跳过。账单导入等关键链路变更须同步验证离线单元测试、数据库集成测试（`python tools/run_import_database_test.py`）、前端组件测试（`pnpm test`）及对应 `tools/e2e_*.py` 脚本。 |
| 验证方式 | 执行 `mvn test`、`python tools/run_import_database_test.py` 与 `pnpm test` 并核对全量通过。 |

## 依赖管理

| 字段 | 内容 |
| --- | --- |
| 规则编号 | `ENG-005` |
| 约束强度 | `MUST` |
| 适用范围 | `backend/pom.xml` 与 `frontend/package.json` |
| 具体要求 | 禁止随意引入未经评审的第三方依赖；新增后端或前端依赖必须明确版本与开源许可证兼容说明（如 `commons-csv`、`poi-ooxml`），前端安装必须使用 `pnpm install --frozen-lockfile` 锁定依赖树；已知存在待执行 SCA 扫描的依赖须记录状态并在发布前补齐。 |
| 验证方式 | 检查 `pom.xml`、`pnpm-lock.yaml` 变更及依赖评审记录。 |

## 错误处理

| 字段 | 内容 |
| --- | --- |
| 规则编号 | `ENG-006` |
| 约束强度 | `MUST` |
| 适用范围 | 后端接口与异步任务异常处理 |
| 具体要求 | 业务异常统一通过 `ApiException` 与公共 `ErrorCode` 抛出，由 `ApiExceptionHandler` / `ApiErrorWriter` 统一输出 `ApiResponse` 结构；异步解析超限返回 HTTP `429` / 错误码 `42920`，幂等键冲突返回 `40920`，复核令牌篡改或失效返回 `40902`。禁止将异常堆栈、SQL 语句或内部路径直接暴露给客户端。 |
| 验证方式 | 接口测试与异常处理器单测验证响应结构与状态码。 |

## 日志规范

| 字段 | 内容 |
| --- | --- |
| 规则编号 | `ENG-007` |
| 约束强度 | `MUST` |
| 适用范围 | 后端运行日志、Nginx 访问日志与审计写入失败告警 |
| 具体要求 | 严禁使用 `System.out` 或 `e.printStackTrace()`；运行日志与 Nginx 访问日志禁止输出密码、完整 Token、`Authorization` 请求头、查询串中的敏感参数、联系人明文或请求体。审计日志独立写入失败时仅记录安全标识 `AUDIT_WRITE_FAILED`（ERROR 级别）以便告警路由捕获，不得阻断原业务。 |
| 验证方式 | 检查日志配置、日志输出点单测及 Nginx 配置模板。 |

## 构建规范

| 字段 | 内容 |
| --- | --- |
| 规则编号 | `ENG-008` |
| 约束强度 | `MUST` |
| 适用范围 | 本地原生构建与 Docker 容器构建 |
| 具体要求 | 原生构建后端必须使用 Java 21 与 Maven 3.9（`mvn -DskipTests package` 产出 `backend/target/managent-center-0.1.0-SNAPSHOT.jar`），前端使用 Node.js 22 与 pnpm 11（`pnpm build` 含 `vue-tsc --noEmit` 检查并产出 `frontend/dist/`）。容器构建统一以根目录 `compose.yml` 与 `.dockerignore` 为唯一入口，后端镜像非 root 运行且使用 UTC 时区，禁止将 `.env`、`.dev-secrets`、IDE/Agent 配置与本地构建产物打入运行镜像。 |
| 验证方式 | 执行 `pnpm build`、`mvn -DskipTests package` 或 `docker compose build` 验证构建通过且镜像内容符合白名单。 |

## 持续集成与交付

| 字段 | 内容 |
| --- | --- |
| 规则编号 | `ENG-009` |
| 约束强度 | `MUST` |
| 适用范围 | Git 分支管理、契约生成校验与发布流程 |
| 具体要求 | 稳定版本维护在 `main`，日常集成在 `develop`，功能/修复/发布/热修分别使用 `feature/*`、`fix/*`、`release/*`、`hotfix/*`，长期分支禁止强制推送。每次涉及枚举或错误码变更时必须执行 `python tools/generate_contracts.py --check` 校验 30 个契约产物一致。自动化 CI 流水线门禁与发布前 Gate 演练（含 SCA 扫描）当前处于**待确认**状态，不得在未完成前宣称已满足生产发布门禁。 |
| 验证方式 | 检查 Git 分支历史、`python tools/generate_contracts.py --check` 退出码为 0。 |

## 文档规范

| 字段 | 内容 |
| --- | --- |
| 规则编号 | `ENG-010` |
| 约束强度 | `MUST` |
| 适用范围 | 项目文档、契约源与本地设计资料 |
| 具体要求 | 公共枚举、错误码、接口规则、环境变量或部署拓扑变更时，必须同步更新 `tools/contracts/catalog/{enums,errors}.json`、`README.md`、`deploy/` 模板及前端/后端实现；需求、设计、任务与实现记录仅维护在本地 `docs/` 目录，不纳入版本管理（`.gitignore` 控制）。 |
| 验证方式 | 变更提交前核对 `README.md`、`tools/contracts/catalog/` 与代码改动是否同步。 |
