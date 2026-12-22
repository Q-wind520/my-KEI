# my-KEI 路线图

> 当前 **M0–M2 已完成并在纯净 Forge 实例 `my-KEI-Test` 验证**（KEI OS + 全知）；M3 及后续阶段尚未开始。计划见 `docs/superpowers/plans/2026-12-20-m0-scaffold.md` 与 `docs/superpowers/plans/2026-12-20-omniscience-m1-m2.md`。每个阶段完成后应更新 README 的状态与 `docs/HANDOFF.md`。

## M0 — 项目脚手架（已完成，2026-12-20）

- 用 Forge MDK 1.20.1（Forge 47.4.28，Java 17）建立 Gradle 工程
- `modId = mykei`，显示名 `my-KEI`，包名 `top.qwind.mykei`，许可证 GPL-3.0（添加 `LICENSE`）
- `config/mykei-client.toml`（apiUrl / apiKey / model / 权限默认值 / 确认开关）
- 注册客户端命令 `/kei` 与 `Shift+F8` 快捷键，打开一个空白的 `KeiScreen`（`KEI OS` 前端，标题 `KEI OS`）
- 验证：在 Monifactory 实例中 `runClient` / 实际启动，不崩溃、不影响 220+ 模组加载

**验收**：游戏内输入 `/kei` 或按 `Shift+F8` 都能打开/关闭空白 `KEI OS` 界面，日志无错误，未误触 AURA 的 F8。

> 已完成验证（2026-12-20）：在独立纯净 Forge 实例 `my-KEI-Test`（1.20.1 + Forge 47.4.28，仅装 my-KEI）中 `/kei` 与 `Shift+F8` 均可打开 `KEI OS`，`Esc` 可关闭，配置默认值与日志均通过；Monifactory/AURA 的 F8 冲突待后续整合包环境再验证。

## M1 — KEI OS UI + Agent 循环（核心已完成，2026-12-20）

- `/kei` / `Shift+F8` 呼出的 `KEI OS` 覆盖层：实时聊天记录、输入框、发送/停止、设置页、状态栏、会话管理（新建/切换/重命名/删除会话）
- OpenAI 兼容客户端（DeepSeek 默认），支持 tool calls 与流式；网络异步、不阻塞游戏线程
- Tool Registry 骨架：schema、权限字段、执行线程调度、结果截断、审计日志
- 最小工具：`game.state`、`player.state`、`player.inventory`、`settings.get`
- 权限确认 UI 与 `observe/play/operator` 骨架；`/kei stop`
- 截图/UI 隔离：`gui.screen` 屏蔽 `KeiScreen`，`screen.screenshot` 排除 `/kei` 覆盖层

**验收**：在 Monifactory 里用 `/kei` 问“我现在在哪/背包里有什么/现在多少级”，agent 能调用工具给出真实答案；停止按钮可用。

