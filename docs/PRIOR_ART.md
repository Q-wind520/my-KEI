# 既有方案调研（Prior Art）

调研时间：2026-12-20（调研快照，不代表当前项目状态）。以下项目均为 1.20.1 Forge 或相关生态的公开项目，供 `my-KEI` 实现时借鉴与避坑。**不要直接复制不兼容许可证的代码**。当前项目状态见 [`ROADMAP.md`](ROADMAP.md) 与 [`HANDOFF.md`](HANDOFF.md)。

## 游戏内 LLM 助手

### AURA — Artificial Intelligence (AI)（TMagic20）

- CurseForge: <https://www.curseforge.com/minecraft/mc-mods/artificial-intelligence-ai>（project 1611231）
- Forge 1.20.1 客户端模组，版本 1.2-release（内部版本 1.1.0，2026-09-29）。
- 功能：按 `G` 打开聊天界面；启动时扫描整合包模组/物品/配方/任务书；离线搜索模式 + 粘贴 API Key 的 AI 模式；支持 Groq / Gemini / OpenRouter / Ollama / 任意 OpenAI 兼容端点；读取 FTB Quests 任务（解析 `config/ftbquests/quests/chapters/*.snbt`）；玩家上下文（手持/看向/背包）；`web.wikiLookup` 查询原版 Wiki。
- 局限（实际使用发现）：
  - 不是 agent：没有 tool calling、不能执行动作、不能改设置、没有截图识屏；
  - 泛问“整合包大概内容”时只发送统计数字（模组数/物品数/任务数），不会给整本任务书或整合包简介；
  - 任务检索用关键词 `contains`，中文检索/整句匹配弱；
  - 回答能力受限于 `ContextBuilder` 的按需片段预算。
- 许可证：All Rights Reserved（**不可复制代码**，只能参考交互思路）。
- 可借鉴：扫描整合包建立本地索引；`questBook` / `playerContext` 开关；离线搜索降级；设置页直接粘贴 Key 自动识别 provider。

### mcAI（MFHRY）

- GitHub: <https://github.com/MFHRY/mcai>；Forge 1.20.1 v1.0.1（2026-10-16，CC0-1.0），无前置。
- 功能：`!ai <问题>` 聊天栏问答（8s 冷却）；`H` 截屏交给多模态模型；`/ai craft [物品]` 本地零 token 配方查询；`/ai where` 环境上下文；`/ai read` 告示牌/成书翻译；`/ai describe` 无障碍朗读；`/ai task` 背包任务；DeepSeek 默认 + 任意 OpenAI 兼容端点/Ollama；每日人民币预算、成本估算、多 Key 降级、多轮上下文、人格预设。
- 局限：不是 agent，不能读任务书/背包/配置（除了截图和 `/ai craft`），不能执行动作/改设置；1.20 版有 `/ai config`、流式显示等已知 bug（README 提到 1.21 修复）。
- 可借鉴：DeepSeek 默认配置、人民币预算控制、截图自动裁剪界面、本地配方零 token 查询。

### Allay Guide（EEKR6）

- CurseForge: <https://www.curseforge.com/minecraft/mc-mods/allay-guide>（project 1722843）
- Forge 1.20.1 早期 Alpha（0.1.0-alpha.x），MIT。
- 功能：召唤 AI 伴灵实体；读取背包数量、配方/多步合成计划、FTB Quests 进度、附近方块/实体、手持物品（K）、截图分析（L）、目标/路标/记忆；支持 Gemini / Claude / OpenAI / Ollama / OpenAI 兼容（含 DeepSeek 端点）；可选语音。
- 局限：早期 Alpha、下载量小、需要实体与命令；没有设置修改/通用动作/脚本；配方规划不模拟格雷多方块/流体。
- 可借鉴：FTB Quests 进度集成、工具式查询（背包/配方/目标）、持有物品检查。

### MineSystem（lran76611-beep）

