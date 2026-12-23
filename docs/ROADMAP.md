# my-KEI 路线图

> 更新时间：2026-12-23。当前阶段：**实现中**。M0–M2 核心、全能三阶段（Plan 1/2/3）及实测后 play 能力补齐已完成，**253 个 JUnit 测试通过**；M3/M4 核心已实现但仍有剩余项，M5 未开始，M6 仅完成打包/发布基础（标签 `v2.0.ef08419` 已推送并触发 release workflow，发布结果以 GitHub Actions 为准）。
>
> 历史里程碑日志与详细实机验证记录已归档到 [`docs/archive/ROADMAP-2026-12-23.md`](archive/ROADMAP-2026-12-23.md)；当前交接见 [`docs/HANDOFF.md`](HANDOFF.md)，现行设计见 [`docs/DESIGN.md`](DESIGN.md)。

## 状态总览

| 里程碑 | 状态 | 说明 |
| --- | --- | --- |
| M0 脚手架 | 已完成（2026-12-20） | Forge 1.20.1 工程、配置、`/kei`、`Shift+F8`、空白 KEI OS |
| M1 KEI OS + Agent 循环 | 核心已完成 | 聊天/会话/设置页/Markdown/侧栏/非流式 OpenAI/tool loop/Registry 已实现；流式输出、会话重命名未实现 |
| M2 知识索引与只读工具 | 核心已完成 | 物品/配方/任务/模组/日志/配置/截图/搜索已实现；EMI/GTCEu/KubeJS 配方与 FTB 进度 API 未接 |
| M3 玩家动作与接管 | 部分完成 | 直接交互、移动/视角、批量操作、直连合成 `inventory.craft`、扩展存储访问、回退键鼠与取消/HUD 已实现；特殊配方/机器 GUI 与完整接管模式未实现 |
| M4 设置与配置修改 | 核心已完成（2026-12-22） | `settings.set/rollback`、`config.list/write`、备份/回滚/脱敏/保护已实现 |
| M5 脚本沙箱 | 未开始 | Rhino 沙箱 JS 尚未引入 |
| M6 扩展 | 未开始/部分 | MCP/HTTP、服务端 companion、角色扮演等未开始；release workflow、许可证与发布标签基础已有 |

## M0 — 项目脚手架（已完成，2026-12-20）

- 用 Forge MDK 1.20.1（Forge 47.4.28，Java 17）建立 Gradle 工程
- `modId = mykei`，显示名 `my-KEI`，包名 `top.qwind.mykei`，许可证 GPL-3.0（`LICENSE`）
- `config/mykei-client.toml`（`apiProvider` / `apiUrl` / `apiKey` / `model` / 权限 / 确认 / 轮数 / 搜索 / 主题字体等）
- 注册客户端命令 `/kei` 与 `Shift+F8` 快捷键，打开 `KeiScreen`（`KEI OS`）
- 验证：纯净 Forge 实例 `my-KEI-Test` 中 `/kei` 与 `Shift+F8` 可打开/关闭界面，不崩溃、不影响模组加载；Monifactory 中与 AURA 的 F8 冲突仍待独立副本冒烟确认

## M1 — KEI OS UI + Agent 循环（核心已完成）

- 已完成：`KEI OS` 实时聊天、输入/Send/Stop、工具调用摘要、权限确认卡片、会话新建/切换/删除与 append-only JSONL 持久化、会话全量历史重放、i18n（`en_us`/`zh_cn`/`ru_ru`）、Markdown 子集渲染、右侧状态/玩家/系统资源卡片、设置页（API / 权限 / 外观字体 / 关于赞助）
- 已完成：OpenAI 兼容客户端（DeepSeek 默认，**非流式**）、tool-calling 循环、Tool Registry（权限/确认/审计/截断）、`/kei stop`、截图与自身 UI 隔离
- 已完成验证：`my-KEI-Test` 中 mock LLM 与真实 DeepSeek 均验证提问 → 调用真实工具 → 基于真实数据回答；中文 UI、append-only 前缀逐字节一致
- 剩余：流式输出、会话重命名

## M2 — 知识索引与只读工具（核心已完成）

