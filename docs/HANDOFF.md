# 交接：下一次实现会话从这里开始

本仓库目前处于 **设计阶段（v0.0.0）**，没有任何实现代码或构建脚本。本文件给下一次实现会话（新的 agent 会话）提供上下文与起步清单。

## 已确定的决策

| 项目 | 决策 |
| --- | --- |
| 项目名 / 显示名 | `my-KEI` |
| 模组 ID | `mykei` |
| Java 包名 | `top.qwind.mykei` |
| 许可证 | GPL-3.0（`LICENSE` 使用 GPLv3 全文，M0 添加） |
| 游戏内指令 | `/kei`（客户端命令，打开玩家侧 UI） |
| UI 形态 | 游戏内自带 Screen 覆盖层；**agent 看不到自己的 UI**（不进入上下文，截图需排除） |
| UI 名称 / 呼出方式 | `KEI OS`；`/kei` 客户端命令或 `Shift+F8`（Forge `KeyMapping`：`KeyModifier.SHIFT` + F8，`KeyConflictContext.IN_GAME`；需验证与 AURA 的 F8 不冲突） |
| 产品特性（README，用户本人维护） | 全知（含用户允许时的网络搜索）、全能（待实现）、角色扮演/角色卡（待实现） |
| 架构路线 | C：模组内完整 agent 循环 + 统一 Tool Registry + MCP-ready 出口（MCP 本身后续阶段再做） |
| 平台 | Minecraft 1.20.1，Forge 47.x，Java 17 |
| 首个目标 | Monifactory（1.20.1 Forge 47.4.28，单人） |
| 默认 LLM | DeepSeek（OpenAI 兼容，`https://api.deepseek.com`，`deepseek-flash`），可换其他兼容端点/Ollama |
| 权限 | `observe` / `play` / `operator`；默认 `observe`，写操作逐次确认 + 审计日志 + 备份回滚 |
| 脚本 | Rhino 沙箱 JS，只允许白名单工具 API；无 Java/文件/网络/反射 |
| 设置修改 | 游戏选项 + Forge 模组配置；读取→diff→备份→确认→应用→验证→回滚 |
| 当前阶段 | M0–M2 + 全能三阶段 + 实测后 play 能力补齐（移动/视角/批量/确认效率）已实现；217 单测通过；待用户复测与 Monifactory 兼容性冒烟/发布 |

## 必读文档

1. `README.md` — 项目定位与能力概览
2. `docs/DESIGN.md` — 完整设计（架构、工具层、权限、脚本、设置、风险、决策记录）
3. `docs/ROADMAP.md` — M0–M6 阶段与验收标准
4. `docs/PRIOR_ART.md` — 现有模组调研与借鉴点（避免重复踩坑）

## 已确认决策（2026-12-20 实现规划会话）

1. **Java 包名**：`top.qwind.mykei`
2. **许可证**：GPL-3.0（`LICENSE` 使用 GPLv3 全文，M0 添加；不得复制 ARR / MIT / Apache 项目代码）
3. **默认权限**：`observe`
4. **写操作确认**：逐次确认（后续可切换“本次会话允许”，`operator` 永不默认自动批准）
5. **产品说明来源**：`README.md` 由用户本人撰写，是产品愿景与特性的权威来源（`KEI OS`、`/kei` 或 `Shift+F8`、实时对话与会话管理、允许时网络搜索、全能/角色扮演待实现）；不要覆盖，改动前先问用户。

## 仍待对应阶段决定

1. **脚本引擎（M5）**：确认 Rhino；若需要现代 ES 特性再评估 GraalJS。
2. **UI 风格（M1）**：`KEI OS` 极简深色 / Blue Archive 风格灵感（不使用官方素材）/ 其它？
3. **配方接入（M2）**：Monifactory 使用 EMI + GTCEu Modern；需要验证 EMI API / GTCEu recipe API / KubeJS 数据中哪条最稳。
4. **紧急停止快捷键（M3）**：避开整合包已占用键（G、J、K、N、M、B、V、R、F8 等已被占用；实现前检查 `options.txt`）。
5. **角色卡/角色扮演（M6）**：具体形式（角色卡格式、人格预设等）到 M6 前再定；不使用 Blue Archive 官方素材。

## 环境信息（本机）

- 项目目录：`/home/qwind/Projects/my-KEI`（本地 git 仓库，默认分支 `main`，尚未关联 GitHub 远程）
- 纯净 Forge 测试实例（用户指定，M0 起使用）：`/home/qwind/.minecraft/versions/my-KEI-Test`（Minecraft 1.20.1 + Forge 47.4.28，独立 `mods/`、`config/`、`logs/`；原仅装 `mods/mykei-*.jar`，2026-12-21 起另装 Create/Farmer's Delight/Mekanism/Waystones/Balm 用于模组物品教学验证；不要把测试 jar 装进 Monifactory 原实例，兼容性实测使用独立副本）
- 目标整合包实例（后续兼容性验证）：`/home/qwind/.minecraft/versions/Monifactory`
  - Minecraft 1.20.1，Forge 47.4.28，Java 17（`/usr/lib/jvm/zulu-17.0.20.1-jdk/bin/java`）
  - 注意：shell 默认 `java` 是 Java 25，运行 Gradle 必须显式 `JAVA_HOME=/usr/lib/jvm/zulu-17.0.20.1-jdk`（MDK 内置 Gradle 8.8）
  - 220+ 模组（Monifactory Beta 0.14.1），含 FTB Quests、EMI、KubeJS、CurseForge 模组等
  - 任务书已被本地汉化为简体中文（`config/ftbquests/quests/chapters/*.snbt`），可用于任务检索测试
