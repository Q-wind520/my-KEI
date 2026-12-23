# 交接：下一次实现会话从这里开始

> 更新时间：2026-12-23。当前阶段：**实现中**。项目已有可构建、可运行的 Forge 1.20.1 客户端模组：M0–M2 核心、全能三阶段（Plan 1/2/3）与实测后 play 能力补齐已实现，**253 个 JUnit 测试全部通过**。M5 脚本沙箱尚未开始，M6 仅完成发布基础；标签 `v2.0.ef08419` 已推送到远端并触发 release workflow（发布结果以 GitHub Actions 为准）。
>
> 2026-12-23 之前的详细实现/实机验证日志已归档到 [`docs/archive/HANDOFF-2026-12-23.md`](archive/HANDOFF-2026-12-23.md) 与 [`docs/archive/ROADMAP-2026-12-23.md`](archive/ROADMAP-2026-12-23.md)；归档索引见 [`docs/archive/README.md`](archive/README.md)。

## 当前状态速览

| 项目 | 当前值 |
| --- | --- |
| 项目名 / 模组 ID / 包名 | `my-KEI` / `mykei` / `top.qwind.mykei` |
| 许可证 | GPL-3.0（`LICENSE`）；内含 Droid Sans Fallback（Apache-2.0，见 `THIRD_PARTY_NOTICES.md`） |
| 平台 | Minecraft 1.20.1，Forge 47.4.28，Java 17，纯客户端模组 |
| 默认 LLM | DeepSeek（`https://api.deepseek.com`，`deepseek-flash`），兼容任意 OpenAI 格式端点（非流式） |
| 本地模组版本 | `gradle.properties` 中 `mod_version=1.0.0`；发布标签格式 `v<major>.<minor>.<fingerprint>[-pre/-rc...]` |
| 最新标签 | `v2.0.ef08419`（指向 `main` 的 `ef08419`；release workflow 会按标签版本构建并创建 GitHub Release） |
| 测试 | 253 个 JUnit 测试通过（`JAVA_HOME=/usr/lib/jvm/zulu-17.0.20.1-jdk ./gradlew --no-daemon test`） |
| 已注册工具 | 55 个（见下） |
| 权限 | `observe` / `play` / `operator`；具体确认策略见下 |
| 当前阶段 | M0–M2 核心 + M3/M4 核心已完成（含直连合成、扩展存储访问、代码块复制按钮、无固定工具轮数上限）；M5 未开始；M6 部分完成；待用户重启 Monifactory 复测新工具 |

## 文档入口

1. [`README.md`](../README.md) — 产品定位与能力概览。**由用户本人维护，改动前先询问用户，不要覆盖。**
2. [`docs/DESIGN.md`](DESIGN.md) — 现行设计（架构、工具层、权限、设置、已实现能力、已知边界）。
3. [`docs/ROADMAP.md`](ROADMAP.md) — 路线图与各里程碑现状/剩余事项。
4. [`docs/PRIOR_ART.md`](PRIOR_ART.md) — 2026-12-20 调研快照（历史背景，不代表新进展）。
5. [`docs/archive/`](archive/README.md) — 历史计划、设计、HANDOFF/ROADMAP 快照（归档不维护）。

## 构建与测试

```bash
cd /home/qwind/Projects/my-KEI
export JAVA_HOME=/usr/lib/jvm/zulu-17.0.20.1-jdk   # shell 默认 Java 25 不兼容 Gradle 8.8
./gradlew --no-daemon test
./gradlew --no-daemon build
```

- 构建产物：`build/libs/mykei-1.0.0.jar`（版本由 `mod_version` 决定；发布标签用 `-Pmod_version=...` 覆盖）。
- 测试实例部署位置：`/home/qwind/.minecraft/versions/my-KEI-Test/mods/mykei-0.1.0.jar`（文件名是历史部署名，当前内容为构建出的 `mykei-1.0.0.jar`；重新部署后重启游戏）。
- 运行测试时避免向日志/控制台打印 API Key；测试夹具与仓库中不要写入真实密钥。