> 已完成验证（2026-12-20）：KEI OS 聊天 UI（会话新建/切换/删除、输入、工具调用摘要、Stop、权限确认卡片）已实现；OpenAI 兼容客户端 + tool-calling 循环 + Tool Registry（权限/确认/审计/截断）+ 会话持久化完成；73 个单测通过；纯净 Forge `my-KEI-Test` 中使用 mock LLM 与真实 DeepSeek 均验证“提问 → 调用真实工具 → 基于真实数据回答”。DeepSeek 要求工具名匹配 `^[a-zA-Z0-9_-]+$`，OpenAI 客户端已做点号到下划线的双向映射。
> 后续补强（2026-12-20）：全部 KEI OS UI/状态/按键文案接入 `en_us`/`zh_cn` i18n（随客户端语言切换，已在 `zh_cn` 客户端验证）；会话存储与模型上下文改为 append-only JSONL（只追加、不改写前缀；模型上下文按顺序重放全部 user/assistant 历史，不再截断，移除 `maxHistoryMessages` 配置）；75 个单测通过，纯净实例实测第二回合追加后旧前缀字节完全一致（6→9 行）。
> UI 主题与右侧边栏（2026-12-21）：强调色改为 `#FDA1A0`；右侧边栏新增状态栏（上下文 tokens/消息/字符、KV 缓存命中率、平均 token/s・用时・TTFT・轮次、上下文来源）、玩家实时状态（生命/护甲/饱食、背包/手持、位置/维度/朝向/视角）、游戏与系统资源（FPS/TPS/在线人数、CPU/GPU/内存/Java 堆）；OpenAI 兼容客户端解析 `usage`（含 DeepSeek `prompt_cache_hit_tokens`/`prompt_cache_miss_tokens` 与 OpenAI `cached_tokens`）；82 个单测通过，`zh_cn` 客户端用真实 DeepSeek 实测侧栏显示上下文 482 tokens、KV 命中率 89.9%、平均 102.8 tok/s・2.7s・TTFT 646ms、1 轮，玩家与系统数据实时更新。
> 侧栏交互与 Markdown（2026-12-21）：右侧三张卡片可分别点击标题展开/收起（带 ▾/▸ 指示与彩色左边条，折叠状态静态保留）；卡片内标签/数值/状态分色显示，KV 命中率带彩色进度条；聊天消息接入轻量 Markdown 渲染（标题、粗体/斜体/删除线、行内代码、链接、列表、引用、代码块、分隔线）；新增 `MarkdownRendererTest` 等，85 个单测通过；`zh_cn` 客户端实测 Markdown 正常显示（粗体/标题/代码着色/列表），点击“玩家实时状态”可折叠卡片并让下方卡片上移。
> 模组物品教学、FTB 任务书结构化解析与 Monifactory 实测（2026-12-21）：新增 `SnbtParser`/`FtbQuestParser`/`FtbQuestIndex`，`quests.search` 返回结构化任务（标题/章节/分组/描述/任务/奖励/依赖），新增 `quests.chapters` 与 `quests.chapter`（支持 limit/offset 分页），可解析 Monifactory 魔改任务书全部 15 章 902 个任务；`items.info` 增加模组显示名与 tooltip（并从语言文件补齐 Shift 折叠的模组说明，例如 Create 扳手）；`recipes.lookup`/`recipes.usage` 对精确物品 ID 查询只匹配该物品，避免按模组分词误匹配；系统提示引导手持物品与任务书提问。纯净测试实例新增 Create、Farmer's Delight、Mekanism、Waystones(+Balm) 5 个模组，真实 DeepSeek 实测能识别手持 Create 扳手、读出旋转/拆除用途、合成配方与任务书指引；“什么值得做”式提问能读取 15 章魔改任务书并总结 EMI、早期流程、故事背景。Monifactory 独立副本实测（不修改原实例）：KEI 读取 221 个模组、玩家真实背包与完整任务书，给出当前 ULV 进度与下一步（冶炼铁、锻铁工具、钢→LV、蒸汽锅炉/线缆电压规则），并准确解释手持锻铁锭的用途、配方、钢/工具门禁与制作顺序。89 个单测通过。
> 联网搜索修复与读屏（2026-12-21）：`web.search` 默认改为 Bing RSS 并支持 HTML 兼容、相关性过滤与失败/垃圾结果自动回退（旧 HTML 配置无需改）；新增 `screen.screenshot` 截图当前游戏画面（排除 KEI OS，自动适配视觉模型 `image_url`），真实游戏内已用 `deepseek-flash` 实测准确描述可见场景/手持物品；88 个单测通过。
> KEI OS 设置页（2026-12-21）：侧栏新增“设置”页面；API 页支持 DeepSeek 预设（只需 Key）与 OpenAI 兼容格式（URL/Key/模型），保存后运行时生效无需重启；外观页支持主题预设色/自定义 `#RRGGBB`、字体尺寸（85/100/115/130%）、默认字体与模组内置 Droid Sans Fallback 字体（Apache-2.0）；关于页展示版本/许可证与 Ko-fi/GitHub 链接；92 个单测通过。
> 全能底座（2026-12-22，Plan 1/3）：权限设置页（observe/play/operator + confirmWrites 开关，保存立即生效）与 operator 逐次确认/警告卡片（无“本次会话允许”）；`/kei stop` 客户端命令、写操作可见性门禁（KEI OS 关闭时自动重开）、动作 HUD 与取消；`command.run` 在私人单人 integrated server 以 permission level 4 执行并捕获输出；`settings.get` 扩展完整 Options/catalog，`settings.set`/`settings.rollback`（options.txt 备份、diff、自动回滚）；`config.list`（Forge ModConfig，敏感键 `***`）与 `config.write`（forge 值模式 + raw 文件模式，备份/diff/原子写/回滚，拒绝 `mykei-client.toml`、越界、含敏感值、无效 JSON/TOML）；`audit` 记录脱敏 preview。实机 `my-KEI-Test`（mock LLM）验证：权限页切换与 operator 确认、command.run（`/give @s minecraft:diamond 1` 成功并出现进度提示，无效命令报错，拒绝/超时拒绝）、settings.get/set(renderDistance 12→20)/rollback(→12)/非法值拒绝、config.list(create 配置值正确/mykei apiKey 显示 `***`)、config.write forge(create `worldgen.disableWorldGen` false→true→rollback false) / raw(新建→diff→rollback 删除；无效 JSON、敏感值、`mykei-client.toml` 均被拒)、`/kei stop` 停止慢回合显示“（已停止）”、只读回合关闭 KEI OS 后写确认自动重开 KEI OS；修复实机发现的 `config.list` ConfigValue 未取 value 与确认卡片文字重叠问题；147 个单测通过；截图 `/tmp/opencode/omnipotence-plan1-permission-tab.png`、`omnipotence-plan1-permission-operator.png`、`omnipotence-plan1-confirm-give2.png`、`omnipotence-plan1-give-result2.png`、`omnipotence-plan1-setrender-confirm.png`、`omnipotence-plan1-configall.png`、`omnipotence-plan1-keistop-after.png`、`omnipotence-plan1-autoreopen-confirm.png`、`omnipotence-plan1-card-final.png`。
> 直接交互（2026-12-22，Plan 2/3）：`ServerActionScheduler`（每 tick 等待队列，可注入假时钟单测）+ `ReachCheck` + `ServerActionSupport`（触及/视线/自动选面）；`block.use`/`block.mine`/`item.use`（原版 `useItemOn`/`handleBlockBreakAction`/`useItem`，跨 tick 取消/ABORT，反射检查 `isDestroyingBlock` 拒绝被保护事件拦截的破坏）；`entity.interact`/`entity.attack` 与 `world.scan` 返回 `entityId`；`inventory.select`（正常客户端选中+发包，单人/多人可用）、`inventory.move`（槽位 0-8 快捷栏/9-35 主背包/36 头盔/37 胸甲/38 护腿/39 靴子/40 副手，护甲槽可装备校验、合并/拆分/整组交换）；`container.read/take/put`（仅 Container 方块实体，触及+视线，`canTakeItem`/`canPlaceItem`，不打开界面）；`chat.send`（单人/多人）；`player.inventory` 输出数字 `slot`+`region`；系统提示加入直接交互优先/不转视角/如实报告失败规则。实机 `my-KEI-Test`（:99 Xvfb，mock LLM，operator）：`block.mine` 破坏 `setblock` 生成的石头（creative 即时，`broken:true`），操作前后 `player.state` 的 yaw=-166.35072/pitch=5.850003/位置(-112.78,64.0,-48.32) 完全一致；`container.read` 打开前的空箱→`container.put` 放入铁刀→`container.read` 看到槽位 0 铁刀→`container.take` 取回→`container.read` 为空，全程未打开 GUI；`inventory.select 1`、`inventory.move 0→1`（扳手与铁刀交换）与 `chat.send` 成功；早前坐标写错场景返回可读错误（非 Container / 不在触及/视线）无副作用。`entity.interact/attack`、存活模式挖掘耗时、被保护事件拦截与 LAN 多人拒绝由单测/代码路径覆盖，尚未逐一实机验证；167 个单测通过；截图 `/tmp/opencode/omnipotence-direct-chestread-ok.png`、`omnipotence-direct-chestput-ok.png`、`omnipotence-direct-mine-ok.png`、`omnipotence-direct-chat.png`。
> 全能回退层（2026-12-22，Plan 3/3）：`ConfirmationOverlayLayout`+`KeiConfirmationOverlay`（非 KEI Screen 上方绘制卡片与 operator 警告、拦截全部鼠标/键盘事件并吞掉对应 release，不替换目标 Screen；无 Screen 时自动弹 KEI OS；Esc 拒绝）；`ScreenSnapshot`/`ScreenInspector`（`gui.screen` 返回槽位 x/y/item/container 与控件 bounds/message，屏蔽 KEI OS 自身；不读输入框值）；`screen.screenshot(include_screen=true)`（在 ScreenEvent.Render.Post、覆盖层绘制前截帧，非 KEI Screen 才允许）；`InputSimulator`+`InputActions`/`InputSimulationState`/`KeyNames` 与 `input.mouse_move/click/key/scroll/text`（PLAY 逐次确认；拒绝操作 KEI OS；容器槽位点击走 `handleInventoryMouseClick` 原版点击路径，按下/释放跨 tick 并清理）；`FallbackSession` + tick 跟踪，关闭回退界面/回合结束后自动恢复 KEI OS，停下时不抢屏；`ClientActionGate` 支持 overlay/回退界面可见；提示词加入回退规则。实机 `my-KEI-Test`（:99 Xvfb，mock LLM，operator）：`block.use` 打开箱子后 `gui.screen` 返回 `kind=container` 63 槽位及控件；`screen.screenshot(include_screen=true)` 保存完整箱子 GUI PNG（`my-KEI-Test/mykei/screenshots/screen-1797919322050.png`，无 KEI OS/覆盖层）；`input.click` 在覆盖层确认后把铁刀从背包槽移入箱子槽 0（`container.read` 确认槽 0 铁刀），全程箱子界面保持打开；`input.key` Esc 关闭箱子后自动恢复 KEI OS；覆盖层截图 `/tmp/opencode/omnipotence-fallback-overlay-chest.png`、`omnipotence-fallback-final.png`。实机发现并修复：覆盖层确认后鼠标 release 泄漏回底层箱子界面导致物品回弹（记录吞掉 release）与回退界面/快速最终回答竞态（Transition 即开始回退会话）、合成点击改为原版槽位点击与跨 tick 释放；`input.scroll`/`input.text` 仅 fake 单测覆盖，未实机；模组自定义 Screen 兼容性有限。最终 184 个单测通过；测试后恢复 `mykei-client.toml` 原值（deepseek/observe/confirmWrites=true）。
> 整分支审查与加固（2026-12-22，commit af0b0da、c9ee98f、13a9b44）：修复 3 个 Critical（`web.search` 未标记 `alwaysConfirm` 导致 `confirmWrites=false` 时无确认；跨 tick 挖掘/item.use 取消清理被 interrupt/暂停门禁吞掉导致 ABORT 未发送，`ItemUseTool` 错误返回成功；forge 模式 `config.write` 可改 `mykei-client.toml`）与 9 个 Important（被取消的 `BlockEvent.BreakEvent`/不可破坏方块快速失败；关闭 KEI OS/Esc 时 pending 确认未取消并重开循环；回退界面中真实键鼠/Esc 无法中断动作；回退会话手动切屏抢焦点/设置页链接误触发；确认后可见性校验矛盾；`settings.get`/`config.list` 超限被截成字符串；操作 HUD 被 Screen 盖住；长确认预览单行截断；指定隐藏方块面绕过视线）。补充单测（`ToolRegistryTest` 真实 `WebSearchTool`、`SettingsToolsTest` paging、`ClientActionGateTest`、`FallbackSessionTest`、`ServerActionSchedulerTest` cancelAll、`SettingsManagerTest` 按键冲突、`BasicGameToolsTest` settings.get 分页、`FileToolsTest` 敏感字段等，共 194 个全部通过）。实机复验（my-KEI-Test，mock LLM）：`config.list mod=mykei` total=0；480 字符长命令确认卡多行完整显示且不遮挡聊天（截图 `/tmp/opencode/review-longcmd-fixed2.png`）；pending 确认按 Esc 后审计 `confirmed=false` 且 KEI OS 不重开；生存模式 `block.mine` 过程中 HUD 显示在 KEI OS 上方（`/tmp/opencode/review-hud-fixed.png`），Esc 取消后块未破坏（`/execute if block ... stone run say stillstone` 返回 result 1）、审计 `Cancelled`；回退 flow 回归通过（箱子读屏/截图/两次点击把铁刀放入箱子槽 0/`input.key` Esc 关闭并自动恢复 KEI OS，`/tmp/opencode/review-fallback-final.png`）；权限徽章着色；清理测试实例（恢复 `mykei-client.toml` 为 deepseek/observe/confirmWrites=true，移除测试箱子与石头、恢复创造模式）。
> 第二/三轮复审加固（2026-12-22，commit d7f6b6b、2df4a1e、cdb2ac7）：修复 7 个复审 Important（KeiSettingsScreen 确认覆盖层回归；关闭 KEI 带 pending 确认未停止回合；settings.get options 快照未预算；Forge 保护事件取消误报成功且全局 guard 过期/事后误判；敏感正则单引号绕过与 `hotkey/monkey/basic configuration` 误报；挖掘/持物期间玩家死亡/切维度未失效；回退手动切屏/快速关闭竞态）并补测：`ToolContext.maxResultChars` 传递、settings.get 400 keybind 压力测试（1500 限制）、config.list 1200 限制与 entriesOffset 分页、ActionEventGuard consume 测试、Forge 值模式脱敏与原始备份回滚测试、FallbackSession 状态机转换测试、ServerBlockActions 失效/中止、entity.interact `onInteractEntityAt`+`interactAt`+`EntityInteractSpecific` 路径、SecretRedactor 模式统一与令牌启发式。最终 208 单测通过；独立复审最终结论 **Ready**（无 Critical/Important）。后续 Minor 仅记录为已知边界/延后项。
> 用户手动测试反馈补齐（2026-12-22）：日志显示 operator 权限下 play 工具被误当 operator 工具逐次确认、`maxToolRounds=8` 两次触发上限、缺少移动/转视角/批量容器/批量方块/批量命令、7×7 建造因触及距离只能让玩家移动。已修复确认策略（仅 operator 级工具强制逐次确认；play 工具任何权限下都允许“本次会话允许”），`maxToolRounds` 默认改 32（配置范围 1~64，测试实例同步改 32）；`command.run` 支持 `commands` 数组一次确认顺序执行 1~16 条命令；新增 `player.move_to`（安全站立校验 + A* 寻路 + 客户端同步）、`player.look_at`、`player.rotate`、`block.use_many`（最多 32 目标）、`container.take_all`/`container.put_all`；更新系统提示。新增相关单测，217 项全部通过；已重新构建并部署 `mykei-0.1.0.jar` 到测试实例。`input.scroll/text`、模组自定义 Screen、Monifactory 兼容性仍为后续。
> 尚未实现/后续：流式输出、会话重命名、Monifactory 独立副本兼容性冒烟、发布新版本（由用户决定 tag/release）；实体直接交互/存活挖掘保护事件/LAN 拒绝与 `input.scroll/text` 的实机补测；容器 `input.click` 的 Shift 快速移动/模组 `slotClicked` 语义与 `input.mouse_move` 对普通控件的 hover 仅记录为已知边界。