- 启动器：HMCL（`/home/qwind/Applications/HMCL-3.16.4.sh`，桌面入口 `~/.local/share/applications/hmcl.desktop`）
- 输入法：fcitx5，已清空 `AltTriggerKeys` 的 `Shift_L`，避免游戏内 Shift 下蹲触发输入法
- 参考用的游戏内助手：AURA 已安装在 `mods/aiassistant-forge-1.20.1-1.1.0.jar`，配置文件 `config/aiassistant-client.toml` 里有用户的 DeepSeek API Key（**不要把 Key 复制到仓库、日志或测试夹具中；测试 `my-KEI` 时建议暂时移除/禁用 AURA 或使用独立配置**）；`options.txt` 中 AURA 占用 F8，M0 冒烟验证需确认 `Shift+F8` 不会误触 AURA
- 用户机器上有本地 Ollama（`qwen35-4b:latest`、`phi4-mini:latest`，`http://127.0.0.1:11434`），但 4B 模型质量/速度一般，测试可选用。

## 下一次会话的起步清单

1. 阅读上述四份文档与 M0 实施计划：`docs/superpowers/plans/2026-12-20-m0-scaffold.md`（已确认执行方式后再动手）。
2. 按计划从 **M0** 开始：
   - 用 Forge MDK 1.20.1-47.4.28 建 Gradle 工程（Java 17），`modId=mykei`、包名 `top.qwind.mykei`
   - 注册 `/kei` 客户端命令 + 空白 `KeiScreen`
   - 配置 `config/mykei-client.toml` 与脱敏工具
   - 验证在 Monifactory 实例可启动、不崩溃
3. 再按 M1→M2→… 推进（每个里程碑单独写计划）；每阶段完成更新 ROADMAP、HANDOFF 与 README 状态（注意：当前 `README.md` 有用户未提交改动，勿覆盖或擅自提交）。
4. 实现时遵循既有工程习惯：先写测试/验收脚本（工具 schema、权限、脚本沙箱、SNBT 解析等可单测；游戏交互可用 Forge GameTest 或手动验收清单），保持提交小步清晰。
5. 不要在实现阶段重新纠结命名（已定 `my-KEI` / `mykei` / `/kei`）。

## 本次会话（2026-12-20）做过的事

- 与用户完成了命名与方向讨论：`my-KEI`（Blue Archive Kei 致敬）、`/kei`、游戏内 UI、agent 看不到自己的 UI。
- 调研了 AURA、mcAI、Allay Guide、MineSystem、Synapse、mc-blockpilot、PackMind、MCPMCP、NeuroBridge、Allay、MineDeck 等方案（详见 `docs/PRIOR_ART.md`）。
- 在 `~/Projects/my-KEI` 初始化本地 git 仓库并写入 README / 设计 / 路线图 / 调研 / 交接文档。
- **没有写任何实现代码或构建文件**；没有创建 GitHub 远程仓库（如需要请用户确认后 `gh repo create Q-wind520/my-KEI ...` 并推送）。

## 规划会话（2026-12-20 后续）

- 确认最终决策：Java 包名 `top.qwind.mykei`、许可证 GPL-3.0、默认权限 `observe`、写操作逐次确认。
- 用户更新 `README.md`（用户本人撰写）：新增 `KEI OS`、`/kei` 或 `Shift+F8`、实时对话与会话管理、允许时网络搜索、全能/角色扮演待实现；设计/路线图/M0 计划已同步这些内容，README 本身未改动。
- 更新 `docs/DESIGN.md`、`docs/ROADMAP.md`、`docs/HANDOFF.md`，并编写 M0 实施计划 `docs/superpowers/plans/2026-12-20-m0-scaffold.md`。
- 仍未写任何实现代码或构建文件；尚未创建 GitHub 远程仓库（如需要请用户确认后 `gh repo create Q-wind520/my-KEI ...` 并推送）。

## 当前实现状态（2026-12-20）

