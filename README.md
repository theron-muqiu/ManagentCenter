# ManagentCenter 基础后台

前后端分离的基础管理网站，覆盖登录、本人改密、用户资料与启停、管理员重置密码、角色管理、用户角色分配、角色权限分配、操作记录和登录日志。当前工作区另含个人记账 finance 模块。

当前版本：`v2026.12.8`（采用 CalVer 日期版本 `YYYY.M.D`，由根目录 [VERSION](VERSION) 统一维护，变更见 [CHANGELOG.md](CHANGELOG.md)，升版与校验脚本见 [bump_version.py](tools/bump_version.py)）。稳定版本维护在 `main`，日常开发集成在 `develop`。功能开发从 `develop` 创建 `feature/*` 分支，修复使用 `fix/*`，发布使用 `release/*`；生产紧急修复从 `main` 创建 `hotfix/*`，合并后同步回 `develop`。提交说明以中文为主，长期分支不强制推送。

技术栈：Java 21、Spring Boot 3.5.13 / Spring Security 6.5.9、Spring JDBC、Flyway 11.20.2、MySQL 8.4、Redis 7；Vue 3、TypeScript、Element Plus、Chart.js、Vite。接口统一以 `/api` 开头。

## 界面设计

控件优先使用 Element Plus：表格、分页、筛选、日期、菜单树、权限树、抽屉、账号下拉和选项卡均使用官方组件；全局中文、默认尺寸配置。表单控件使用官方默认外观，仅保留页面布局；菜单与权限树可展开、收起，权限父子节点独立勾选。

管理控制台采用深海军蓝导航、浅色工作区与蓝色主操作。登录、工作台、用户/角色、授权弹窗、操作/登录日志及错误页面共用统一视觉规范，详见 [界面设计规范](frontend/design-system/managent-center/MASTER.md)。

工作台根据独立查询权限展示实际用户/角色总数与最近日志，明确区分加载、读取失败、无权限和空数据。快捷入口来自后端授权菜单。列表支持查询、重置和分页；小屏使用抽屉导航，提供键盘焦点限制、Escape关闭、焦点归还及跳到主内容入口。

## 个人记账（finance）

以人工记账为核心，聚焦多钱包、多支付渠道与多维度消费统计：

- **多钱包管理**：支持自定义钱包名称（如银行卡、现金、电子钱包）与初始/当前余额，**允许负余额**（如信用卡、花呗），不影响记账扣款与转出。
- **多支付渠道**：内置微信、支付宝、线下等渠道，支持自定义渠道与启停维护，消费/收入记录关联具体支付渠道。
- **二级类型目录**：支持一级大类与二级子类管理，记账时可单独选用一级分类或精确到二级分类。
- **钱包互转（不计收支）**：独立转账表单，仅需填写转出钱包、转入钱包、金额、时间与备注，联动更新双方余额但不计入收支统计。
- **花销统计面板**：集成钱包走马灯（含净资产与负余额高亮）、收支趋势折线图（支持按日/按周/按月/按年与收支过滤）、支出分类 TOP10 横向条形图、支出分类全类型环形图（基于 Chart.js）与消费最高 TOP10 记录列表，共用统一时间区间筛选。
- **隐私与审计**：商户、备注、账户备注与用户手机号/邮箱均密文入库（AES-256-GCM + AAD），接口默认返回脱敏值，掩码回写被拒绝。

## 契约与工具

- 公共枚举与错误码以 `tools/contracts/catalog/{enums,errors}.json` 为源，生成产物 30 个：
  `python tools/generate_contracts.py`；校验一致：`python tools/generate_contracts.py --check`。
- 版本号同步与校验：`python tools/bump_version.py --today`（或指定版本号）、`python tools/bump_version.py --check`。
- 端到端及校验辅助脚本位于 `tools/`。

## 验证状态

已执行：前端 `vue-tsc --noEmit`、全部 `30` 个测试文件 / `74` 项组件与护栏测试、`vite build`；后端记账规则/渠道/统计测试（`13` 项）、Flyway `V1 + V2` 空库全量建表验证与 `mvn clean package`；以及本地 Docker 容器部署后的浏览器全流程端到端回归。

未执行（不得据此宣称全量合规或达标）：依赖 SCA 扫描、真实 KMS 接入、生产级压测与读屏无障碍实测。