- GitHub: <https://github.com/lran76611-beep/MineSystem>；Minecraft 1.20.1 Forge，v0.15.243 Beta 1（2026-12-09），MIT，48MB jar。
- 功能：世界内“觉醒系统”终端；JEI 实时配方/物品查询；自动导入 FTB Quests 章节为目标路线；动态任务/积分商店；知识卡片；人格/语音/文件驱动自定义；文档提到本地 MCP / DSH 桥接（9 个 MCP 工具）。
- 局限：非常新（0 star）、Beta、非纯客户端（单人可，多人需双端 + ApricityUI）；更像“系统/任务”玩法，不是全知全能 agent；设置修改不明确。
- 可借鉴：JEI 配方查询、FTB Quests 目标路线、文件驱动人格与配置。

## Agent 桥接 / MCP 类

### Synapse（Pendiv）

- GitHub: <https://github.com/Pendiv/Synapse>；Forge 1.20.1 客户端模组，MIT，release `Ver1.0`（`synapse-1.3.0.jar`，2026-07-18）。
- 功能：本地 HTTP API（默认 `127.0.0.1:25599`）+ 自带 MCP server（Node 构建）；`/synapse` 启动确认；`GET /state` 真实玩家/世界状态；`POST /cmd` 执行命令（level 4，需 developer 权限）；`/gui` 读取/操作 Screen 控件与容器槽位；`/player` look/move/use/attack/selectHotbar；`/chat`；`/screenshot`；`/batch`；`/wait`。
- 权限：`observe` / `play` / `developer` 三级 token，`accessLevel` 上限；默认 `play`，developer 需显式开启；token 自动生成存 `~/.synapse/token`；回环绑定、Host/Origin 校验、CSRF/DNS rebinding 防护。
- 局限：不是游戏内聊天 UI，需要外部 agent；无任务/配方知识索引；项目小众（0 star）。
- 可借鉴：权限 token 分级、HTTP/MCP 协议设计、GUI 控件/槽位操作、截图、state/action/verify 循环、安全加固。

### mc-blockpilot（sparten11740）

- GitHub: <https://github.com/sparten11740/mc-blockpilot>；Forge/Fabric 1.20.1 客户端模组，Apache-2.0，v1.11.0（2026-12-19），活跃。
- 功能：游戏启动生成 `<game dir>/blockpilot/blockpilot` launcher，MCP stdio 提供 `run`（脚本命令串）、`screenshot`、`help`；命令覆盖 perception（status/look/find/block/blocks）、movement、interact、inventory、gui（screen/click/key/type）、chat/cmd、session（worlds/servers/join/snapshot/config/option/client/mods/server/nbt/record/log 等）。
- 安全：`config/blockpilot/config.json` 中 `agentCommands: "play"` 默认限制斜杠命令、其他模组命令、世界文件、模组配置、切换服务器/退出；`trustedPlayers` 默认空；`dangerouslyAllowAll` 仅测试用。
- 局限：偏脚本化/自动化测试，不是游戏内 UI；`config` 修改的是内存中的 Forge 配置；需要外部 agent；3 star。
- 可借鉴：命令脚本语言、MCP stdio launcher、`option`/`config` 权限边界、真实输入打断 agent、F8 紧急停止。

### PackMind（Acetyld）

- GitHub: <https://github.com/Acetyld/packmind>；Forge 1.20.1 只读本地 MCP server，MIT，v0.1.0（2026-09-27）。
- 功能：`http://127.0.0.1:25585/mcp`（Bearer token）；工具覆盖 `pack_info`、`mod_list`、`server_status`、`player_context/state/inventory/stats/advancements`、`dimension_gates`、`item_recipes/uses/info`、`recipe_get/search/craft_chain`、`tag_get`、`loot_tables_for_item`、`entity_info`、`structure_nearest`、`player_quests`（FTB 任务进度/前置）、`player_spells`、`log_tail/search` 等；输出简短摘要，`detail=full` 返回完整。
- 局限：只读，不能行动/改设置；JEI/KubeJS 可选（Monifactory 默认 EMI，JEI 配方工具可能不可用）；0 star。
- 可借鉴：只读工具分类与摘要/详情设计、FTB Quests 查询与 blockers、日志工具、token 安全、`pack_info` 身份识别。