- M0：Forge 1.20.1-47.4.28 工程、`LICENSE`（GPL-3.0）、客户端配置、`/kei` 命令、`Shift+F8` 快捷键、`KEI OS` 空屏已验收。
- M1：`KEI OS` 聊天 UI（会话列表/新建/切换/删除、输入框、Send/Stop、工具调用摘要、权限确认卡片“Allow once / Allow session / Deny”）、append-only 会话持久化 `mykei/chats/<id>.jsonl`（首行 session 头 + 后续消息事件只追加不改写；模型上下文按顺序重放全部 user/assistant 历史，不截断）、OpenAI 兼容客户端（DeepSeek 默认，非流式）、tool-calling 循环、Tool Registry（权限/确认/审计/截断）、基线与知识类只读工具已实现。UI 文案与按键名称已接入 `assets/mykei/lang/zh_cn.json` / `en_us.json`，跟随客户端语言显示（`my-KEI-Test` 当前设为 `zh_cn`）。
- M2（全知核心）：20 个工具已接入 `KeiService`：`game.state`、`player.state`、`player.inventory`、`settings.get`、`gui.screen`、`screen.screenshot`、`world.scan`、`items.search`、`items.info`、`recipes.lookup`、`recipes.usage`、`recipes.craftable`、`mods.list`、`quests.search`、`quests.chapters`、`quests.chapter`、`logs.tail`、`logs.search`、`config.read`、`web.search`；搜索支持中英文二元组/ID/标签；日志/配置脱敏与路径越界拒绝；`web.search` 必须确认（可本次会话允许）。
- 已知限制：OpenAI 客户端尚未流式显示；配方接入目前基于 `RecipeManager`（EMI/GTCEu 自定义配方在 Monifactory 中需进一步接入），工作台有序配方的槽位位置被扁平化（复杂摆位以 EMI/JEI 为准）；FTB 任务书已结构化解析 `config/ftbquests/quests`（章节分组/标题/描述/任务/奖励/依赖），支持 `quests.search`/`quests.chapters`/`quests.chapter`，但尚无玩家任务进度 API；`web.search` 默认使用 Bing RSS（`https://cn.bing.com/search?format=rss&q=%s`），兼容旧 HTML 模板并在结果不相关/失败时自动尝试 Bing RSS 与 `cn/www` 主机，不相关结果会被拒绝；Markdown 渲染为常用子集（暂不支持表格、图片、脚注等）；`screen.screenshot` 捕获当前世界 + HUD 画面（在屏幕绘制前截帧，排除 KEI OS 覆盖层）并以 `image_url` 发送给支持视觉的模型（`deepseek-flash` 已实测支持图片输入）；会话重命名留待后续；全能回退层（Plan 3）已完成（见下）；部分实机补测项（entity 工具、存活挖掘耗时、保护事件/LAN 拒绝、input.scroll/text）待做；轮次平均值/KV 命中率统计为当前进程内累计（上下文长度与来源从 append-only 会话日志实时计算，重启游戏后平均值从 0 重新累计）。
- 测试：217 个 JUnit 测试全部通过（`JAVA_HOME=/usr/lib/jvm/zulu-17.0.20.1-jdk ./gradlew --no-daemon test`）。纯净 Forge `my-KEI-Test` 实机验证（mock LLM + 真实 DeepSeek）：真实问题触发 `player.state` / `recipes.lookup` / `world.scan` / `player.inventory` / `items.info`（中文别名）/ `recipes.usage` / `items.search` / `mods.list` / `gui.screen`（返回 own_ui）/ `settings.get` / `logs.tail` / `config.read` / `quests.search` / `web.search`（确认后联网）并基于真实结果回答。复查发现的问题已修复：确认/停止竞态与线程中断、确认卡片显示实际参数、JSON/多格式配置脱敏、错误体边界 Key 脱敏、历史 tool_calls 名称清洗、索引构建移出客户端线程、双语言物品名索引、web 结果上限。`zh_cn` 客户端实测中文 UI 正常；append-only 会话日志第二回合追加后旧前缀逐字节一致（6→9 行）。
- UI 主题与右侧边栏（2026-12-21）：强调色 `#FDA1A0`；右侧边栏实时显示状态栏（上下文 482 tokens、KV 缓存命中率 89.9%（5760/6404）、平均 102.8 tok/s・2.7 s・TTFT 646 ms・1 轮、上下文来源 对话 2（你 1 / KEI 1）・工具 3・系统提示）、玩家实时状态（生命/护甲/饱食、背包/手持、位置/维度/朝向/视角）与游戏资源占用（FPS/TPS/在线人数、CPU/GPU/系统内存/Java 堆）；OpenAI 兼容客户端解析 `usage` 用量（DeepSeek cache hit/miss 与 OpenAI cached tokens 兼容）。
- 侧栏交互与 Markdown（2026-12-21）：右侧三张卡片（状态栏 / 玩家实时状态 / 游戏资源占用）可分别点击标题展开或收起，带 `▾`/`▸` 指示、彩色左边条与卡片边框，折叠状态静态保留；信息按标签/数值/风险等级用粉、青、绿、琥珀、淡紫、蓝、橙、紫、红分色，KV 命中率带彩色进度条。聊天消息内置 `MarkdownRenderer` 支持标题、粗体、斜体、删除线、行内代码、链接、列表、引用、代码块与分隔线；截图 `/tmp/opencode/markdown-answer.png`、折叠验证 `/tmp/opencode/cards-collapsed-test.png`。真实 DeepSeek 实测侧栏显示 551 tokens、KV 命中率 89.7%、75.6 tok/s、4.8s、TTFT 1813ms、1 轮。
- KEI OS 设置页（2026-12-21）：
  - 新增 `KeiSettingsScreen`（左侧栏“设置”按钮进入，Esc/返回回到 KEI OS），分为 API / 主题与字体 / 关于与赞助 三页；所有文案接入 `en_us`/`zh_cn`。
  - API：`KeiConfig` 新增 `apiProvider`（deepseek/openai）并在客户端配置加载时缓存 `ModConfig`，保存时用 `ForgeConfigSpec` `.set()` + `ModConfig.save()` 写入 `mykei-client.toml`；DeepSeek 预设仅填 Key（URL/Model 固定为默认值），OpenAI 兼容格式填写 URL/Key/Model 并校验；API Key 输入框默认掩码，可切换显示。`OpenAiClient` 改为每次请求从 Supplier 读取 URL/Key/Model，`KeiChatController` 在发送时检查当前 Key，因此保存后无需重启即可生效；旧配置若无 `apiProvider` 但已有自定义 URL/Model 会自动识别为 OpenAI 兼容。
  - 主题与字体：`themeColor`（默认 `#FDA1A0`）支持 8 个预设色和 `#RRGGBB` 自定义；`fontSize`（80-140，界面预设 85/100/115/130%）对所有 KEI OS 自绘文字/换行/行高生效；`fontId`（default/droid）切换默认 Minecraft 字体与模组内置 `assets/mykei/font/droid_sans_fallback.ttf`（Droid Sans Fallback，Apache-2.0，`assets/mykei/font/ui_sans.json` 定义 `mykei:ui_sans` 字体），文字通过 `Style.withFont` 应用；`THIRD_PARTY_NOTICES.md` 与资源内 license 文件保留许可；资源包仍可覆盖 Minecraft 全局默认字体。
  - 关于与赞助：显示版本（读取 mod 版本）、简介、作者、GPL-3.0/Apache-2.0 许可说明、Ko-fi（`ko-fi.com/qwqwind520`）和 GitHub 仓库按钮。
  - 验证：纯净测试实例实机验证设置页布局、DeepSeek/OpenAI 兼容切换、保存写入配置、主题色/字体/字号实时生效并持久化（测试后恢复默认配置），截图 `/tmp/opencode/settings-page-api.png`、`/tmp/opencode/settings-page-appearance.png`、`/tmp/opencode/settings-font-droid.png`、`/tmp/opencode/settings-theme-blue-large.png`、`/tmp/opencode/settings-about.png`、`/tmp/opencode/settings-openai-tab.png`；新增 `KeiColorsTest`、`OpenAiClient` 动态配置测试、`KeiChatController` 动态 API Key 测试，92 个单测全部通过。