- 已完成：异步物品/模组/配方/任务书索引；中英文分词/别名检索；`world.scan`、`gui.screen`、`screen.screenshot`、`items.search/info`、`recipes.lookup/usage/craftable`、`mods.list`、`quests.search/chapters/chapter`、`logs.tail/search`、`config.read`、`web.search`
- 已完成：FTB Quests 任务书 lenient SNBT 解析（分组/章节/标题/描述/任务/奖励/依赖），支持章节分页；任务书与物品 tooltip 已在 Monifactory 独立副本验证
- 已完成：网络搜索默认 Bing RSS，兼容 HTML 并在失败/不相关时回退 RSS，结果相关性过滤；始终需确认
- 剩余/边界：配方仅接 `RecipeManager`，EMI/GTCEu/KubeJS 自定义配方未接入；工作台有序配方槽位被扁平化；FTB Quests 玩家进度 API 未接（目前只读任务定义）；`web.search` 无独立启用开关，靠确认门禁控制
- 验收：agent 对 Monifactory 的任务、物品、配方问题能基于真实数据回答；不把全量索引发给模型

## M3 — 玩家动作与接管模式（部分完成）

- 已完成：`block.use` / `block.use_many` / `block.mine`、`item.use`、`entity.interact` / `entity.attack`、`inventory.select` / `inventory.move` / `inventory.craft`、`container.read/take/put/take_all/put_all`（Container + IItemHandler）、`storage.list/read/take/put/take_all/put_all`（Curios/精妙背包/ToolBelt/通用物品 IItemHandler）、`chat.send`、`player.move_to` / `look_at` / `rotate`
- 已完成：私人单人门禁、触及/视线/原版与 Forge 事件校验、每 tick 调度、取消/超时/ABORT 清理、动作 HUD、`/kei stop` / Esc / 真实输入打断；确认覆盖层、结构化读屏、`screen.screenshot(include_screen)`、`input.mouse_move/click/key/scroll/text` 回退层与 `FallbackSession` 自动恢复
- 未完成：特殊合成配方与模组自定义机器 GUI 操作（仍依赖回退层，兼容性有限）；完整“接管模式”体验未作为独立模式实现（移动用 `player.move_to` 寻路/传送，非物理按键行走）；未暴露标准 `IItemHandler` 的模组容器需要新增 provider
- 待实机补测：2026-12-22 新增的 `player.move_to/look_at/rotate`、`block.use_many`、`container.take_all/put_all`、`command.run.commands` 目前只有单测；`entity.interact/attack`、存活模式挖掘耗时、保护事件/LAN 拒绝、`input.scroll/text` 未逐一实机验证
- 验收：完成“走到某处 / 挖几块 / 打开箱子拿东西 / 合成一组物品 / 从背包/腰带/饰品存取物品”已可用；特殊配方与自定义机器 GUI 仍依赖回退

## M4 — 设置与配置修改（核心已完成，2026-12-22）

- 已完成：`settings.get/set/rollback`、`config.list`、`config.write`（`mode=forge` / `mode=raw`）、`command.run`（OPERATOR，私人单人 level 4，支持批量 `commands`）
- 已完成：游戏选项读写（`Options`/`OptionsAccess`、`OptionSpec` 校验、按键冲突提示）、Forge ModConfig 读写、raw 配置文件（拒绝越界/符号链接/`mykei-client.toml`/`.tmp`/敏感值/无效 JSON·TOML/超限）
- 已完成：`mykei/backups/<id>/manifest.json` 备份、diff、失败自动回滚、保留最近 50 份、敏感键脱敏
- 验收：可安全修改视距/音量/画质/模组配置并回滚，不泄露 API Key

## M5 — 脚本沙箱（未开始）

- 引入 Rhino，`ClassShutter` 全拒绝，屏蔽 Java/文件/网络/反射/线程
- 注入 `kei.call(tool, args)` / `kei.log` / `kei.sleep(ticks)` 等白名单 API
- 工具：`script.write`、`script.run`、`script.stop`、`script.list`
- 调度：跨 tick 协作式执行、超时、工具调用次数上限、输出上限、取消
- 安全测试：逃逸用例、死循环、超时、权限越权（脚本不能绕过 operator 限制）

## M6 — 扩展（后续，部分基础已有）

- 本地 MCP/HTTP 出口（默认关闭，`127.0.0.1` + token，复用 Tool Registry 与权限）
- 服务端 companion（多人服务器工具/权限校验）
- 更完善的配方/任务集成（EMI、GTCEu、KubeJS）、记忆/摘要、更多模型
- 角色扮演 / 角色卡（README 规划，待实现，具体形式后续设计；不使用 Blue Archive 官方素材）
- 打包发布基础已具备：release workflow（标签格式 `v<major>.<minor>.<fingerprint>[-pre/-rc...]`）、许可证与 THIRD_PARTY_NOTICES、标签 `v2.0.ef08419`；README 由用户本人维护，使用文档仍待完善

## 非目标清单（防止范围膨胀）

- 不做通用脚本 IDE / 完整编程语言
- 不做云端中转、不内置免费 Key
- 不在第一版做多版本/多加载器
- 不做绕过服务器权限的隐蔽功能
