# 安全验证清单（T076）

执行日期：2026-11-19。**本文按“有证据/无证据”逐项标记，缺证据的项一律不得视为合规通过。**

## 1. 证据充分的项

| 检查项 | 结论 | 证据 |
| --- | --- | --- |
| 密文篡改被拒 | 通过 | `PrivacyCipherTest.tamperedCiphertextIsRejected`、`envelopeVersionAndKeyVersionAreRecordedAndChecked`、`unknownKeyVersionFailsClosedInsteadOfDecrypting` |
| 密文入库、明文列为空 | 通过 | `PrivacyBoundaryIntegrationTest`（交易/用户/账户三类），开发库实测 `plaintext_rows=0` |
| 回填幂等与可解密核验 | 通过 | `PrivacyBoundaryIntegrationTest.backfillVerificationCoversTransactionsUsersAndAccountRemarks`（含“篡改一字节 → 核验 false”） |
| 掩码禁写 | 通过 | `e2e_privacy_masked`（`maskedWriteback=40001`）、`FinanceSupport.optionalPrivateText` 断言 |
| 跨账本不可读 | 通过 | `PrivacyBoundaryIntegrationTest.crossBookReadIsNotFound`、`e2e_import_acceptance`（新用户 `total=0`） |
| TLS 伪造头被拒 | 通过 | `SecureChannelIntegrationTest`（不可信来源伪造 `X-Forwarded-Proto` → 403/40320） |
| 明文通道不降级 | 通过 | 同上（无 TLS 信号 → 403/40320，响应 `no-store`） |
| 上传不落明文临时盘 | 通过 | `UploadBufferPolicyTest`（阈值 = 单文件上限） |
| 24 小时到期与取消清理 | 通过 | `ImportCleanupIntegrationTest`、`ImportParseFailureTest` 过期/取消用例 |
| 来源墓碑与重导阻断 | 通过 | `RecycleBinRegistryIntegrationTest`、`ImportSourceTombstoneTest` |
| 公共枚举/异常码一致性 | 通过 | `PublicCatalogTest`、`PublicContractIntegrationTest`、`generate_contracts.py --check`（30 文件） |
| 分页/批量语义边界 | 通过 | 分页 `size` 上限 100、批量 500 上限、`e2e_import_capacity`（整批拒绝） |
| 导入不泄露隐私到响应 | 通过 | `e2e_import_check`（`first_masked` 字段均为脱敏值） |

## 2. 无证据 / 未执行（不得标合规）

| 检查项 | 状态 | 缺口 |
| --- | --- | --- |
| **KMS 断开拒绝** | **未执行** | 当前为 dev 密钥文件供应，没有真实 KMS，无法演练“KMS 不可用 → 读写拒绝” |
| **密文备份/日志原文检查** | **部分** | 运行日志实测：`docker compose logs` 最近 300 行中匹配样例商户/单号/备注的次数为 **0**；仍未做备份文件与代理缓冲盘抓取检查 |
| **客户端存储检查** | **未执行** | 无浏览器自动化，未核查 Token/缓存中是否残留隐私值 |
| **40903 兼容发布演练** | **未执行** | 未做旧前端 + 新后端的兼容发布演练 |
| **证书校验失败演练** | **未执行** | 未用错误证书/过期证书验证客户端拒绝 |
| **跨主机内部链路加密** | **未执行** | 本机编排为单机 docker，未验证跨主机 TLS |
| **生产明文列清除（T019）** | **未执行** | gate 未推进到清除阶段 |
| **发布 gate 演练（T080/T081）** | **未执行** | 未在专用库演练“未回填时清列必须失败” |

## 3. 结论

- 应用层已有多项真实证据（加密、脱敏、通道、清理、去重、契约）。
- **不满足“所有适用宪章项有证据”**：KMS、客户端存储、兼容发布演练、明文清列、跨主机链路均无证据。
- 因此**不得**对外宣称“隐私安全验证通过”，只能宣称上表第 1 节列出的项已通过。

## 4. 后续执行建议

1. 接入 KMS 后补“断开/篡改/权限不足”三类演练，并记录拒绝码。
2. 用浏览器自动化（或人工）核查 localStorage / IndexedDB / Service Worker 中的敏感残留。
3. 在专用库演练 gate 推进与清列失败，再执行一次真实清列与回退。
4. 旧前端 + 新后端各跑一次主流程，验证 40903 引导复核的兼容性。