## 项目目录

- `backend/`：后端源码、测试和 Maven 项目定义，保持 Java 约定布局。
- `frontend/`：前端源码、组件测试和 Node 项目定义。
- `deploy/`：集中存放 Dockerfile、Nginx、构建仓库配置、环境及告警模板，见 [部署说明](<deploy/README.md>)。
- `compose.yml`：唯一完整编排入口；`.dockerignore`：根构建上下文白名单。
- `docs/`：本地需求、设计、任务、分析报告及交接资料，见 [结构分析与整理记录](<docs/项目结构分析与整理记录.md>)。
- `frontend/design-system/`：已版本化的界面设计规范。
- `tools/`：与应用运行解耦的辅助工具，见 [工具说明](<tools/README.md>)。

不把 IDE/Agent 配置、真实凭据与构建产物混入运行镜像，不为目录整理重命名业务包、路由或 Flyway 历史。

## 后端目录

后端按业务模块组织：`system` 负责基础管理，`finance` 负责个人记账，`common` 提供通用能力；模块内按职责分层。

```text
com.muqiu.managentcenter/
├── ManagentCenterApplication.java
├── common/                通用响应、错误处理、JSON配置和校验
├── finance/               个人记账：账本、钱包账户、支付渠道、二级分类、交易与分录、统计报表、回收站
└── system/                系统管理模块
    ├── controller/        登录、用户、角色、权限、日志接口
    ├── service/           业务规则、事务及独立日志写入
    ├── repository/        数据库查询与修改
    ├── dto/               接口请求参数
    ├── vo/                接口返回数据
    ├── entity/            内部用户、权限数据
    ├── enums/             系统业务的固定整数枚举
    ├── constants/         预置权限定义
    ├── config/            认证、密码及初始化配置
    ├── security/          Token存储、认证过滤和权限判断
    ├── audit/             日志采集、安全上下文和提交信号
    └── init/              初始管理员及预置权限初始化
```

系统模块测试位于 `backend/src/test/java/com/muqiu/managentcenter/system/`。目录调整不改变接口URL、权限代码、数据库表名或前端页面路由。

## 本地启动

复制 `deploy/.env.example` 为根目录 `.env`，填写独立随机数据库、Redis、初始化管理员密码。不得提交真实凭据。`DB_USERNAME/DB_PASSWORD` 应与 `MYSQL_USER/MYSQL_PASSWORD` 一致。

### 方式一：Docker 全量编排（推荐，无需本机安装 Java/Node）

在仓库根目录执行（Docker Compose 2.20+）：

```sh
# 首次启动会自动构建缺失的镜像；已有镜像直接复用，不重复下载依赖。
docker compose up -d

# 修改源码后重新构建并更新整套服务。
docker compose up -d --build

# 统一查看状态、日志与停止（保留数据卷）。
docker compose ps
docker compose logs --tail=100 backend web
docker compose down
```

Windows 本机没有 Docker 命令时，在 WSL 的仓库根目录执行以上命令。
根目录 `compose.yml` 是唯一完整编排文件，直接管理四个服务，前端和后端都在容器内从源码构建，**无需先在本机运行 Maven、pnpm 或手动准备 jar**。Maven 依赖使用 BuildKit 缓存复用，直接执行 package，不再额外执行 go-offline 拉取报告插件。首次构建仍取决于镜像与依赖下载速度。

编排包含 4 个服务，全部加入固定网段 `172.28.0.0/24`：

| 服务 | 说明 | 宿主机端口（仅回环） |
| --- | --- | --- |
| `web` | nginx + 前端 dist，SPA history 路由回退，`/api` 反代到 `backend:8080` | `${WEB_PORT}`，默认 18080 |
| `backend` | 多阶段 Maven 构建的 Spring Boot 应用，非 root 运行，时区 UTC | `${BACKEND_PORT}`，默认 28080 |
| `mysql` | MySQL 8.4，UTC，`--default-time-zone=+00:00` | `${MYSQL_PORT}`，默认 13316 |
| `redis` | Redis 7 + AOF + 密码认证 | `${REDIS_PORT}`，默认 13379 |