- 全能底座 Plan 1（2026-12-22，设计见 `docs/superpowers/specs/2026-12-22-omnipotence-design.md`，计划 `docs/superpowers/plans/2026-12-22-omnipotence-core-command-settings.md`）：
  - 权限与确认：`KeiConfig.permissionLevel()/updatePermission/updateConfirmWrites`；控制器每次工具调用解析当前权限；设置页新增第 4 个“权限”页签（observe/play/operator、operator 警告、确认开关，保存即生效）；`ToolRegistry` 确认策略区分 NORMAL/ALWAYS：`web.search` 强制确认不受 `confirmWrites=false` 影响，operator 工具逐次确认且忽略会话允许；确认卡片显示脱敏 preview 与 operator 警告并隐藏“本次会话允许”；审计增加 `preview`。`ToolContext`/`ActionController`/`ActionGate` 支持取消令牌；`ClientActionGate` 要求写操作时 KEI OS 可见（未打开自动重开），`KeiActionHud` 顶部横幅显示执行中动作；`/kei stop` 客户端命令、UI Stop、Esc/关闭 KEI OS 与 KEI OS 外真实输入可取消动作；只读回合可后台继续。
  - 命令：`command.run`（OPERATOR、逐次确认）经 `IntegratedServerBridge` 在私人单人 integrated server（`SingleplayerGuard`：存在且在线玩家数 == 1、未暂停）执行，以玩家身份 `createCommandSourceStack().withSource(collector).withPermission(4)` 调用 `Commands.performPrefixedCommand`，返回 `{command,result,output,truncated,success}`；多人/LAN 有其他玩家时报错。
  - 设置/配置：`MinecraftOptionsAccess` 覆盖主要 Options 与全部 keyMappings/音量/语言（`OptionSpec` 校验，`ObfuscationReflectionHelper` 访问私有字段，apply 模式 live/reload/restart，guiScale/全屏/语言/按键刷新）；`settings.get` 追加完整 `options`/`catalog`；`SettingsManager` 统一备份（`mykei/backups/<id>/manifest.json`，保留 50 份）与回滚、失败自动回滚；`SettingsSetTool`、`SettingsRollbackTool`；`MinecraftForgeConfigAccess` 枚举 `ConfigTracker` 加载的 ForgeConfigSpec `ConfigValue`（敏感键 `***`，按旧值类型转换 bool/int/long/double/string/enum/list，`set`+`save` 读回验证）；`RawConfigService` 仅 `config/` 下普通文件，拒绝 `mykei-client.toml`/`.tmp`/越界/符号链接/超 128KB/旧或新内容含敏感值/无效 JSON·TOML，备份 + diff + 原子写 + 回滚（新建文件回滚删除）；`ConfigListTool`、`ConfigWriteTool`（mode=forge/raw）；系统提示追加命令/设置/敏感保护规则。
  - 实机验证（my-KEI-Test，:99 Xvfb，mock OpenAI 兼容本地服务）：权限页切 operator 实时写配置并显示“权限：管理员”，operator 确认卡显示原文/警告且无会话按钮；`/give @s minecraft:diamond 1` 成功（返回中文输出与进度提示，背包 7→8 格），无效命令返回错误，拒绝与 60s 超时拒绝不执行；`settings.set renderDistance 12→20` 写 options.txt，rollback 恢复 12，越界 99 拒绝；`config.list` create 值正确且 mykei apiKey 显示 `***`；`config.write forge` 修改 create `worldgen.disableWorldGen` false→true 并 rollback，raw 新建/回滚删除/无效 JSON/敏感文件/`mykei-client.toml` 全部符合预期；`/kei stop` 于慢模型回合后显示“（已停止）”；只读回合关闭 KEI OS 后写确认自动重开 KEI OS（拒绝后审计 confirmed=false）；修复实机发现的两处问题（`config.list` 输出 ConfigValue 对象而非值；确认卡片与聊天文字重叠——聊天裁剪至卡片上方）。
  - 验证后恢复测试实例 `config/mykei-client.toml` 原内容（`apiProvider=deepseek`、`defaultPermission=observe`、`confirmWrites=true`，不保留 mock 配置；原文件 API Key 为空）与 options.txt/create-common.toml 原值；测试备份保留在 `my-KEI-Test/mykei/backups/`；截图 `/tmp/opencode/omnipotence-plan1-*.png`。
