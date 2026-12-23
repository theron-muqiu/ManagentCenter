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

## 登录报文加密配置

RSA 私钥是必需的运行时配置，与数据库隐私密钥无关。开发时在仓库外创建仅当前用户可读的目录，并在执行 Compose 或 Maven 的同一 Shell 中注入：

```sh
umask 077
mkdir -p "$HOME/.managementcenter-crypto"
openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out "$HOME/.managementcenter-crypto/api-rsa.pem"
openssl pkey -in "$HOME/.managementcenter-crypto/api-rsa.pem" -pubout -out "$HOME/.managementcenter-crypto/api-rsa-public.pem"
export API_CRYPTO_PRIVATE_KEY_PKCS8_BASE64="$(openssl pkcs8 -topk8 -nocrypt -in "$HOME/.managementcenter-crypto/api-rsa.pem" -outform DER | openssl base64 -A)"
docker compose config --quiet
```

- `API_CRYPTO_PRIVATE_KEY_PKCS8_BASE64` 是标准 Base64 编码的 **PKCS#8 DER**，不是 PEM 文本，也不是已加密的私钥。生产应由秘密管理系统在运行时注入，不写入 `.env`、构建参数或前端；禁止输出完整 Compose 配置、容器环境或密钥原文。`API_CRYPTO_REPLAY_MAX_ENTRIES` 可选，默认 `10000`。
- 公钥接口由私钥推导并输出 **SPKI PEM**；前端页内缓存 60 秒。轮换时更换注入值并重启后端，旧页面请刷新后重新提交。单实例判重不跨副本或重启。前后端一起更新，登录不接受旧版明文协议。
- Java 与 Web Crypto 对齐：RSA-2048 OAEP，主哈希与 MGF1 均为 SHA-256、空 label；AES-256-GCM 为 12 字节 IV、16 字节标签和 UTF-8 AAD，线上统一使用标准带填充 Base64。同一交换内响应复用请求 AES，但 IV 的方向位相反，HTTP 状态也参与响应认证。完整字节格式见[接口设计](../docs/requirements/XQ20261209-001/ai-devlop-plan/接口设计.md#4-v1-线上编码与认证元数据)。
- 用受控 HTTPS 测试环境和合成账号验收：确认登录请求体、`encrypt-key` 请求头为 Base64 密文，业务响应无 `encrypt-key`；在同一实例的有效时间窗内重复提交同一测试报文，预期第二次返回 `409 / 40924`。检查浏览器只按既有规则保存访问 Token，不保存 AES。对外仍必须用 HTTPS；本地回环 HTTP 只支持开发，不代表 HTTPS 抓包验收。

### 加密相关文件

| 文件 | 职责 |
|---|---|
| [ApiEncrypt](../backend/src/main/java/com/muqiu/managentcenter/common/crypto/ApiEncrypt.java) | 标记加密接口，可单独启用响应加密 |
| [ApiCrypto](../backend/src/main/java/com/muqiu/managentcenter/common/crypto/ApiCrypto.java)、[ApiCryptoKeys](../backend/src/main/java/com/muqiu/managentcenter/common/crypto/ApiCryptoKeys.java) | 实现 RSA-OAEP、AES-GCM 和 Base64；启动时加载私钥并导出公钥 |
| [PublicKeyController](../backend/src/main/java/com/muqiu/managentcenter/common/crypto/PublicKeyController.java) | 公开 SPKI 公钥，不公开私钥 |
| [ApiCryptoInterceptor](../backend/src/main/java/com/muqiu/managentcenter/common/crypto/ApiCryptoInterceptor.java)、[ApiCryptoMvcConfiguration](../backend/src/main/java/com/muqiu/managentcenter/common/crypto/ApiCryptoMvcConfiguration.java) | 识别标记、检查请求头和路由，注册专用 JSON 读取器 |
| [ApiCryptoRequestAdvice](../backend/src/main/java/com/muqiu/managentcenter/common/crypto/ApiCryptoRequestAdvice.java)、[NonceReplayGuard](../backend/src/main/java/com/muqiu/managentcenter/common/crypto/NonceReplayGuard.java) | 在业务对象绑定前解密、验证完整性并原子判重 |
| [ApiCryptoResponseAdvice](../backend/src/main/java/com/muqiu/managentcenter/common/crypto/ApiCryptoResponseAdvice.java) | 使用本次请求密钥加密响应，不写出业务明文作为失败回退 |
| [apiCrypto](../frontend/src/api/apiCrypto.ts)、[encryptedHttp](../frontend/src/api/encryptedHttp.ts) | Web Crypto 加解密、公钥缓存、axios 专用拦截和交换状态清理 |
| [application.yml](../backend/src/main/resources/application.yml)、[compose.yml](../compose.yml) | 仅引用运行时私钥变量及防重放容量设置 |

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
