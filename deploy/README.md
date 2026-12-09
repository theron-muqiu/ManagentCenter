# 部署目录

仓库根目录的 [compose.yml](<../compose.yml>) 是唯一完整编排文件。请在仓库根执行命令，不在本目录另建第二套编排。

```sh
docker compose up -d
docker compose up -d --build --remove-orphans --wait
docker compose ps
docker compose logs --tail=100 backend
docker compose down
```

- [应用 Dockerfile](<backend/Dockerfile>)：构建 Vue 静态资源和 Spring Boot JAR，运行阶段使用非 root JRE。
- [构建仓库配置](<backend/maven-settings.xml>)：仅构建阶段使用，可通过 MAVEN_MIRROR_URL 构建参数更换镜像源。
- [告警模板](<monitoring/audit-alerts.example.yml>)：需接入实际日志平台，不会自动发送通知。
- [环境模板](<.env.example>)：复制到根目录 .env 后填写独立随机凭据。真实凭据不提交、不进入 Docker 构建上下文。

本地应用通过 `http://localhost:18080` 同源提供页面、静态资源与 `/api`，宿主机端口由 `WEB_PORT` 配置，仅绑定回环地址。`--remove-orphans` 清理旧 `web` 容器，释放原 HTTP 端口。

Compose 项目名仍为 `management-control-local`。日常重启保留 MySQL、Redis 具名卷，禁止用 `down -v` 清理业务数据。复用已有数据库时须使用原隐私密钥，分别挂载 `.dev-secrets/privacy_key` 和 `.dev-secrets/privacy_hmac_key`。首次构建需下载镜像和依赖，普通启动复用已有镜像。

若 WSL 中的构建代理只监听 `127.0.0.1`，且默认容器网络下载依赖超时，可用主机网络完成构建。以下示例使用默认镜像标签 `local`。

```sh
docker build --network host --build-arg HTTP_PROXY --build-arg HTTPS_PROXY \
  -f deploy/backend/Dockerfile -t management-control/backend:local .
docker compose up -d --remove-orphans --wait
```

## 账单导入特性前置（2026-11-19 更新）

- **专用实例**：独立 MySQL 8.4 与 Redis 7，库名须满足既有测试保护（`/rbac_test`），不得连接生产或共享实例。
- **密钥供应（现状）**：本机使用 **开发用密钥文件**（`PRIVACY_*_KEY_FILE` 指向 docker secret 文件），
  AEAD 与 HMAC 用途分离、单一密钥版本。**外部 KMS 工作负载身份尚未接入**，因此不得宣称满足生产密钥要求；
  取钥失败时读写一律拒绝（`KEY_UNAVAILABLE`）。
- **上传边界**：应用配置中单文件上限为 20,971,520 字节，请求上限为 22,020,096 字节，内存阈值等于单文件上限。
- **验证记录**：`tools/e2e_*.py` 与 `tools/run_import_database_test.py` 可重复执行；最近一次结果见
  `docs/requirements/001-bill-import-ui/ai-devlop-implement/实现记录.md`。

## 安全边界（2026-11-19）

- 已完成：交易商户/备注、用户手机号/邮箱、账户备注**密文入库**；接口统一脱敏；掩码回写被拒绝；
  敏感接口强制加密通道；来源盲索引 HMAC 轮换脚本与演练（`FingerprintRotationTest`）。
- 未完成（不得宣称合规）：真实 KMS 接入、明文列清除（T019）与发布 gate 演练（T080/T081）、
  依赖 SCA 扫描（T004）、浏览器端读屏与真实设备视觉验证、性能与可用性报告（T074/T075）。