- 全能直接交互 Plan 2（2026-12-22，计划 `docs/superpowers/plans/2026-12-22-omnipotence-direct-interaction.md`）：
  - 新增 `ServerActionScheduler`（纯 Java 每 tick 等待队列 + `ServerTickHook`）、`ReachCheck`、`ServerActionSupport`（Context/触及/视线/`resolveHit` 自动选面）、`ActionArgs`；`BlockActions`/`ServerBlockActions`（`block.use` 原版 `useItemOn`；`block.mine` `handleBlockBreakAction` START/ABORT + 60s 调度等待 + `ObfuscationReflectionHelper` 读取 `isDestroyingBlock` 拒绝保护事件拦截，不发 `destroyBlock` 绕过；`item.use` 可选 holdTicks 跨 tick 使用/释放）；`BlockUseTool`/`BlockMineTool`/`ItemUseTool`。
  - `EntityActions`/`ServerEntityActions`（触及/视线、`interactOn`、攻击冷却+`attack`+`swing`+重置冷却）、`EntityInteractTool`/`EntityAttackTool`；`world.scan` 实体增加 `entityId`。
  - `InventorySlotMap`（36→3 头盔、37→2 胸甲、38→1 护腿、39→0 靴子、40 副手）、`PlayerInventoryAccess`、`ServerInventoryActions`（select 客户端设置+`ServerboundSetCarriedItemPacket`，单人/多人可用；move 私人单人、护甲槽可装备检查、合并/拆分/整组交换、`broadcastChanges`）、`ServerContainerActions`（仅 `Container` 方块实体；read 最多 64 槽截断；take/put 遵循 `canTakeItem`/`canPlaceItem`/堆叠/目标槽，先算后写；`setChanged`+`broadcastChanges`）、`ClientChatActions`；对应 6 个工具与 `player.inventory` 数字 slot/region。
  - `KeiPrompt` 加入直接交互优先、不转视角、private singleplayer/触及/视线/非 Container 如实报错、chat 与 command 区分、取消不重试规则；`KeiService` 注册全部工具。
  - 验证：单测 167 个通过（新增 `ServerActionSchedulerTest`、`ReachCheckTest`、`ActionArgsTest`、`BlockToolsTest`、`EntityToolsTest`、`InventorySlotMapTest`、`InventoryContainerChatToolsTest` 等）。实机 `my-KEI-Test`（Xvfb :99，mock LLM，operator）验证 `block.mine` 破坏石头且 yaw/pitch/位置前后完全一致、`container.read/put/take` 对箱子不打开 GUI 完成取放、`inventory.select/move`、`chat.send`；错误坐标返回可读错误不产生副作用。`entity.interact/attack`、存活模式挖掘耗时/保护事件拦截与 LAN 拒绝仅由单测/实现路径覆盖（未逐一实机）；测试后恢复 `mykei-client.toml` 原值（deepseek/observe/confirmWrites=true）与测试世界（移除测试箱子）。
- 全能回退层 Plan 3（2026-12-22，计划 `docs/superpowers/plans/2026-12-22-omnipotence-fallback-input.md`）：
  - `ConfirmationOverlayLayout`（纯 Java 布局）+ `KeiConfirmationOverlay` + `KeiClientEvents` ScreenEvent 订阅：非 KEI Screen 上覆盖层（operator 警告、仅本次允许/拒绝，不替换界面）；所有鼠标/键盘/字符/滚轮事件取消；记录被覆盖层消费的鼠标按钮并吞掉对应 release（修复确认后 release 泄漏回箱子界面把携带物品放回原槽的实机 bug）；Esc 拒绝；无 Screen 时自动打开 KEI OS。
  - `ScreenSnapshot`/`ScreenInspector`：`gui.screen` 返回槽位（slot/x/y/container/active/item）与 AbstractWidget（type/bounds/message/active/visible，不读输入框文本），上限 120/120 与 4000 字符裁剪；KeiScreen/KeiSettingsScreen 仍为 own_ui。`screen.screenshot(include_screen=true)`：仅非 KEI Screen，`ScreenCaptureService` 在 ScreenEvent.Render.Post 截帧（早于覆盖层绘制）并复用 PNG/缩放；默认截图排除所有 Screen。
  - `InputActions`/`InputSimulationState`/`KeyNames`/`InputSimulator` 与 `input.mouse_move/click/key/scroll/text`：仅非 KEI Screen；容器槽位点击走 `MultiPlayerGameMode.handleInventoryMouseClick` 原版客户端预测+发包；普通界面走 Screen 输入处理；click 按下/释放跨相邻客户端 tick（`tickPendingRelease`）；合成输入状态跟踪并在取消/异常/`KeiService.stopActive`/回合结束释放；`KeiService.releaseInputIfIdle`。
  - `FallbackSession` 纯状态机；`KeiClientEvents` tick 跟踪 KEI→非 KEI Screen 即开始回退会话（修复快速最终回答竞态），Screen 为空且回合空闲时自动重开 KEI OS；停止/手动回 KEI 清理；`ClientActionGate` 允许 overlay/回退界面可见，无 Screen 时弹 KEI OS，不抢占其它非回退界面；`KeiPrompt` 增加回退优先级与不操作 KEI OS 规则。
  - 验证：单测 184 个通过（新增 `ConfirmationOverlayLayoutTest`、`ScreenSnapshotTest`、`ScreenScreenshotToolTest`、`InputSimulationStateTest`、`InputToolsTest`、`FallbackSessionTest` 等）。实机 my-KEI-Test（Xvfb :99 + mock LLM，operator）：`block.use` 打开箱子（无 KEI OS）、`gui.screen` 返回 container 槽位；`screen.screenshot(include_screen=true)` 保存 945x983 箱子 GUI PNG（`my-KEI-Test/mykei/screenshots/screen-1797919322050.png`，不含 KEI OS/覆盖层）；覆盖层截图 `/tmp/opencode/omnipotence-fallback-overlay-chest.png`；`input.click` 经覆盖层确认后把铁刀从背包移入箱子槽 0（`container.read` 验证槽 0 iron_knife），箱子界面保持打开；`input.key` Esc 关闭后 KEI OS 自动恢复（`/tmp/opencode/omnipotence-fallback-final.png`）。`input.scroll`/`input.text` 与模组自定义 Screen 未实机；测试后恢复 `mykei-client.toml` 原值（deepseek/observe/confirmWrites=true）。
