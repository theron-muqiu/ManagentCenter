# ManagentCenter SaaS 基础平台 · 界面设计规范（Architectural Ledger / 曜石精工）

范围：登录、工作台、用户/角色管理、授权弹窗、操作/登录日志、个人花销与账单（finance）、受限/故障页。保留既有 Vue 3 / Element Plus 和后端契约。

技能依据：`autonomous-saas-ui` + `ui-ux-pro-max`（Minimalism & Swiss Style）。

## 视觉方向

采用克制、精密、建筑感的双主题设计体系：
- **Dark 模式（默认）**：深石墨曜石背景（`#0B0D12` / `#13161E`）配静谧钴蓝主操作色（`#6C8CFF`），无多余霓虹光晕与大面积饱和色块，突出等宽数字与信息层级。
- **Light 模式**：瑞士暖白纸面（`#F6F7F9` / `#FFFFFF`）配深炭墨侧栏（`#111318`）与理性深蓝主操作色（`#3B5BDB`）。

### 核心语义 Token

| Token | Light 值 | Dark 值 | 用途 |
| --- | --- | --- | --- |
| `--mc-bg-page` | `#F6F7F9` | `#0B0D12` | 全局工作区底色 |
| `--mc-bg-surface` | `#FFFFFF` | `#13161E` | 卡片、面板、表格容器 |
| `--mc-bg-surface-muted` | `#EEF0F4` | `#1A1E29` | 悬停与骨架底色 |
| `--mc-bg-subtle` | `#F2F4F7` | `#161A24` | 表头、摘要条、次级容器 |
| `--mc-bg-sidebar` | `#111318` | `#0E1118` | 侧栏与登录左栏底色 |
| `--mc-text-primary` | `#0F172A` | `#F1F5F9` | 正文与标题 |
| `--mc-text-muted` | `#475569` | `#94A3B8` | 次级说明文字 |
| `--mc-border` | `#E2E6EE` | `#252B3B` | 卡片与控件分割线 |
| `--mc-accent` | `#3B5BDB` | `#6C8CFF` | 主按钮、当前导航、焦点环 |
| `--mc-income-text` | `#0D9488` | `#2DD4BF` | 成功与收入语义 |
| `--mc-danger-text` | `#DC2626` | `#F87171` | 危险操作、失败与支出语义 |
| `--mc-warning-text` | `#D97706` | `#FBBF24` | 警告语义 |
| `--mc-radius-sm/md/lg` | `8 / 10 / 14 px` | `8 / 10 / 14 px` | 控件 / 次级面板 / 卡片圆角 |

字体：`'Inter', -apple-system, BlinkMacSystemFont, 'Segoe UI', 'PingFang SC', 'Microsoft YaHei', sans-serif`，无外部字体请求。基础字号 `16px`，辅助字号 `14px`（通过 `--el-font-size-base` / `--el-font-size-small` 统一）；数字与金额启用 `font-variant-numeric: tabular-nums`。

## 信息架构与工程护栏

- 导航使用后端菜单，仅展示已授权入口；工作台始终可达。桌面侧栏 `248px`（折叠 `72px`），顶栏 `60px` 毛玻璃，移动端 `ElDrawer` 支持 Escape 关闭与焦点归还。
- 工作台展示按独立查询权限读取的真实总数与最近日志；加载/失败/无权限分开表达，不填充假数据。
- `styles.spec.ts`：禁止通过原生控件标签覆盖 Element Plus 内部元素，`.el-*` 仅允许布局属性（`.navigation-tree` 除外），`html.dark{` 块仅定义 CSS 变量。
- `styles.guard.spec.ts`：除 `src/styles.css` 与 `src/ui/theme.ts` 外，禁止硬编码白色或自定义非 `--mc-`/`--el-` 变量。
- 业务组件严格遵循 Element Plus 默认控件外观与 `AGENTS.md` 四项安全/校验规则。
