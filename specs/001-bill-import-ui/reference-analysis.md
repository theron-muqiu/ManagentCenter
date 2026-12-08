# 账单导入参考项目分析

日期2026-11-12。仅下载和静态阅读上游源码，未安装依赖、执行其导入器或传入用户真实账单。
参考项目不是本项目依赖，也不因此引入Beancount、LLM、银行账单或新业务范围。

## 固定版本

- [aqni/beancount-daoru](https://github.com/aqni/beancount-daoru)，main，
  commit `586517421e7c1561d9452531a9ed17d9c298c312`。
- [Xm798/bean-sieve](https://github.com/Xm798/bean-sieve)，master，
  commit `261f54e0908bc64ace8099635a7882504fec0634`。

分析基于上述版本，不以浮动README代替已审查源码。

## beancount-daoru：格式适配和组合规则

源证据：[支付宝适配器](https://github.com/aqni/beancount-daoru/blob/586517421e7c1561d9452531a9ed17d9c298c312/src/beancount_daoru/importers/alipay.py)、
[微信适配器](https://github.com/aqni/beancount-daoru/blob/586517421e7c1561d9452531a9ed17d9c298c312/src/beancount_daoru/importers/wechat.py)、
[读取器](https://github.com/aqni/beancount-daoru/blob/586517421e7c1561d9452531a9ed17d9c298c312/src/beancount_daoru/readers/excel.py)、
[导入编排](https://github.com/aqni/beancount-daoru/blob/586517421e7c1561d9452531a9ed17d9c298c312/src/beancount_daoru/importer.py)。

已确认事实：
- Reader/Parser/Importer分离，先读记录再转中间Transaction，再账户/币种映射；金额Decimal。
- 微信header=17、支付宝header=23（零起点），分别对应已检查用户样本的第18、24行；
  支付宝配置gbk。读取器关闭自动数值识别并strip文本，避免来源编号被浮点化。
- 微信以收支/类型/状态/备注组合处理，不只是单字段；已全额退款原消费仍产生支出，
  单独退款行另有流入，支持充值、提现手续费等细分。
- 支付宝对“不计收支”进一步根据商品说明区分资金转移；部分投资条目明显超出本项目范围。
- 账户映射分来源身份与支付方式两层，缺少映射明确失败。
- 此基类deduplicate实现只标记同日多余Balance断言；不能据此声称其已实现来源交易编号级去重。
- ParserError回写错误元数据时包含record原文，__source__也保存整行；本项目严禁照搬。

采用：读格式/标准化/业务分类/入账分离，显式状态组合表，精确金额与编号文本，账户映射可解释。
不采用：固定表头行作为唯一依据、只依赖原文件名识别、原行明文错误、Python运行时依赖、
Beancount正负号/多分录模型直接映射为本地交易、投资能力、LLM分类或长期原件归档。
支付宝适配器将某些支出+交易关闭仍记负数，与本项目“关闭项不自动入账”的保守规则不同：
保留本项目规则并要求核对，不以第三方实现替代样例证据。

## bean-sieve：对账分层与候选匹配

源证据：[支付宝Provider](https://github.com/Xm798/bean-sieve/blob/261f54e0908bc64ace8099635a7882504fec0634/src/bean_sieve/providers/payment/alipay.py)、
[微信Provider](https://github.com/Xm798/bean-sieve/blob/261f54e0908bc64ace8099635a7882504fec0634/src/bean_sieve/providers/payment/wechat.py)、
[账户解析](https://github.com/Xm798/bean-sieve/blob/261f54e0908bc64ace8099635a7882504fec0634/src/bean_sieve/core/accounts.py)、
[跨账单编排](https://github.com/Xm798/bean-sieve/blob/261f54e0908bc64ace8099635a7882504fec0634/src/bean_sieve/api.py)、
[账本匹配](https://github.com/Xm798/bean-sieve/blob/261f54e0908bc64ace8099635a7882504fec0634/src/bean_sieve/core/sieve.py)。

已确认事实：
- Provider标准化Transaction，后续账户映射、规则、对账、输出分开；金额Decimal。
- 支付宝识别退款号中的星号/下划线后缀并关联原单；关闭原单在检测到退款时可能保留，
  这是上游策略而非本项目自动入账依据，必须先验证平台语义。
- 账户匹配有完整关键字优先等机制，防止零钱与零钱通混淆；银行卡尾号可辅助，但不能独自确定账户。
- 对账有matched/missing/extra和一对一占用候选机制，区别“已手工记录”和“真正缺失”，值得借鉴。
- 跨账单去重偏向直接资金账户记录，使用账户、日期、金额及双方有时间时5分钟窗口；
  该分支存在不严格比较币种/方向、账户为空也可能相等、尾号跨provider回退等风险，不是安全数据库幂等。
- 账本order_id强匹配分支未同时校验金额/币种/账户/日期，不能跨账本裸用编号。
- 银行coverage有重叠账期选择，但微信/支付宝未覆写coverage；不能声称支付平台已具备相同覆盖去重。
- 固定跳表头、行解析异常warning后continue、微信部分未知中性行丢弃、支付宝同秒同卡商品行合并清ID，
  均可能改变输入覆盖与来源追踪，不照搬到本项目。

采用：账户匹配的可解释优先级、一对一候选、退款原单关联思路，所有匹配保留来源证据和理由。
不采用：时间金额接近自动删行、仅尾号认账户、自动合单清编号、未知行静默丢弃、
Beancount金额正负号直接套现有type+正金额模型、明文metadata或自动跨源入账。
跨源相似仍需人工确认LINK；精确来源事件去重由数据库唯一约束保证。
本期无银行账单范围，不因上游有银行支持就新增银行优先对账能力。

## 本项目落地约束

1. 内容表头识别为主，文件扩展与命名仅辅助；格式版本与已验证结构绑定。
2. 支付宝CSV严格编码/引用处理、订单号尾Tab规范化、明确忽略允许的尾空列；
   微信Excel日期/金额按真实类型读取，编号文本不变；来源编号设计至少容纳128字符并做上限校验。
3. 组合规则产出“建议类型/待补原因”，不是直接入账指令；无法确定待核对，不静默吞行。
4. 账户建议依据支付方式，分类建议依据来源分类与既有本地分类，用户确认后才写交易；
   本期不额外承诺持久化自定义规则引擎/管理界面。
5. 去重保持来源事件HMAC唯一约束及事务幂等；相似匹配仅提示。不同支付通道同一真实交易，
   只能在人工明确核对后关联同一记录，不按时间金额自动丢弃。
6. 退款关联原支出；充值/提现/手续费和组合支付不能在当前模型中精确表达时进入待处理，
   不为了兼容参考工具而自动新增多分录、负债、投资或多币种模型。
7. 上游原始字符串在适配边界转换成[公共整型枚举](<contracts/common-contracts.md>)；
   错误用公共数字码、安全行号及受约束提示，隐私全文只允许受控密文存储。
8. 测试从结构规则重新生成虚构样本，不复制真实账单行；覆盖未知组合、双重导入、退款、
   时间金额相同但不同交易、尾Tab编号及类型/状态跨字段冲突。

## 许可与复用边界

beancount-daoru的[LICENSE.txt](https://github.com/aqni/beancount-daoru/blob/586517421e7c1561d9452531a9ed17d9c298c312/LICENSE.txt)
明确MIT；若未来复制实质代码需保留版权及许可，并审查NOTICE和依赖许可。
bean-sieve的[README](https://github.com/Xm798/bean-sieve/blob/261f54e0908bc64ace8099635a7882504fec0634/README.md)
声明MIT，但本次路径搜索未发现独立LICENSE文件；直接复制前还须核对许可文本与版权归属。
当前仅借鉴设计，不复制上游实现，不将README声明视为所有依赖的许可结论。