- 全能整分支审查与修复（2026-12-22，commit af0b0da、c9ee98f、13a9b44）：
  - Critical 修复：`WebSearchTool.alwaysConfirm()=true`（`confirmWrites=false`/operator 下仍必须确认且不计为写操作，补真实工具测试）；`ServerBlockActions` 取消清理改走 `server.execute`（清 interrupt、不依赖暂停门禁）、取消 scheduler future、`stopUsingItem()`、`ItemUseTool` 取消返回错误；`BlockBreakGuard` + `BlockEvent.BreakEvent` 取消监听 + `getDestroyProgress<=0` 与 `isDestroyingBlock` 快失败；`MinecraftForgeConfigAccess` 保护/隐藏 `mykei` ModConfig，forge `config.write` 无法写 `mykei-client.toml`。
  - Important 修复：确认前先检查 `ActionGate.ensureWritableVisible()`；`ToolRegistry` 分页/预算化的 `settings.get`（`catalogTotal/catalogOffset/nextOffset`）与 `config.list`（`total/offset/configs/nextOffset/entriesTruncated`）保持合法 JSON ≤8000；关闭 KEI OS/Esc 取消 pending 确认并停止动作，UI 停止走 `stopActive`，控制器 stop hook 取消 ActionController；回退界面真实键鼠/Esc 可中断动作（`ClientActionGate.shouldCancelOnGameplayInput`）；`FallbackSession` 记录 expectedScreen、工具活动窗触发回退、手动切屏重置、`wantsReopen` 实际参与恢复；`ScreenEvent.Render.Post` 在截图后绘制操作 HUD（y=34 避开标题栏）；KEI OS 确认卡多行换行、动态增高并裁剪聊天到卡片上方；指定方块面要求视线首次命中该面（`ServerActionSupport.resolveHit`）。
  - Minor 加固：覆盖层取消 MouseDragged 且吞掉 key release；`InputSimulator.tickPendingRelease` 清理 held button；`FileTools` 识别 `key` 字段与 Bearer/Basic 令牌；按键目录不再重复 `key.` 前缀并返回冲突警告；权限徽章按等级着色；API Key 动态脱敏；`ServerStoppingEvent` 取消 scheduler/bridge 挂起等待；回滚确认预览包含将恢复的键/值摘要；移除重复权限开关文字；README 仍为用户改动未触碰。
  - 验证：194 单测全部通过。实机 `my-KEI-Test`（mock）：`config.list mod=mykei` total=0；长命令确认卡完整换行不叠字（`review-longcmd-fixed2.png`）；pending 确认 Esc 审计 denied 且不重开；生存 `block.mine` 显示 HUD（`review-hud-fixed.png`）且 Esc 取消后石头仍在（execute if block result 1、审计 Cancelled）；回退 flow 回归通过（铁刀进箱子槽 0、Esc 恢复 KEI OS，`review-fallback-final.png`）；权限徽章着色；清理测试世界与恢复 `mykei-client.toml`（deepseek/observe/confirmWrites=true）。