## M2 — 知识索引与只读工具（已完成核心，2026-12-20）

- 异步索引：物品（ID/中文名/英文名/tooltip/标签/模组）、模组列表、配方、FTB Quests 章节/任务/进度
- 检索：中英文分词/子串/别名混合；返回精简片段 + ID，支持分页
- 工具：`world.scan`（预算/半径）、`gui.screen`、`screen.screenshot`、`quests.search/list/progress`、`items.search/info`、`recipes.lookup/usage/craftable`、`mods.list`、`logs.tail/search`、`config.read`
- `web.search`（可选）：本地知识不足且用户显式允许才联网搜索，结果带来源/时间；默认关闭，外部内容不可信
- 集成验证：EMI / JEI / GTCEu / KubeJS 配方来源；FTB Quests API 或 SNBT 解析
- 重点测试中文提问（“钢怎么获得”“青铜锅炉怎么做”“这个任务要什么”）

**验收**：agent 对 Monifactory 的任务、物品、配方问题能基于真实数据回答；不把全量索引发给模型；单次问答延迟可接受。

> 已完成验证（2026-12-20，纯净 Forge 环境）：已实现工具 `game.state`、`player.state`、`player.inventory`、`settings.get`、`gui.screen`（屏蔽 KEI OS 自身 UI）、`world.scan`、`items.search/info`、`recipes.lookup/usage/craftable`、`mods.list`、`quests.search`（FTB SNBT 文件文本搜索降级，进度 API 待接）、`logs.tail/search`、`config.read`（路径越界拒绝 + 密钥脱敏）、`web.search`（默认必确认，可本次会话允许；默认 Bing HTML 端点，解析失败可换 `webSearchUrl`）。物品搜索支持中英文二元组分词/ID/标签，并同时索引 en_us/zh_cn 物品名（英文客户端也能用中文查询）；配方来自 `RecipeManager`，EMI/GTCEu 自定义配方与 FTB 进度 API 待 Monifactory 环境接入；工作台有序配方的槽位位置目前被扁平化，复杂摆位以游戏内 EMI/JEI 为准。真实 DeepSeek 已验证能基于工具结果回答位置、配方、附近方块、背包、设置/模组等，并在英文客户端上通过 `items.info` 正确给出铁锭的中文名；mock LLM 额外验证了物品/配方/模组/日志/配置/任务搜索与网络搜索确认流程。