### MCPMCP（Asp0ka）

- GitHub: <https://github.com/Asp0ka/MCPMCP>；Minecraft 1.20.1 Forge 47.4.21+，v0.1.2（2026-11-08），中文文档。
- 功能：内置 Streamable HTTP MCP（默认 `127.0.0.1:5210/mcp`，自动端口 5210–5220，token 认证）；19 个 MCP 工具；观测主菜单/暂停/游戏内屏幕控件、原生鼠标/键盘/文本、全屏/区域截图；创建/加入存档、离开世界、开 LAN；玩家/背包/装备、环境/区域方块实体、聊天、模组、路径、同步配方；Baritone 有界移动；2×2/3×3 合成、熔炉/酿造/铁砧等工作菜单、容器操作；`NORMAL/HACK/CHEAT/HACK_CHEAT` 模式与 `PACKET/SIMULATE/MIXED` 传输；配置每秒重读；声明“MCP 自动化不能操作控制自身权限的设置界面”。
- 局限：复杂、beta、0 star；不是游戏内 UI；配置项多。
- 可借鉴：屏幕/原生输入、容器状态保持与游标保护、权限设置防自改、token/回环、能力目录 `describe_action`。

### NeuroBridge（byte-qq）

- GitHub: <https://github.com/byte-qq/NeuroBridge>；Forge 1.20.1 客户端，MIT，v4.1.0（2026-12-15），约 30MB。
- 功能：MCP over raw TCP（默认 `127.0.0.1:25566`，newline-delimited JSON-RPC，需要 Node stdio 适配器）；GraalJS 脚本、Baritone 原生集成；工具覆盖 `status`、`world/snapshot`、背包、导航（gotoNear/waitUntil）、挖矿/建造/务农/探索/跟随、战斗守卫、设置读取/修改（`br.setting(name, value)`）等；`/nb eval` 可执行受信任 JS。
- 局限：需要 Baritone；偏生存自动化 bot，不是问答/UI 助手；0 star；依赖较重。
- 可借鉴：脚本引擎与工具 API 的分层、Baritone 导航、设置读写、`status`/`world/snapshot` 结构。

### Allay（TheRealKamisama/allay）

- GitHub: <https://github.com/TheRealKamisama/allay>；**NeoForge 1.21.1 only**（与 Monifactory 1.20.1 不兼容），MIT，v0.1 早期。
- 功能：AI agent + MCP server，通过 WebSocket JSON-RPC 暴露世界、机器、背包、配方、GUI、guide book；支持服务端桥/bot 玩家；为工厂类整合包（Create/Mekanism/AE2/GregTech）设计。
- 意义：证明“结构化读取机器/配方/GUI + agent 操作”的方向；版本不匹配，不能直接用于当前项目，但设计值得参考。

### MineDeck（Trasperioooooon/MineDeck）

- GitHub: <https://github.com/Trasperioooooon/MineDeck>；Windows 本地开服/管理工具（Go + WebView2，AGPL-3.0），带 Forge 1.20.1 companion jar（MIT）与本地 MCP、AI 伙伴/排错助手。
- 不是同类游戏内 agent 项目，主要供开服管理参考；暂不采用。

## 对 my-KEI 的启示

1. **按需检索 + 工具调用** 比“把一切塞给模型”更可靠；AURA 的局限正是反例。
2. **权限分级 + 回滚 + 审计** 是必须的，Synapse/mc-blockpilot/MCPMCP 都做了不同形式的权限/安全边界。
3. **中文检索** 要做专门设计（AURA 的纯关键词 `contains` 对中文不友好）。
4. **截图排除自身 UI** 与“agent 不读取自身 UI”是明确需求，需要专门实现与测试。
5. **脚本沙箱** 可以参考 NeuroBridge 的 JS 工具分层，但必须比 `/nb eval` 更严格（无 Java 互操作）。
6. 1.20.1 Forge 上已有多个可行先例，但尚未有“游戏内 UI + 内置 agent + 全知检索 + 动作/接管 + 设置修改 + 脚本沙箱”整合在一起的开源项目，这是 my-KEI 的空间。