- 全能第二/三轮复审加固（2026-12-22，commit d7f6b6b、2df4a1e、cdb2ac7）：
  - `KeiSettingsScreen` 上确认覆盖层恢复（`isOverlayEligible` 仅排除 `KeiScreen`）；关闭 KEI OS 且 pending 确认时 `KeiService.stopActive()` 停止回合、取消动作/输入/回退。
  - `ToolContext` 增加携带 `maxResultChars`；`SettingsGetTool` 同时预算/分页 `options` 与 `catalog`，`ConfigListTool` 支持 `entriesOffset`；压力测试覆盖 400 keybinds 与 1200 字符限制。
  - `ActionEventGuard` 改为每次动作前 clear、同步调用后 consume（去掉全局时间窗/误判旧记录）；`BlockBreakGuard` 同样 clear/consume；Forge 交互/攻击取消事件（含 `useBlock/useItem` DENY）在 `block.use/mine`、`entity.interact/attack` 报告 blocked 且不误挥臂/重置冷却；`entity.interact` 实现 `ForgeHooks.onInteractEntityAt` + `Entity.interactAt` 再回退 `interactOn`，`EntityInteractSpecific` 路径可达。
  - Forge 配置输出（`list/describe/setValue`）经 `redactJson` 递归模式脱敏；`describeRaw` 保留原始旧值供备份/自动回滚，模型/预览只见脱敏值；`SecretRedactor` 敏感模式统一用于预览/审计/错误/日志/配置，支持单/双引号键、裸 `key` 边界及 `Bearer/Basic` 令牌启发式（`basic configuration` 不误报）；`AUTH_TOKEN` 16+ 小写令牌亦识别。
  - `ServerBlockActions` mine/useItem 每 tick 校验玩家存活/非观察者/连接/同 ServerLevel，失效立即结束等待并 ABORT/`stopUsingItem` 返回错误；`useItem` timeout/中断/取消区分；`ServerContainerActions.take` 按实际返回数量移动；`CommandService.success` 用 Brigadier `ParseResults` 判断语法解析成功；`KeiActionHud` 按缩放绘制/截断；`InputSimulator` 释放归属去重并保留发起界面/坐标、clearPendingRelease 接入 stopActive；设置/配置预览与执行统一 trim；Forge 空列表数字保留 int/decimal；`FallbackSession.onTick` 纯状态机处理手动切屏/快速关闭/工具转换。
  - 验证：`./gradlew test` 208 测试 0 失败；独立复审（`ses_d63624174ffet2AeBaY4IWc7hl`）最终结论 **Ready**，无 Critical/Important。已知 Minor 见 DESIGN.md 已知边界（低 maxResultChars 固定字段、CommandService 运行时 0 返回、2 秒回退活动窗、备份 manifest 原始值等）。
- 反向实测后能力补齐（2026-12-22）：
  - `ToolRegistry` 确认策略修正：只有 tool.permission()==OPERATOR 的工具逐次确认且无会话允许；PLAY 工具在 operator 权限下仍按 confirmWrites / 会话允许处理，修复日志中 operator 下 13 次 `block.use` 每次都确认的问题。
  - `maxToolRounds` 默认 8→32、范围 1~64；测试实例配置已改 32（修复建房两次撞 8 轮上限）。
  - `command.run` 支持 `commands` 数组（1~16 条）一次确认执行（`CommandExecutor.runAll`/`CommandService.runAll` 单服务端任务；单 command 兼容），用于 `/fill` 等批量命令。
  - 新增 PLAY 工具：`player.move_to`（BlockPos 脚下目标 + `WalkPathfinder` A* 寻路，安全地面/2 格净空/台阶/落差校验，同步客户端，不改视角）、`player.look_at`（pos/坐标/entityId 计算 yaw/pitch）、`player.rotate`（yaw/pitch）；直接交互工具仍不隐式转视角/移动。
  - 新增批量工具：`block.use_many`（1~32 目标，服务端单任务逐项结果）、`container.take_all`、`container.put_all`。
  - `KeiPrompt` 更新批量操作、移动靠近目标、显式视角工具与确认策略说明；`KeiService` 注册新工具。
  - 验证：`./gradlew --no-daemon test` 217 测试全部通过（新增确认策略、批量命令、寻路、玩家工具、容器批量、方块批量测试）；重新构建并部署 `mykei-0.1.0.jar` 到测试实例。尚未实机复验新工具（建议重启游戏后人工测试移动/视角/批量）。
- 联网搜索与读屏修复（2026-12-21）：
  - `web.search`：默认 `webSearchUrl` 改为 Bing RSS 端点；`WebSearchParser` 新增 `parseRss`/`parseAny`（支持 CDATA、XML 实体）；`WebSearchClient` 增加 `Accept-Language` 等请求头、对结果做查询词相关性过滤并在 HTML 结果不相关或请求失败时自动回退到 Bing RSS（同主机与 `cn/www` 互换），全部结果不相关时返回明确错误而非把垃圾结果交给模型；系统提示要求模型在失败时用更短、含专有名词的关键词重试。旧配置 `https://cn.bing.com/search?q=%s` 无需修改即可自动回退。真实 `WebSearchClient` 实测（RSS/HTML 两种模板 + `Monifactory 前期 攻略` 等中文查询）返回 MC 百科、Monifactory Wiki 等正确结果；纯净测试实例真实游戏内 `web.search`（确认后）返回并引用 Monifactory Wiki / MC 百科等来源。
  - `screen.screenshot`（读屏）：新增 `ScreenCaptureService`、`ScreenScreenshotTool` 与 `GameQueries.ScreenshotResult`；在 `RenderGuiEvent.Post`（世界 + HUD 已绘制、屏幕尚未绘制）截取主帧缓冲并缩放到最大边 1280，保存为 `mykei/screenshots/screen-<timestamp>.png`，因此不含 KEI OS 界面且不会闪烁；`ToolResult` 增加图片路径侧信道，`AgentRuntime` 将工具截图作为下一条 user 多模态消息传入，`OpenAiClient` 把图片编码为 OpenAI `image_url` data URI（`deepseek-flash` 实测支持视觉输入）。真实游戏内提问“What do you see in front of me right now?”触发 `screen.screenshot`，模型准确描述草地、森林山坡、石堆、海洋、天气及手持 Create 扳手与快捷栏；截图保存为 `/home/qwind/.minecraft/versions/my-KEI-Test/mykei/screenshots/screen-1797843494760.png`（724x468 PNG，无 KEI OS 覆盖层），测试截图答案 `/tmp/opencode/shot-answer.png`。系统提示新增读屏与联网失败重试指引。
  - 单测新增 6 个（RSS 解析、RSS 回退、拒绝垃圾结果、截图工具、Agent 图片消息、OpenAI image_url payload），全部 88 个通过。
