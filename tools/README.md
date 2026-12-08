# 辅助工具

[灵感淬炼预设](<idea-expander-preset/package.json>) 是本地 DSH 预设包，不是前端或后端依赖，不参与 Compose 构建。

目录由仓库根移动至 tools/idea-expander-preset；若外部工具曾以旧绝对路径注册此包，需要在该工具中更新引用。本次不修改 DSH 全局插件设置，不删除这个辅助包。
