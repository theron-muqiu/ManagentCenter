# 部署目录

仓库根目录的 [compose.yml](<../compose.yml>) 是唯一完整编排文件。请在仓库根执行命令，不在本目录另建第二套编排。

```sh
docker compose up -d
docker compose up -d --build
docker compose ps
docker compose logs --tail=100 backend web
docker compose down
```

- [后端 Dockerfile](<backend/Dockerfile>)：从 backend 源码构建，Maven 依赖使用 BuildKit 缓存，非 root JRE 运行。
- [构建仓库配置](<backend/maven-settings.xml>)：仅构建阶段使用，可通过 MAVEN_MIRROR_URL 构建参数更换镜像源。
- [前端 Dockerfile](<frontend/Dockerfile>)：从 frontend 源码构建，Nginx 提供静态资源及 API 反向代理。
- [本地 Nginx 配置](<nginx/default.conf>)：Compose 实际使用，监听宿主机回环端口。
- [HTTPS 模板](<nginx/https.conf.example>)：生产部署参考，必须配置实际域名与证书；不会自动启用。
- [告警模板](<monitoring/audit-alerts.example.yml>)：需接入实际日志平台，不会自动发送通知。
- [环境模板](<.env.example>)：复制到根目录 .env 后填写独立随机凭据。真实凭据不提交、不进入 Docker 构建上下文。

已有项目标识 management-control-local、镜像标签与具名卷保持不变。禁止使用 down -v 或清理数据库卷作为普通重启方式。

首次构建需下载镜像与依赖；普通启动复用已有镜像。重构路径后可先用 docker compose up -d --no-build 验证编排，但这不能替代新镜像构建验证。

## 账单导入特性前置（2026-11-19 更新）

- **专用实例**：独立 MySQL 8.4 与 Redis 7，库名须满足既有测试保护（`/rbac_test`），不得连接生产或共享实例。
- **密钥供应（现状）**：本机使用 **开发用密钥文件**（`PRIVACY_*_KEY_FILE` 指向 docker secret 文件），
  AEAD 与 HMAC 用途分离、单一密钥版本。**外部 KMS 工作负载身份尚未接入**，因此不得宣称满足生产密钥要求；
  取钥失败时读写一律拒绝（`KEY_UNAVAILABLE`）。
- **加密通道（现状）**：本机编排已提供 HTTPS（`deploy/nginx/local-https.conf`，`https://localhost:18443`，
  自签证书），HTTP 入口 `18080` 返回 301。敏感接口（导入、认证、用户、角色、交易）在
  “非直连 TLS 且非受信代理声明 https”时一律 **403/40320** 拒绝，不降级明文。
- **上传边界**：单文件 20,971,520 字节；内存阈值等于该上限，**不落明文临时盘**；
  代理 `client_max_body_size` 需与后端一致（22,020,096）。
- **验证记录**：`tools/e2e_*.py` 与 `tools/run_import_database_test.py` 可重复执行；最近一次结果见
  `docs/requirements/001-bill-import-ui/ai-devlop-implement/实现记录.md`。

## 安全边界（2026-11-19）

- 已完成：交易商户/备注、用户手机号/邮箱、账户备注**密文入库**；接口统一脱敏；掩码回写被拒绝；
  敏感接口强制加密通道；来源盲索引 HMAC 轮换脚本与演练（`FingerprintRotationTest`）。
- 未完成（不得宣称合规）：真实 KMS 接入、明文列清除（T019）与发布 gate 演练（T080/T081）、
  依赖 SCA 扫描（T004）、浏览器端读屏与真实设备视觉验证、性能与可用性报告（T074/T075）。