## M3 — 玩家动作与接管模式

- 工具：`player.look/move/use/attack/select_hotbar`、`block.mine/place`、`inventory.craft`、`container.open/take/put`、`chat.send`
- 接管模式：HUD 指示、动作调度、玩家真实键鼠/`Esc` 立即打断
- 玩家动作优先模拟输入/受原版约束；`operator` 命令工具单独列出
- 审计日志覆盖所有 mutating 工具

**验收**：可以让 agent 完成“走到某处 / 挖几块 / 合成一组物品 / 打开箱子拿东西”等小任务；任何时刻玩家动一下就能夺回控制。

## M4 — 设置与配置修改

- 工具：`settings.set`、`config.write`、`settings.rollback`
- 游戏选项通过 `Options` API 修改并保存；Forge 配置优先 API/文件兜底
- 流程：读取 → diff → 备份 → 确认 → 应用 → 验证 → 失败回滚
- 敏感键脱敏（API Key 等）；`mykei-client.toml` 密钥不可被读取/打印

**验收**：能安全修改视距/音量/画质或一个模组配置项，并成功回滚；agent 不会泄露 API Key。

## M5 — 脚本沙箱

- 引入 Rhino，ClassShutter 全拒绝，屏蔽 Java/文件/网络/反射/线程
- 注入 `kei.call(tool, args)` / `kei.log` / `kei.sleep(ticks)` 等白名单 API
- 工具：`script.write`、`script.run`、`script.stop`、`script.list`
- 调度：跨 tick 协作式执行、超时、工具调用次数上限、输出上限、取消
- 安全测试：逃逸用例、死循环、超时、权限越权（脚本不能绕过 operator 限制）

**验收**：agent 能自己写一个“挖 10 块铁矿石并汇报”的小脚本、运行、看结果并修正；脚本无法访问 Java/文件/网络。

## M6 — 扩展（后续）

- 本地 MCP/HTTP 出口（默认关闭，127.0.0.1 + token，复用 Tool Registry 与权限）
- 服务端 companion（多人服务器工具/权限校验）
- 更完善的配方/任务集成（EMI、GTCEu、KubeJS）、记忆/摘要、更多模型
- 角色扮演 / 角色卡（README 规划，待实现，具体形式后续设计）
- 打包发布、许可证、README 使用文档

## 非目标清单（防止范围膨胀）

- 不做通用脚本 IDE / 完整编程语言
- 不做云端中转、不内置免费 Key
- 不在第一版做多版本/多加载器
- 不做绕过服务器权限的隐蔽功能
