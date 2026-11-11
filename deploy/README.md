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

## 安全边界

当前本机 HTTP 配置不满足仓库“敏感接口必须加密传输”的完整要求，不能用于对外发布；HTTPS 模板存在不等于已启用 HTTPS。现存手机号/邮箱的加密入库、服务端脱敏和 Token 持久化问题需独立修复。本次目录整理不修改数据模型、迁移历史及认证机制，也不宣称完成上述安全整改。
