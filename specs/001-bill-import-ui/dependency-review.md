# 依赖评审（T004）

日期 2026-11-12。版本取自 Maven Central 元数据（2026-11-12 查询），**未执行 SCA/漏洞扫描**；
在完成 SCA 与许可证复核前不得据此宣称“已核验安全版本”。

| 依赖 | 版本 | 用途 | 许可证 | 状态 |
| --- | --- | --- | --- | --- |
| org.apache.commons:commons-csv | 1.14.1 | CSV 严格解析（引号/多行/CRLF） | Apache-2.0 | 已加入 pom，待 SCA |
| org.apache.poi:poi-ooxml | 6.0.0 | XLSX event/SAX 读取 | Apache-2.0 | 已加入 pom，待 SCA |

说明：

- POI 6.0.0 为当前 release；需确认其传递依赖（log4j-api、xmlbeans、commons-compress 等）
  与 Spring Boot 3.5 管理版本无冲突，实施时用 `mvn dependency:tree` 复核。
- 不引入 Python/Beancount/LLM 运行时依赖；参考项目仅借鉴设计（见 reference-analysis）。
- `beansieve` 仅在 README/pyproject 声明 MIT，仓库快照未见独立 LICENSE 全文；
  本项目不复制其代码，若将来复制须先补齐许可与版权声明核查。

## SCA 与复核清单（未完成）

1. 使用组织认可的 SCA 工具对 backend 全依赖扫描并记录 CVE 阈值与结论。
2. 复核 POI 6.0.0 的已知反序列化/XXE 风险配置（禁用外部实体、宏与外部链接）。
3. 校验 commons-csv 与 POI 许可证文本随发行物要求。
4. 若 SCA 不可用，必须在交付说明标注“未执行”，不得以版本新为由宣称安全。

## 依赖树复核（2026-11-19 实测）

`mvn dependency:tree -Dincludes="org.apache.commons:commons-csv,org.apache.poi,org.apache.xmlbeans,org.apache.commons:commons-compress"` 实际输出：

```
+- org.apache.commons:commons-csv:jar:1.14.1:compile
\- org.apache.poi:poi-ooxml:jar:6.0.0:compile
   +- org.apache.poi:poi:jar:6.0.0:compile
   +- org.apache.poi:poi-ooxml-lite:jar:6.0.0:compile
   +- org.apache.xmlbeans:xmlbeans:jar:5.4.1:compile
   \- org.apache.commons:commons-compress:jar:1.28.0:compile
```

结论：两个直接依赖版本与 pom 一致，传递依赖没有出现同一构件的多版本并存（无版本仲裁冲突）。
运行时已采取的风险收敛措施：

- POI 读取前先做 ZIP 结构与展开量检查，拒绝宏（`vbaProject`）、外部链接（`xl/externalLinks/`）、
  展开炸弹与伪装文件（见 `BillFileSafetyTest` 8 项）。
- 解析只在受限执行器（2 并行 / 队列 20）中运行，超限返回 429/42920。

**仍未执行 SCA**：本环境没有组织认可的扫描工具，未做 CVE 扫描，因此 T004 不勾选；
不得以“版本较新”宣称安全版本。