## 已实现工具（`KeiService` 共 55 个）

- **基础/世界（OBSERVE）**：`game.state`、`player.state`、`player.inventory`、`settings.get`、`gui.screen`、`screen.screenshot`、`world.scan`
- **知识/日志/配置（OBSERVE）**：`items.search`、`items.info`、`recipes.lookup`、`recipes.usage`、`recipes.craftable`、`mods.list`、`quests.search`、`quests.chapters`、`quests.chapter`、`quests.progress`、`logs.tail`、`logs.search`、`config.read`
- **网络搜索**：`web.search`（始终需要确认；可本次会话允许；不受 `confirmWrites=false` 影响）
- **命令/设置/配置写入（OPERATOR）**：`command.run`（支持单 `command` 或 `commands` 1–16 条一次确认顺序执行）、`settings.set`、`settings.rollback`、`config.list`、`config.write`（forge 值模式 / raw 文件模式）
- **直接交互（PLAY）**：`block.use`、`block.use_many`、`block.mine`、`item.use`、`entity.interact`、`entity.attack`、`inventory.select`、`inventory.move`、`inventory.craft`（直连真实配方合成：2×2 随身、3×3 自动使用 4 格内工作台，支持有序/无序、返还物、批量与整批原子写入）、`container.read`（OBSERVE）、`container.take`、`container.put`、`container.take_all`、`container.put_all`（同时支持原版 `Container` 与 Forge `IItemHandler` 方块，覆盖精妙存储等模组容器）、`chat.send`
- **扩展存储（OBSERVE/PLAY）**：`storage.list`、`storage.read`（OBSERVE）；`storage.take`、`storage.put`、`storage.take_all`、`storage.put_all`（PLAY 写）。Provider 化：Curios 槽位（读取/装备/卸下）、Sophisticated Backpacks（反射能力包装读取世界 SavedData 内容）、ToolBelt（反射 BeltFinder/ToolBeltInventory 并同步客户端）、通用随身物品 `ForgeCapabilities.ITEM_HANDLER`；`player.inventory` 附带 `curios` 与 `storages` 摘要。
- **移动/视角（PLAY）**：`player.move_to`（安全 A* 寻路，同步客户端，不改视角）、`player.look_at`、`player.rotate`
- **回退界面输入（PLAY）**：`input.mouse_move`、`input.click`、`input.key`、`input.scroll`、`input.text`

## 确认与安全规则

- **OPERATOR 级工具**（`command.run`、`config.write`、`settings.set`、`settings.rollback`）：默认每次单独确认，禁止“本次会话允许”，不受 `confirmWrites` 开关影响。
- **全部接受（`ALLOW_ALL`）**：所有权限级别的确认卡（含覆盖层）都有「全部接受」按钮；点击后本会话后续所有确认（含 operator/ALWAYS 工具）直接跳过、无需二次确认；新建/切换/删除会话时清除。
- **PLAY 级写工具**：`confirmWrites=true` 时逐次确认并支持一次验证后“本次会话允许”，即使当前权限为 `operator` 也一样；`confirmWrites=false` 时跳过 PLAY 写确认。
- **ALWAYS 工具**（`web.search`）：默认始终需要确认，可本次会话允许，即使 `confirmWrites=false`；「全部接受」同样可跳过其后续确认。
- `command.run` 仅在私人单人环境（integrated server 存在、在线玩家数 == 1、未暂停）执行；LAN 有其他玩家/多人拒绝。
- 直接交互默认不隐式改视角/移动；需要移动或视角时显式使用 `player.move_to` / `player.look_at` / `player.rotate`。
- 写操作前要求 KEI OS 可见（关闭时自动重开）；`/kei stop`、UI Stop、`Esc`/关闭 KEI OS（动作进行中）、真实键鼠输入均可取消动作。
- 审计日志、日志/配置/错误/预览统一脱敏；`mykei-client.toml` 不可被工具写入；API Key 不进入仓库、日志或对话。

