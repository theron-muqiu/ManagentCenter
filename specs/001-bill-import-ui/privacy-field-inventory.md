# 隐私字段盘点（T015）

盘点日期 2026-11-19。字段取自实际迁移脚本与代码，不引用参考项目。
本文只描述**现状与处置策略**，不复制任何真实数据。

## 1. 系统账号

| 字段 | 位置 | 现状 | 展示 | 编辑 | 查询 | 导出/备份 |
| --- | --- | --- | --- | --- | --- | --- |
| `sys_user.display_name` | V1 | **明文** | 原样 | 直接编辑 | 仅按 ID | 随备份 |
| `sys_user.phone` | V1 | **明文** | 经 `PrivacyMask.phone` 脱敏（2026-11-19 起，此前是明文返回） | 保留/替换（掩码禁写） | 不支持检索 | 随备份 |
| `sys_user.email` | V1 | **明文** | 经 `PrivacyMask.email` 脱敏（同上） | 保留/替换（掩码禁写） | 不支持检索 | 随备份 |
| `sys_user.password_hash` | V1 | 不可逆摘要 | 永不返回 | 仅重置 | — | 随备份（不可还原） |
| `sys_operation_log.operator_display_name` | V1 | **明文快照** | 原样（审计需要） | 不可编辑 | 按模块/时间 | 随备份 |
| `sys_operation_log.summary` | V1 | JSON，**字段值经过裁剪** | 原样 | 不可编辑 | 按模块/时间 | 随备份 |
| `sys_operation_log.client_ip` / `user_agent` | V1 | **明文** | 原样 | 不可编辑 | 按时间 | 随备份 |
| `sys_login_log.client_ip` / `user_agent` | V1 | **明文** | 原样 | 不可编辑 | 按时间 | 随备份 |

**缺口（未完成）**：`phone`/`email` 仍是明文列，T013/T016/T017 的密文切换尚未落到 sys 侧；
当前只有“接口脱敏 + 拒绝掩码回写”两道防线。

## 2. 记账数据

| 字段 | 位置 | 现状 | 展示 | 编辑 | 查询 | 导出/备份 |
| --- | --- | --- | --- | --- | --- | --- |
| `finance_transaction.merchant` | V2 明文列 / V15 密文列 | **新写入只落密文**，明文列已回填清零 | `PrivacyMask.name` | 缺省保留 / 空清除 / 新值替换；掩码禁写 | 仅显式 `POST /transactions/query`（服务端解密匹配） | 导出 CSV 走脱敏值 |
| `finance_transaction.remark` | 同上 | 同上 | `PrivacyMask.note` | 同上 | 同上 | 同上 |
| `finance_account.name` | V2 | **明文** | 原样 | 直接编辑 | 不支持检索 | 随备份 |
| `finance_account.remark` | V2 | **明文** | 原样 | 直接编辑 | 不支持检索 | 随备份 |
| `finance_category.name` | V2 | 明文（非个人数据） | 原样 | 直接编辑 | 不支持检索 | 随备份 |
| `finance_transaction_entry.amount` | V2 | 数值（非个人标识） | 原样 | 由交易决定 | 聚合 | 随备份 |

## 3. 导入相关

| 字段 | 位置 | 现状 | 展示 | 编辑 | 查询 | 清理 |
| --- | --- | --- | --- | --- | --- | --- |
| `finance_import_item.merchant_cipher` / `remark_cipher` / `source_id_cipher` / `payload_cipher` | V4 | 全部 AEAD 密文（AAD 绑定账本+批次+行号） | 解密后 `PrivacyMask` | 不可编辑 | 不参与检索 | 到期/取消立即清空 |
| `finance_source_registry.external_id_hmac` | V4 | HMAC 盲索引（不可逆） | 不展示 | — | 仅内部去重 | 保留（防重导） |
| `finance_source_registry.external_id_cipher` | V4 | AEAD 密文 | 不展示 | — | — | 随交易清理策略 |
| `finance_import_item.link_reason` | V13 | 明文（人工理由，≤200 字） | 原样 | 仅 LINK 时填写 | 不支持检索 | 到期清空（随预览载荷） |

## 4. 传输与日志

- 敏感接口（导入、认证、用户、角色、交易）强制加密通道：直连 TLS 或**受信代理解析的 https**，否则 403/40320。
- 日志只记录计数、错误码、耗时与 ID，不记录隐私原文；上传接口日志只记文件字节数。
- 错误响应统一公共模板，不包含字段原文或内部异常文本。

## 5. 未完成项（必须与任务状态一致）

1. `sys_user.phone`/`email` 与 `finance_account.remark` 仍为明文列（T016/T017）。
2. 明文列清除（T019）与发布 gate 演练（T080/T081）未执行；gate 当前处于结构就绪阶段。
3. 真实 KMS 供应（T013）未接入，现为 dev 文件密钥且单一密钥版本。
4. 未做导出/备份侧的重新加密与销毁流程（T019）。