- 模组物品教学与任务书理解（2026-12-21）：
  - `SnbtParser` 兼容 FTB Quests SNBT（无逗号/带类型后缀/转义/紧凑列表），`FtbQuestParser` 清洗颜色码、JSON 文本组件、`{@pagebreak}`、`itemfilters:tag/or` 与 dimension/observation/xp_levels/gamestage 等任务，`FtbQuestIndex` 支持关键词检索、章节列表与章节分页详情；在 Monifactory 任务书实测解析 15 章 902 个任务，章节标题/分组/描述全部正确。新增工具 `quests.chapters`、`quests.chapter`，`quests.search` 改为返回结构化任务。
  - `items.info` 增加 `modName` 与 `tooltip`：除 `ItemStack.getTooltipLines` 外，还会从当前语言文件补齐 `<descriptionId>.tooltip.*` 的模组说明（例如 Create 扳手的“Shift 概要”完整内容），使 KEI 能解释需要按 Shift 才显示的物品用法。`recipes.lookup`/`recipes.usage` 对精确物品 ID 只做精确匹配，修复 `create:wrench` 被模组分词误匹配的问题。
  - 纯净实例 `my-KEI-Test` 新增模组：Create 6.0.8、Farmer's Delight 1.3.4、Mekanism 10.4.16.80、Waystones 14.1.21、Balm 7.3.44（另复制 Monifactory 任务书到 `config/ftbquests/quests` 作测试）。真实 DeepSeek 实测手持 Create 扳手（`create:wrench`）时调用 `player.inventory` / `items.info` / `recipes.lookup` / `recipes.usage` / `quests.search`，正确回答：来自 Create、旋转/潜行拆除/移动动态结构、3 金板+齿轮+木棍合成、非合成原料，并引用任务书“多样化扳手”等条目；截图 `/tmp/opencode/held-answer2.png`。另一次提问触发 `quests.chapters` / `quests.chapter` / `quests.search`，基于 15 章魔改中文任务书总结 EMI、早期流程、故事背景与任务引用；截图 `/tmp/opencode/quest-answer.png`。
  - Monifactory 实测在 `/tmp/opencode/Monifactory-KEI-Test` 独立副本中进行（未修改原实例；启动脚本 `/tmp/opencode/launch_moni_kei_test.sh`，原实例的 FancyMenu 需要以 gameDir 为工作目录启动）。真实 DeepSeek 读取 221 个模组与真实存档（`/tmp/opencode/moni-answer1.png`）：准确列出主线 8 章/指导 6 章、当前坐标/背包与 ULV 阶段，给出冶炼铁→锻铁工具→钢→LV 机器→蒸汽锅炉/线缆电压规则的下一步；第二个问题识别手持 `gtceu:wrought_iron_ingot`×13，说明无 tooltip 用法文本但可从配方/任务书理解：铁二次冶炼、锤成板、工具修复、与煤粉混合炼钢，并引用“铁资源”“一些入门工具”“钢”“正确的工具保养”任务；截图 `/tmp/opencode/moni-answer2.png`。

- 秘密：`my-KEI-Test/config/mykei-client.toml` 当前含用户通过私密卡片提供的 DeepSeek API Key（文件权限 600；**绝不要复制到仓库、日志或对话**）；仓库与测试夹具不含任何真实密钥。
- 测试辅助脚本（临时，不在仓库）：`/tmp/opencode/launch_mykei_test.sh`、`/tmp/opencode/mock_llm.py`；截图证据 `/tmp/opencode/ds-answer1.png`（真实 DeepSeek 全知问答）、`/tmp/opencode/ui-confirm.png`（网络搜索权限确认）等。

## M0 实现记录（2026-12-20）

- 完成 Forge 1.20.1-47.4.28（ForgeGradle 6 / Gradle 8.8 / Java 17）工程、`LICENSE`（GPL-3.0）、`config/mykei-client.toml`（`apiUrl` / `apiKey=""` / `model` / `defaultPermission=observe` / `confirmWrites=true`）、`PermissionLevel`、`SecretRedactor`、`/kei` 客户端命令、`Shift+F8` 快捷键与 `KeiScreen`（`KEI OS`）。
- 单测：`PermissionLevelTest`、`SecretRedactorTest` 通过；`./gradlew build` 成功。
- 纯净实例 `my-KEI-Test` 冒烟：`/kei` 与 `Shift+F8` 均可打开 `KEI OS`，`Esc` 可关闭；日志出现 `my-KEI loaded (client-side)`、`Registered client command /kei`、`Registered key mapping Shift+F8 for /kei`，无 mykei 相关错误；生成的配置默认值符合预期。
- 发现并修复：`/kei` 命令原先在 ChatScreen 关闭前同步 `setScreen(new KeiScreen())`，会被随后的聊天关闭覆盖，改为下一 client tick 打开；`/kei` 输入 `t` 的 fcitx 干扰属测试环境问题。
- 用户新增目标：最终要看到 README 中【全知】被实现；测试环境为纯净 Forge 实例。下一步编写 M1（KEI OS UI + Agent 循环 + 基础只读工具）计划并实现，随后 M2 知识索引/只读全知工具与网络搜索。