## 已知限制 / 尚未实现

- **M1 剩余**：OpenAI 客户端尚未实现流式输出；会话重命名未实现（只能新建/切换/删除）。工具调用默认不限制轮数（`maxToolRounds=0`），仅靠 UI 停止/取消与单次请求超时保护；如需安全上限可把配置改为正整数。
- **M2 剩余**：配方只接原版 `RecipeManager`，EMI/GTCEu/KubeJS 自定义配方未接入；工作台有序配方槽位被扁平化；FTB Quests 任务书文本解析与可选客户端同步进度 provider 已完成（`quests.progress`/进度字段；不依赖打开任务书页面）；其他任务书模组需新增 `QuestProgressProvider`，未知时只能定义/截图兜底；`recipes.lookup` 展示仍为扁平化槽位，但 `inventory.craft` 用真实 `CraftingRecipe` 对象模拟（支持 GT `StrictShapedRecipe` 等自定义有序配方）；`web.search` 没有独立启用开关，靠确认门禁控制。i18n 已覆盖 `en_us`/`zh_cn`/`ru_ru`（键集合与格式占位符一致性测试）；Markdown 已支持 GFM 管道表格（`KeiScreen` 表格布局/换行/对齐/滚动/按消息内容缓存，解析含块级边界/反斜杠转义/窄宽内边距修正）与独立围栏代码块卡片（语言标签 + 复制按钮，点击写入剪贴板并显示「已复制」）；右侧栏为 `1/2/3` 互斥 tab 按钮轨（再次点击当前 tab 隐藏内容栏并扩大聊天区）；状态/玩家/系统均为独立小卡片，上下文带进度条/模型上限，缓存命中率无进度条，系统页含现实时间，溢出可滚轮滚动；「全部接受」生效时顶栏有可点击撤销提示，审计含 `approval` 来源。
- **M3/M4 剩余与边界**：直连合成已实现（`inventory.craft`）；特殊配方（修理/烟花等 `isSpecial()` 配方）、模组机器自定义 GUI 仍依赖回退层（有限支持）；`input.scroll`/`input.text` 仅 fake 单测，未实机验证；容器 `input.click` 未支持 Shift 快速移动/拖拽/模组自定义 `slotClicked`；`input.mouse_move` 对普通控件的 hover 可能需下一次点击/渲染才更新；模组自定义 Screen 兼容性尽力而为。隐藏存储可扩展更多 `PlayerStorageProvider`；未暴露标准 `IItemHandler` 的模组方块仍只能走 GUI 回退。
- **尚未实机复验**：`inventory.craft`（含 3×3 工作台 4 格判定、GT 工具返还物/耐久、批量合成）、`storage.list/read/take/put/take_all/put_all`（Curios、精妙背包、ToolBelt）、`container.*` 的 `IItemHandler` 分支（精妙存储）、代码块复制按钮与 2026-12-22 新增移动/批量工具目前等待用户重启 Monifactory 后实机复测（已部署新 jar）。
- **其他未实机补测**：`entity.interact`/`entity.attack`、存活模式挖掘耗时、保护事件/LAN 拒绝、`input.scroll`/`input.text`。
- **M5**：Rhino 脚本沙箱未开始。
- **M6**：本地 MCP/HTTP、多人服务端 companion、角色扮演/角色卡、更多配方/任务集成未开始。
- **已知实现边界**（详见 `DESIGN.md` 5.8.3）：`settings.get`/`config.list` 在极低 `maxResultChars`（如 500）下固定字段仍可能超限；`CommandService.success` 仅表示语法解析成功，运行期返回 0 需结合 `result/output` 判断；回退 2 秒工具活动窗内手动切屏可能被识别为工具发起；Forge 备份 manifest 会保留模式敏感旧值以便回滚（仅本地）；轮次平均值/KV 命中率为当前进程累计，重启后从 0 开始（上下文长度与来源从 append-only 日志实时计算）。