启动顺序由健康检查保证：`mysql`、`redis` 健康后启动 `backend`（就绪信号为 8080 端口可连接，Flyway 迁移完成后才绑定），`backend` 健康后启动 `web`。登录入口是 `http://127.0.0.1:${WEB_PORT}`（默认 18080）；`backend` 端口仅供本机排查，对外访问应走 `web` 的同源代理。

容器内连接串由 `compose.yml` 注入（`DB_URL` 指向 `mysql:3306`、`REDIS_HOST=redis`、`SERVER_ADDRESS=0.0.0.0`），与 `.env` 中供本机原生启动使用的 `127.0.0.1` 连接串互不影响。`web` 容器固定地址 `172.28.0.10`，后端 `TRUSTED_PROXIES` 默认为该地址，避免信任任意来源头，操作/登录日志才能记录真实客户端地址。

数据放在具名卷内，`down` 保留数据，勿随意执行带卷删除参数的命令。只启依赖（后端仍在本机跑）时：

```sh
docker compose up -d mysql redis
```

依赖只监听本机，示例默认 MySQL 13316 / Redis 13379，可用 `.env` 中的 `MYSQL_PORT` / `REDIS_PORT` 调整；MySQL 端口需同时更新 `DB_URL`。当前生成的本地 `.env` 使用13317/13380，避开已有验证容器。如果端口已有服务，请调整配置，勿停止或覆盖现有数据库。

本地编排只监听回环地址并使用纯 HTTP，仅限本机自用；对外部署必须使用 `deploy/nginx/https.conf.example` 的 HTTPS 模板提供同源加密访问，不得直接暴露本编排端口。

### 方式二：本机原生启动（开发调试）

需要 Java 21、Maven 3.9、Node.js 22、pnpm 11。先用上面的 `up -d mysql redis` 起依赖。将 `.env` 的变量注入后端进程：在 Bash/WSL 中可使用 `set -a; source .env; set +a`；PowerShell 使用进程环境变量或 IDE 环境配置。示例文件适用于 Bash，PowerShell 不应直接执行该文件。敏感值不要放入命令参数或终端输出。

```sh
cd backend
mvn spring-boot:run
```

后端默认监听 127.0.0.1:8080。Flyway 自动执行基础管理与记账迁移（当前已合并精简为 `V1__rbac_schema.sql` 与 `V2__finance_schema.sql`）；首次启动初始化固定权限与超级管理员。初始化账号仅创建一次，再次启动不覆盖密码、资料或状态；首次创建管理员必须由环境提供有效初始化密码。账号区分大小写且创建后不可修改。手机号/邮箱选填、不要求唯一，写入时即加密（密文列），接口只返回脱敏值，掩码值不被接受为回写。

另开终端：

```sh
cd frontend
pnpm install --frozen-lockfile
pnpm dev
```

打开终端显示的本地地址，使用配置的管理员账号登录。当前 Vite 将 `/api` 转发到本机 28080；后端默认端口为8080，启动时需将后端端口配置为28080，或修改 `frontend/vite.config.ts` 的代理端口与后端一致。刷新深层页面由开发服务器处理。

## 验证与构建

后端集成测试必须连接专用 `/rbac_test` 数据库和专用 Redis，提供相同 DB、REDIS、AUTH、BOOTSTRAP 环境变量。测试包含事务故障和并发，不可对业务库运行。缺少依赖不会自动跳过。Windows 默认 Java 8 无法构建本项目，需设置 Java 21 或使用 WSL Java 21。

```sh
cd backend
mvn test
mvn -DskipTests package
```

```sh
cd frontend
pnpm test
pnpm build
```

后端产物在 `backend/target/`，前端产物在 `frontend/dist/`。前端构建包含 TypeScript 检查。验证范围为真实数据库/Redis 集成与前端组件测试，不运行浏览器端到端测试。

镜像与编排文件（部署配置集中到 deploy，根目录仅保留编排入口与构建忽略规则）：