## 本机环境与注意事项

- 项目目录：`/home/qwind/Projects/my-KEI`，分支 `main`，远端 `origin` = `https://github.com/Q-wind520/my-KEI.git`；当前工作区有未提交的测试精简与文档整理改动，提交前先 `git status`。
- 纯净测试实例：`/home/qwind/.minecraft/versions/my-KEI-Test`（Forge 47.4.28；已装 Create/Farmer's Delight/Mekanism/Waystones/Balm 用于模组物品教学验证；`my-KEI-Test` 的当前配置为 `apiProvider=deepseek`、`defaultPermission=operator`、`confirmWrites=false`、`maxToolRounds=0`、`webSearchMaxResults=5`、`themeColor=#8FB8FF`、`fontId=default`、`fontSize=100`、`uiOpacity=40`；配置文件中的 API Key 为用户私有，**绝不要复制到仓库/日志/对话**）。
- 测试存档 `New World` 在人工测试中被修改过（部分泥土房、513 个钻石从箱子移入玩家背包、玩家位置变动），**不要未经询问重置**。
- 目标整合包实例：`/home/qwind/.minecraft/versions/Monifactory`（1.20.1 Forge 47.4.28，221 模组，含 FTB Quests/EMI/GTCEu/KubeJS；兼容性冒烟使用独立副本 `/tmp/opencode/Monifactory-KEI-Test`，不要污染原实例；如文件已清理需重建副本）。
- HMCL：`/home/qwind/Applications/HMCL-3.16.4.sh`；`my-KEI-Test` 通过 `versions/my-KEI-Test/.hmcl/config/instance-game-settings.json` 覆盖 `runningDirectory` 实现版本隔离。
- 显示环境：COSMIC rootless XWayland 曾崩溃，当前使用 `DISPLAY=:1` 下的 rootful XWayland；HMCL/JavaFX 与 Minecraft 1.20.1 LWJGL 需要 X11。若要恢复 rootless XWayland 需重启 COSMIC 会话/重新登录（用户此前暂缓）。
- 推送网络：`github.com` 在当前环境可能被 `/etc/hosts` 黑洞化，且 `gh.qwind.top` 重写可能 429/522；已验证可用 Clash 代理 `127.0.0.1:7897` 并绕过重写：
  `git -c url.https://gh.qwind.top/https://github.com/.insteadOf=https://never.invalid/ -c http.proxy=http://127.0.0.1:7897 push origin main`（推送 tag 同理）。
- 临时辅助脚本/截图位于 `/tmp/opencode/`，不属于仓库，不保证长期保留。

## 下一步建议

1. 请用户重启 Monifactory 复验 `inventory.craft`、`storage.*`、`container.*` 模组容器与代码块复制按钮；如反射桥接在真实同步/存档数据上有偏差，按实机返回修正 provider。
2. 做 Monifactory 独立副本兼容性冒烟（重点验证 221 模组环境启动、`Shift+F8` 与 AURA 共存、配方/任务读取与工具调用）。
3. 在 GitHub 确认 `v2.0.ef08419` 的 Release 构建与产物；如需要再决定下一个 tag。
4. 之后按 `ROADMAP.md` 推进 M5 Rhino 脚本沙箱、M3 剩余动作与 M6 扩展。

## 历史记录

完整的历史决策、实施/审查/实机验证记录已归档：

- [`docs/archive/HANDOFF-2026-12-23.md`](archive/HANDOFF-2026-12-23.md)（旧 HANDOFF 原文）
- [`docs/archive/ROADMAP-2026-12-23.md`](archive/ROADMAP-2026-12-23.md)（旧 ROADMAP 原文）
- [`docs/archive/plans/`](archive/plans/)（M0、M1/M2、全能 Plan 1/2/3 已完成实施计划）
- [`docs/archive/specs/2026-12-22-omnipotence-design.md`](archive/specs/2026-12-22-omnipotence-design.md)（全能设计及实测后修订说明）