| 文件 | 作用 |
| --- | --- |
| [compose.yml](<compose.yml>) | 唯一完整编排文件，四个服务、网络、健康检查、持久化卷 |
| [.dockerignore](<.dockerignore>) | 根构建上下文白名单，排除真实凭据、Agent 配置及本地产物 |
| [后端 Dockerfile](<deploy/backend/Dockerfile>) | Maven → JRE 多阶段构建，缓存依赖、非 root、UTC |
| [Maven 配置](<deploy/backend/maven-settings.xml>) | 容器构建专用仓库镜像配置 |
| [前端 Dockerfile](<deploy/frontend/Dockerfile>) | Node/pnpm → Nginx 多阶段构建 |
| [本地 Nginx 配置](<deploy/nginx/default.conf>) | 同源代理、SPA 回退及安全响应头 |
| [HTTPS 模板](<deploy/nginx/https.conf.example>) | 对外 HTTPS 部署参考，非自动启用 |
| [审计告警模板](<deploy/monitoring/audit-alerts.example.yml>) | 日志平台告警参考，非自动启用 |

单独构建镜像（不启动）：

```sh
docker compose build
```

## 认证、权限与日志

登录返回随机不可解释 Bearer Token；Redis 仅保存 Token 的 SHA-256 键和会话资料，必须配置正数 `AUTH_TOKEN_TTL`，示例为两小时。前端在内存和 sessionStorage 保存凭据，请求只使用 Authorization 头，不使用 JWT、Cookie 或数据库会话表。禁止在 URL 中传递凭据。

改密、重置密码和启用转停用在数据库事务中增加认证版本，使该用户全部旧登录失效；重新启用不会恢复旧 Token。每次请求读取最新用户及角色权限，角色权限并集即时生效；默认拒绝。超级管理员拥有固定全部权限且不可停用。有任意用户关联（含停用用户）的角色不可删除。

两类日志各有独立全平台查看权限。十个关键写接口记录操作历史，登录请求记录登录历史；查询、退出及初始化不采集。事务提交决定成功结果，已提交而响应失败仍记为成功。日志独立事务写入超时为两秒；失败只记安全 `AUDIT_WRITE_FAILED` ERROR，不阻断原业务，不保证零遗漏。历史不依赖当前对象存在，不保存密码、凭据或完整联系方式。示例告警见 `deploy/monitoring/audit-alerts.example.yml`，需接入实际日志平台及告警路由。

## 生产运行配置

`deploy/nginx/https.conf.example` 提供同源 HTTPS、SPA 路由与安全请求头模板。替换域名、证书和路径，将 dist 放入静态目录；后端 8080 仅允许代理访问。代理跨主机时用 `SERVER_ADDRESS` 指定后端私网接口并限制入站来源。应用 `TRUSTED_PROXIES` 只填写连接后端的实际代理精确 IP，未配置时忽略来源头。多层代理需同步代理链策略，不能信任任意客户端头。

Redis 应使用独立实例或账号、私网访问和认证；生产建议 ACL 账号仅授权 `rbac:token:*` 及实际所需 GET/SET/DEL 命令，跨主机链路应通过受控加密网络或 TLS 代理。示例本地依赖启用 AOF，但恢复旧备份可能复活退出过的 Token：**恢复后先暂停认证流量、在恢复实例清空 `rbac:token:*` 命名空间，再开放流量，要求全部重新登录**。使用 SCAN 分批匹配删除，不对共享 Redis 执行 FLUSHALL。所有节点同步时钟并使用 UTC，禁止通过增加 TTL 来绕过恢复步骤。

数据库备份恢复同样应清空认证命名空间，避免认证版本倒退。数据库与 Redis 凭据通过环境或平台密钥服务注入，使用最小权限；保留 Flyway 迁移所需权限或由独立迁移流程执行。运行日志禁止采集请求体、Authorization、完整 Token 和联系人字段。Nginx 示例访问日志排除查询串及请求头；独立请求级错误日志已关闭，监控应使用安全访问状态、后端运行日志与审计写失败告警。

需求、设计、任务与实现记录仅保留在本地 `docs/` 目录，不纳入版本管理。代码已按日期版本规范发布至 `v2026.12.8`，生产部署需另行配置。

## 项目标识

项目名为ManagentCenter，Java包为com.muqiu.managentcenter，启动类为ManagentCenterApplication，后端产物为`managent-center-<VERSION>.jar`（当前 `managent-center-2026.12.8.jar`），前端包为managent-center-frontend。IDE项目及模块名已同步。当前工作区物理目录仍使用原路径；Compose资源标识保留management-control-local以复用已有MySQL/Redis容器和数据卷。
