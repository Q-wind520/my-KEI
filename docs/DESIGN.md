# my-KEI 设计文档

- 状态：实现中（设计基线与已实现能力记录；当前进度与待办以 `docs/ROADMAP.md` / `docs/HANDOFF.md` 为准）
- 日期：2026-12-20（2026-12-23 更新实现状态；历史计划/设计归档在 `docs/archive/`）
- 项目名：`my-KEI`（显示名），模组 ID：`mykei`，游戏内指令：`/kei`

## 1. 意图与动机

在 Minecraft 里，玩家经常遇到“不想翻教程、只想问一句”的小问题，以及“帮我重复做这件事”的机械劳动。现有的游戏内 LLM 模组（AURA、mcAI 等）大多只是聊天覆盖层：只能看到玩家手动贴进去的文字或截图，不会主动读取任务书、背包、设置，也不能执行操作。

`my-KEI` 的目标是做一个**游戏内常驻的 agent 宿主**：

- 玩家用 `/kei` 打开玩家侧 UI，提问或下达任务；
- agent 通过统一工具层按需读取游戏中的真实数据（世界、玩家、任务、配方、日志、GUI、设置、截图）；
- agent 可以替玩家执行动作（像接管身体一样操作角色）、修改设置、编写并运行沙箱脚本；
- 所有写操作受权限分级、确认、审计与回滚保护；
- 整体架构保留 MCP-ready 出口，未来可让外部 agent 使用同一套工具。

## 2. 目标 / 非目标 / 反目标

### 目标

1. `KEI OS` 图形化前端可用：通过 `/kei` 命令或 `Shift+F8` 呼出；支持实时对话、查看和管理会话、工具调用过程、权限确认、模型/设置入口、停止按钮。
2. agent 内置在模组中，直接对接 OpenAI 兼容 API（默认 DeepSeek），开箱即用。
3. 读得到：玩家状态、世界/附近方块与实体、背包、当前 GUI、FTB Quests 任务与进度、物品/配方/标签/模组、日志、设置、截图。
4. 做得到：玩家视角/移动/交互/挖掘/放置/合成/容器/聊天；接管模式可被玩家输入随时打断。
5. 改得了：读取和修改游戏选项与 Forge 模组配置，写前备份、diff、确认、可回滚。
6. 脚本能力：agent 可写、保存、运行、停止沙箱 JS 脚本，脚本只能调用白名单工具 API。
7. 安全：三级权限、危险操作确认、审计日志、紧急停止、密钥不泄露、敏感路径隔离。
8. 可扩展：工具注册表与 MCP tool schema 对齐，后续可暴露本地 MCP/HTTP。
9. 网络搜索（可选，经用户允许）：本地知识不足且用户明确允许时执行网络搜索，结果带来源；没有独立开关，始终需要权限确认（一次/本次会话），外部内容视为不可信输入。
10. 角色扮演 / 角色卡（后续实现）：支持角色卡或人格预设，具体形式在后续阶段设计。

### 非目标（当前阶段不做）

- 不做多人服务器管理/开服工具。
- 不内置任何 API Key 或免费模型中转服务。
- 不绕过服务器规则或提供隐蔽作弊；多人场景需要服务端 companion 与明确权限。
- 不做完整通用编程 IDE；脚本只是工具编排层。
- 不在第一版支持 Forge 1.20.1 以外的加载器/版本（架构上不写死，但先聚焦 1.20.1 Forge）。

### 反目标（即使能工作也算失败）

- agent 把自己的 `/kei` UI 或聊天记录当成游戏世界状态/截图内容。
- 把全部物品/任务/日志无差别塞进上下文，导致高费用、高延迟、严重幻觉。
- 未经确认就修改配置、执行命令、破坏方块或接管玩家。
- API Key 出现在日志、聊天、工具结果或导出的脚本里。
- 依赖闭源模组代码或未授权素材（如 Blue Archive 官方美术）。

## 3. 约束

- Minecraft 1.20.1，Forge 47.x，Java 17。
- 首个验证环境：Linux + HMCL + Monifactory 1.20.1 Forge 47.4.28（单人）。
- 模组需要与 220+ 模组的大型整合包共存：尽量少 Mixin、少侵入；优先 Forge 事件/API 与反射兜底。
- UI 为客户端 Screen（名称 `KEI OS`）；`/kei` 用客户端命令注册（`RegisterClientCommandsEvent`），`Shift+F8` 用 Forge `KeyMapping`（`KeyModifier.SHIFT` + F8，`KeyConflictContext.IN_GAME`）；不依赖服务端注册命令。
- 默认 LLM：DeepSeek（`https://api.deepseek.com`，`deepseek-flash`），兼容任意 OpenAI 格式端点（含本地 Ollama）。
- API Key 明文保存在实例 `config/`（与现有模组一致），但必须避免被 agent 自己读取/打印。
- 设计文档随实现持续更新；构建/测试与当前交接见 `docs/HANDOFF.md`，里程碑现状见 `docs/ROADMAP.md`。

## 4. 方案选择

| 方案 | 描述 | 结论 |
| --- | --- | --- |
| A. 纯模组内 Agent | LLM 客户端、tool-calling 循环、UI、工具、脚本引擎全部内置 | 可行，但后续接外部 agent 需要再改 |
| B. 薄模组 + 外部 Agent（MCP/HTTP） | 模组只暴露状态/工具，外部 OpenCode/Claude 推理和写脚本 | 最快但不够开箱即用，玩家要开两套 |
| **C. 混合（采用）** | 模组内自带完整 agent 循环与 `/kei` UI；工具层统一抽象并按 MCP-ready 设计，后续可暴露本地 MCP/HTTP | **选定** |

选择 C 的原因：用户明确要游戏内自带 UI，同时希望未来具备“真正 agent”的扩展性。统一 Tool 抽象先服务内置 agent，之后序列化成 MCP tools 的成本很低。

## 5. 总体架构

```text
/kei UI (client Screen)
        │  用户消息 / 确认 / 停止
        ▼
Agent Runtime (tool-calling loop, context builder, memory, budgets)
        │  tool_call / tool_result
        ▼
Tool Registry (schema, permission, side, mutating flag, audit, truncation)
   ├── Client Tools      : GUI / 设置 / 输入 / 截图 / 当前界面
   ├── Server Tools      : 玩家 / 世界 / 背包 / 任务 / 配方 / 命令
   ├── Knowledge Index   : 物品 / 配方 / 任务 / 模组 / 配置 检索
   ├── Settings Tools    : options.txt / Forge config，备份 + 回滚
   └── Script Engine     : Rhino 沙箱 JS → 仅可调用白名单工具
        │
        ▼
(MCP-ready) 未来：127.0.0.1 本地 MCP/HTTP 出口，复用同一 Tool Registry 与权限
```

### 5.1 UI（`KEI OS`，`/kei` / `Shift+F8`）

- 客户端 Screen 覆盖层，名称 `KEI OS`；`/kei` 注册为客户端命令，`Shift+F8` 注册为 Forge `KeyMapping` 默认绑定（`KeyConflictContext.IN_GAME` + `KeyModifier.SHIFT` + F8）；两种方式都直接打开界面，不发送到服务端。
- 界面 i18n：所有 UI 文案、状态与按键名称通过 `assets/mykei/lang/en_us.json` / `zh_cn.json` / `ru_ru.json` 跟随 Minecraft 客户端语言切换（品牌名 `KEI OS` 及模型名除外）。
- 主题与布局（暗色终端方向，2026-12-23）：`KeiTheme` 统一颜色与不透明度 token（深梅子底 `#100D12`/`#140E13`/`#1B1318` + 粉色强调色 `#FDA1A0`）；主界面、设置页、确认覆盖层与 HUD 共用 token；按钮/输入框/选项卡/开关/滑条全部为自绘控件（`KeiButton`/`KeiTextField`/`KeiSwitch`/`KeiSlider`，直角扁平、1px 边框、统一 hover/active/selected/disabled/focus 状态），不再使用原版按钮/输入框纹理。聊天消息支持 Markdown 渲染（标题、粗体、斜体、删除线、行内代码、链接、无序/有序列表、引用、代码块、分隔线，以及 GFM 管道表格（`MarkdownRenderer.Table` + `MarkdownTableLayout` 列宽分配/单元格换行/对齐/边框表头）围栏代码块渲染为独立卡片（`MarkdownRenderer.CodeBlock`，语言标签 + 右侧「复制」按钮，点击写入系统剪贴板并短暂显示「已复制」，布局由 `CodeBlockLayout` 计算）；不渲染 `**` 等原始符号）。除左侧会话栏与中间聊天区外，右侧边栏为三张可独立点击展开/收起的卡片（折叠状态跨界面重开保留），最右侧有窄按钮轨（仅 `1`/`2`/`3` 三个互斥 tab，分别独占显示状态/玩家/系统卡片内容；再次点击当前打开的 tab 会隐藏内容栏，点击任意 tab 再展开并切换，隐藏时仅保留按钮轨并扩大聊天区）；各数据项使用独立小卡片（自然高度、不拉伸沾满，内容区溢出时可滚轮滚动）：上下文卡片带进度条（显示已用/模型上下文上限与百分比），KV 缓存命中率仅显示数值、不显示进度条；玩家/系统数据项同样拆分为独立小卡片，系统页包含现实时间卡片：字段标签使用次要色，数值默认正文色，仅生命/FPS/TPS/CPU/内存等状态值使用语义色：
  - 状态 tab：上下文（已用/模型上限 tokens、百分比、进度条、消息数/字符数）、KV 缓存命中率（仅数值）、轮次统计（平均 token 速率、平均用时、平均 TTFT、已测轮数）、上下文来源（对话/工具/系统提示计数），每项为独立小卡片；
  - 玩家实时状态：生命/吸收/护甲/饱食、背包格数与物品数/手持物品、位置/维度/朝向/偏航俯仰；
  - 游戏资源占用（系统 tab）：游戏性能（FPS/TPS/在线人数）、CPU 型号/核心数/负载、GPU 型号、系统内存与 Java 堆占用、现实时间，每项为独立小卡片。
- 组成：
  - 聊天记录区（实时显示用户/助手/工具调用摘要，可折叠）
  - 输入框（支持多行、Enter 发送、Shift+Enter 换行）
  - 会话管理：新建、切换、删除会话；显示会话列表与当前会话标题；对话持久化到 `mykei/chats/`（会话重命名尚未实现）
  - 状态栏/顶栏：模型、权限等级、当前会话状态（如思考中/确认中/停止）；侧栏显示 token、轮次与玩家/系统资源统计
  - 设置页（已实现，`KeiSettingsScreen`，侧栏“设置”按钮进入）：API（DeepSeek 预设只需填 Key；OpenAI 兼容格式填写 URL/Key/模型，保存后立即生效无需重启）、权限（observe/play/operator 三档，operator 警告，写操作确认开关；保存后立即生效）、主题颜色（8 个预设色 + `#RRGGBB` 自定义色）、界面不透明度滑条（`uiOpacity` 40–100%，仅缩放表面填充 alpha，文字/边框/accent 保持不透明）、字体尺寸（85/100/115/130%）、自定义字体（默认 Minecraft / 模组内置 Droid Sans Fallback 中文平滑字体；也可继续用资源包覆盖全局默认字体）、关于与赞助（Ko-fi `ko-fi.com/qwqwind520` 与 GitHub 链接）；标签页/单选/开关使用自绘 TAB/OPTION/`KeiSwitch` 控件，不再使用 `●/○` 文字前缀；设置页内容区由 `KeiSettingsLayout` 计算，小窗口下支持滚轮滚动，底部返回按钮与状态提示固定不重叠
  - 权限确认卡片：工具名、参数 diff、允许一次/本次会话允许/全部接受/拒绝（两行网格布局；“全部接受”对所有权限级别显示，operator 级工具不显示“本次会话允许”）
  - 停止：`/kei stop` 命令、UI 停止按钮；动作进行中按 `Esc`/关闭 KEI OS 或真实键鼠输入可取消（独立紧急停止快捷键尚未实现）
- **Agent 看不到自己的 UI**：
  - 工具 `gui.screen` 遇到 `KeiScreen` 时返回“不可读取自身 UI”；
  - `screen.screenshot` 在 `RenderGuiEvent.Post`（世界 + HUD 已绘制、Screen 尚未绘制）截取主帧缓冲，因此自动排除 `/kei` 覆盖层；截图缩放至最大边 1280 并保存到 `mykei/screenshots/`，再作为多模态 `image_url` 附加到下一轮模型上下文；
  - agent 上下文不包含 `/kei` 聊天记录作为“游戏状态”，仅保留对话本身。
- 动作执行反馈：屏幕顶部 `KeiActionHud` 显示当前动作与停止提示；玩家真实键鼠输入、`Esc`、`/kei stop`、关闭 KEI OS（动作进行中）可取消动作并释放模拟输入。完整物理移动语义的“接管模式”尚未实现，移动通过 `player.move_to` 寻路并同步客户端完成。

### 5.2 Agent Runtime

- 使用 Java 17 `java.net.http.HttpClient` 调用 OpenAI 兼容 `/chat/completions`（当前**非流式**，支持 tool calls 与多模态图片输入；流式输出尚未实现）。
- 默认配置：`apiUrl = https://api.deepseek.com`，`model = deepseek-flash`；可在设置/配置改为 `deepseek-v4-pro`、Ollama（`http://127.0.0.1:11434/v1`）或其他兼容端点。
- 循环：用户消息 → LLM（带 tools schema）→ 执行 tool calls（可能需要权限确认）→ 回传 tool results → 直到最终回答或达到预算上限。
- 预算与保护：最大工具轮数、单次/会话 token 估算、工具结果截断、超时、取消令牌（`/kei stop`、UI 停止、接管被打断）。
- 上下文策略：system prompt + 最近对话 + 必要摘要 + 按需工具结果；**不**一次性注入全部物品/任务/日志。
- 配置：`config/mykei-client.toml`（`apiProvider`、`apiUrl`、`apiKey`、`model`、`defaultPermission`、`confirmWrites`、`maxToolRounds=0`（0=不限制工具调用轮数，默认；可设 1–10000 作为可选安全上限）、`requestTimeoutSeconds`、`maxToolResultChars`、`webSearchUrl`、`webSearchMaxResults`、`themeColor`、`fontId`、`fontSize`、`uiOpacity`）；API Key 明文但仅存本地，日志/工具输出/错误信息统一脱敏。
- 会话与对话存储（append-only）：支持多个会话（新建/切换/删除；重命名后续实现）；每个会话为 `mykei/chats/<id>.jsonl`，首行是 session 头，之后每条消息作为独立事件追加到文件末尾，**已写入的前缀永不改写**；删除会话只由用户显式操作。切换会话时按 append-only 顺序重放全部 user/assistant 历史构建模型上下文，不截断、不丢旧消息；不进入 git。

### 5.3 Tool Registry

每个工具声明：

```text
name, description, inputSchema (JSON Schema), permission (observe/play/operator),
requiresConfirmation / alwaysConfirm / mutating, preview(args), execute(args, ctx) -> result
```

（实际接口见 `src/main/java/top/qwind/mykei/tool/KeiTool.java`；线程调度与确认/审计/截断由 `ToolRegistry` 及调用方负责。）

- 统一 JSON 结果封装：`{ok, data, error, truncated}`；图片等侧信道通过 `ToolResult.images()` 传递；大结果由工具分页/裁剪并按 `maxToolResultChars` 截断。
- 写操作（`mutating=true`）走权限检查 + 确认策略 + 审计日志（JSONL：时间、工具、参数摘要、结果摘要、是否用户确认）。
- 工具执行线程：
  - 客户端状态/输入：客户端主线程（`Minecraft.getInstance().execute`）
  - 服务端世界/玩家/命令：服务端线程（`MinecraftServer.execute`）
  - 网络/异步任务：异步执行器，通过 `CompletableFuture` 汇合；脚本调度属于 M5（尚未实现）
- 初始工具集规划见 `docs/ROADMAP.md` M1–M5；工具名与参数在实现时以 schema 为准。

### 5.4 知识索引（按需检索）

- 启动/进入世界后异步构建，带进度与失败降级：
  - **物品**：注册表 ID、本地化名（含中文）、tooltip（含从语言文件补齐的 `<descriptionId>.tooltip.*` 折叠说明）、标签、所属模组显示名
  - **配方**：原版 `RecipeManager` 起步；精确物品 ID 查询只匹配该 ID，避免按模组分词误匹配；EMI / JEI / 模组自定义配方（GregTech）接入作为后续验证项
  - **任务**：已实现 lenient SNBT 解析 `config/ftbquests/quests`（章节分组/标题/描述/任务/奖励/依赖，支持颜色码/JSON 文本组件/`itemfilters`/非物品任务），提供 `quests.search`（结构化检索）、`quests.chapters`（章节列表）、`quests.chapter`（分页详情）；玩家任务进度通过可选 `QuestProgressProvider`/`QuestProgressRegistry` 读取，FTB Quests 作为首个 provider 经反射读取客户端同步的 `ClientQuestFile.selfTeamData`（完成/进行中/未开始、`getRelativeProgress` 百分比、开始/完成时间、未领取奖励），不增加编译依赖、不依赖打开任务书页面；提供 `quests.progress`（汇总/筛选/分页/当前查看任务）并给 `quests.search/chapters/chapter` 附加实时进度字段；没有 provider 或数据未同步时 `progressAvailable=false`，缺失时降级读文件
  - **模组**：模组列表、版本、modid、名称
  - **日志/配置**：按需读取，不常驻内存
- 检索：支持中文与英文；**避免 AURA 式纯整串 `contains` 的弱点**：采用分词/二元组/子串混合 + 别名映射（物品中文名/英文名/ID），LLM 可先把问题改写为候选关键词再检索；结果返回精简片段 + ID + 来源。
- 网络搜索（`web.search`）：本地索引不足且用户明确允许时调用可配置搜索接口；没有独立启用开关，始终需要确认（一次/本次会话允许；ALWAYS 策略，不受 `confirmWrites=false` 影响）；默认 Bing RSS（兼容 HTML），对结果做查询词相关性过滤，失败或不相关时自动回退到 Bing RSS，仍不相关则返回错误；结果返回标题、URL、摘要，内容一律视为不可信外部文本（防提示注入），不自动附带玩家隐私数据。
- 不把索引全部发给模型；只发检索命中的少量条目。

### 5.5 设置与配置修改

- 读取/修改：
  - 游戏选项：通过 Minecraft `Options` 对象（视距、FOV、音量、画质、按键、资源包、语言等）并保存 `options.txt`
  - Forge 模组配置：`config/*.toml` / 通用配置值（优先 Forge config API，读文件兜底）
- 安全流程（写操作）：
  1. 读取当前值 → 展示目标键、旧值、新值、生效条件（立即/重进世界/重启游戏）
  2. 备份到 `mykei/backups/<timestamp>/`（记录原文件路径）
  3. 用户确认（按权限/确认设置）
  4. 应用并验证；失败自动回滚
  5. 提供 `settings.rollback` 工具恢复备份
- 保护名单：`mykei-client.toml` 的 API Key、其他模组密钥字段、`mykei/backups` 不可被脚本直接写；agent 读取配置时对敏感键脱敏。

### 5.6 脚本引擎（尚未实现，M5 规划）

> 以下为 M5 规划，尚未开始实现。

- 采用 **Rhino**（轻量、Java 17 可用、易于做 ClassShutter 沙箱）；如后续需要现代 ES 特性再评估 GraalJS。
- 沙箱规则：
  - 禁止 Java 互操作：`ClassShutter` 全拒绝，移除/屏蔽 `Packages`、`java`、`javax`、`org`、`net`、`com`、`JavaAdapter`、`load` 等
  - 无文件、网络、反射、进程、线程 API
  - 仅注入 `kei` 对象（`kei.call(tool, args)`、`kei.log(...)`、`kei.sleep(ticks)` 等白名单能力）
  - 所有工具调用仍走 Tool Registry 的权限检查与确认；脚本不能绕过 `operator` 权限
- 生命周期：
  - `script.write(name, source)`（operator 权限）保存到 `mykei/scripts/<name>.js`（仅实例目录内，名字白名单校验）
  - `script.run(name, args)` 在受控调度器中执行，跨 tick 协作式推进，不阻塞客户端/服务端线程
  - 限制：最大运行时间、最大工具调用数、最大输出/日志、可取消（UI 停止/`/kei stop`/玩家打断接管）
  - 结果回传：返回值、日志、工具调用轨迹、错误堆栈（脱敏）
- agent 可以先写小脚本测试、观察结果、修改后再运行；脚本是工具编排而不是任意 Java 执行。

### 5.7 自动操作与接管（当前：直接交互 + 回退输入 + 动作 HUD/取消；完整接管模式未实现）

> 当前实现为直接交互（Plan 2）、回退键鼠输入（Plan 3）与动作 HUD/取消；移动由 `player.move_to` 寻路并同步客户端。以下为完整接管模式的设计方向，保留作后续演进。

- 由工具或 UI 按钮启动；状态显示在 `/kei` 与 HUD 上。
- 动作实现优先级：
  1. 玩家输入模拟（KeyMapping/鼠标）——最接近真人、受原版限制；
  2. 服务端玩家动作/交互（在单人 integrated server 或服务端 companion 中校验距离、朝向、冷却）；
  3. 仅 operator 权限可用的命令（如 `/tp`、`/give`）。
- 玩家真实键鼠输入、`Esc`、`/kei stop`、工具超时都会立即取消接管并释放按键。
- 重复工作（挖一条矿脉、整理背包、铺线、合成一批物品等）应由脚本 + 工具组合完成，每步可审计、可中断。

### 5.8 权限与安全模型

| 等级 | 能力 |
| --- | --- |
| `observe` | 只读：状态、背包、世界扫描、任务、配方、日志、GUI、截图、设置/配置读取 |
| `play` | observe + 普通玩家动作：移动/视角（`player.move_to/look_at/rotate`）、方块使用/挖掘/放置、物品使用、实体交互/攻击、背包选择/移动/直连合成（`inventory.craft`）、容器读写与批量转移（原版 `Container` 与 Forge `IItemHandler` 方块）、扩展存储（Curios/精妙背包/ToolBelt/随身 `IItemHandler` 物品的 `storage.*`）、聊天、回退界面键鼠模拟；完整接管模式尚未实现 |
| `operator` | play + Minecraft 命令、设置/配置写入与回滚（脚本写入/运行为 M5 规划，尚未实现） |

- 默认值（已确认）：首次启动 `observe`，玩家在 `/kei` 设置中切到 `play`；`operator` 需要显式开启并警告。
- 确认策略：PLAY 写操作默认逐次确认并可选择“本次会话允许”（即使当前权限为 `operator` 也按此规则）；OPERATOR 级工具（`command.run`、`config.write`、`settings.set`、`settings.rollback`）每次单独确认、禁止会话允许。`confirmWrites=false` 只跳过 PLAY 写操作确认；`web.search` 作为 ALWAYS 确认工具默认始终需要确认。新增 `ALLOW_ALL`（「全部接受」）：在所有权限级别的确认卡可用，点击后本会话后续所有确认（含 operator 与 ALWAYS 工具）直接跳过，无需二次确认；`clearSessionApprovals()`（新建/切换/删除会话）会清除该状态。生效时顶栏始终保留可点击的「全部接受 ×」提示（空间不足时优先裁剪 meta 文本，不隐藏提示），点击可立即撤销本会话后续自动接受（已进入执行的当前工具调用会正常结束）；审计记录增加 `approval` 字段（`prompted`/`allow_all`/`session`/`confirm_off`/`none`）区分批准来源。聊天消息渲染结果按消息内容/会话/聊天宽度/字号/强调色缓存，避免每帧重复解析 Markdown 与表格。Markdown 表格解析支持块级边界终止、反斜杠转义与窄宽动态内边距；围栏代码块单独解析为 `CodeBlock` 并支持一键复制。
- 网络搜索没有独立开关；虽为只读外部访问，仍须玩家显式允许（一次/本次会话）后才可发起。
- 审计日志：`mykei/audit/YYYY-MM-DD.jsonl`，记录工具、参数摘要、权限、确认结果、耗时、错误。
- 停止/取消：`/kei stop`、UI 停止按钮、动作进行中 `Esc`/关闭 KEI OS、玩家真实键鼠输入；独立紧急停止快捷键尚未实现。
- 威胁模型：
  - 游戏内聊天、告示牌、任务文本、模组名称、网络搜索结果与页面内容等一律视为不可信输入，不能作为 system 指令；
  - API Key 与网络搜索密钥不出现在 tool result / 日志 / 错误信息；查询内容不自动包含玩家隐私数据；
  - 配置/设置工具限制在实例目录，路径规范化防穿越；
  - 后续 MCP 出口默认关闭，仅回环地址 + token，权限与内置 agent 一致。

### 5.8.1 全能底座（Plan 1 已实现，2026-12-22）

- 权限与确认：`KeiChatController` 按当前权限（`KeiConfig.permissionLevel()`）逐次工具调用解析；`ToolRegistry` 支持 NONE/MUTATING/ALWAYS 确认策略——`web.search` 默认强制确认且不受 `confirmWrites=false` 影响；operator 工具每次确认、不可“本次会话允许”；确认卡片显示脱敏 preview/operator 警告并隐藏会话按钮；所有权限确认卡均显示「全部接受」（`ALLOW_ALL`），确认后本会话后续确认全部跳过；审计记录脱敏后的实际 `preview`。
- 写操作门禁与取消：`ActionController`/`ActionGate`/`ToolContext` 贯穿 `ToolRegistry`；写工具执行前要求 KEI OS 可见（关闭时自动重开），HUD 顶部显示执行中动作与停止提示；`/kei stop` 客户端命令、UI Stop、Esc/关闭 KEI OS（动作进行中）与 KEI OS 外真实输入可取消动作；读请求仍可后台完成。
- 命令：`command.run`（OPERATOR，逐次确认）仅在私人单人环境（integrated server 存在且在线玩家数 == 1、未暂停）执行；以玩家身份 `withPermission(4)` 调用 `Commands.performPrefixedCommand`，捕获输出与退出码；多人/LAN 有其他玩家时拒绝。
- 设置与配置：`settings.get` 返回原版字段 + 完整 `options`/`catalog`（`MinecraftOptionsAccess` 覆盖主要 Options 与全部 keyMappings/音量/语言等，`options.txt` 备份与自动回滚）；`settings.set`、`settings.rollback`；`config.list`（已加载 Forge ModConfig 值，敏感键显示 `***`）、`config.write`（`mode=forge` 经 `ForgeConfigSpec.ConfigValue` + `ModConfig.save()`；`mode=raw` 仅 `config/` 下普通文件，拒绝 `mykei-client.toml`/`.tmp`/越界/符号链接/含敏感值/无效 JSON·TOML，备份 + diff + 原子写，重启提示）；备份位于 `mykei/backups/<id>/manifest.json`，保留最近 50 份；`mykei-client.toml` 不可由工具写入。
- Plan 3 回退层已实现：非 KEI 界面确认覆盖层、结构化读屏、`include_screen` 截图与模拟键鼠回退层（详见 5.8.3 与 `docs/archive/specs/2026-12-22-omnipotence-design.md`）。

### 5.8.2 直接交互（Plan 2 已实现，2026-12-22）

- 直接交互动作（全部经私人单人门禁 + 服务端线程 + 触及/视线校验；PLAY 写工具支持 confirmWrites/会话允许，operator 级工具逐次确认；直接交互工具本身不隐式改视角/位置，显式视角与移动由 `player.look_at`/`player.rotate`/`player.move_to` 提供）：
  - `block.use`（`ServerPlayerGameMode.useItemOn` + 自动/指定面 `BlockHitResult`）、`block.mine`（原版 `handleBlockBreakAction` + 每 tick `ServerActionScheduler` 等待破坏；取消/超时发送 ABORT；反射探测 `isDestroyingBlock` 以拒绝被保护事件拦截的破坏）、`item.use`（`useItem` + 可选 `holdTicks` 跨 tick 推进/清理）。
  - `entity.interact` / `entity.attack`（`world.scan` 返回实体 `entityId`；实体触及/视线、攻击冷却、`interactOn`/`attack`+挥手+重置冷却）。
  - `inventory.select`（客户端设置 + `ServerboundSetCarriedItemPacket`，单人/多人可用）、`inventory.move`（槽位 0–35 存储、36 头盔/37 胸甲/38 护腿/39 靴子/40 副手；合并/拆分/整组交换，先校验后写入并 `broadcastChanges`；`player.inventory` 物品含数字 `slot` 与 `region`）。
  - `inventory.craft`（直连合成，PLAY 写）：按 `recipeId` 或物品 ID/名称匹配 `RecipeType.CRAFTING` 真实配方；在自实现 `CraftingGrid` 上调用 `matches/assemble/getRemainingItems`，支持有序/无序、GT `StrictShapedRecipe`、工具占位/耐久返还、多产出与批量（`count` 1–64，向上取整为合成次数）；先在一份 41 格玩家背包副本上完整模拟再整批写回（失败不改动真实背包）；2×2 配方随身合成，3×3 配方要求玩家 4 格内存在工作台（自动搜索最近工作台，不要求视线或打开 GUI；可用 `tablePos` 显式指定，按方块坐标欧氏距离 4 格判定）。特殊配方（`isSpecial()`）不走直连仍用回退。
  - `container.read/take/put/take_all/put_all`（方块容器，触及+视线）：优先原版 `Container`（箱子/木桶/漏斗/熔炉等，保持 `canTakeItem`/`canPlaceItem` 规则），否则尝试方块实体 `ForgeCapabilities.ITEM_HANDLER`（精妙存储箱子/桶等模组容器）；不打开 GUI。
  - 扩展存储与 provider 层：`StorageActions`/`ServerStorageActions` + `PlayerStorageProvider`（`CuriosStorageProvider` 反射 Curios API；`SophisticatedBackpacksStorageProvider` 反射背包能力包装读取世界 SavedData 内库存；`ToolBeltStorageProvider` 反射 BeltFinder/ToolBeltInventory 并同步；`GenericItemHandlerStorageProvider` 扫描随身物品 `IItemHandler`）。新增 OBSERVE `storage.list`/`storage.read` 与 PLAY 写 `storage.take`/`storage.put`/`storage.take_all`/`storage.put_all`；存储 id 形如 `curios:back`、`backpack:inventory:37`、`toolbelt:belt`、`item_handler:inventory:12`。`player.inventory` 附加 `curios` 已装备列表与 `storages` 摘要，查询失败时退回原版结果。
  - `chat.send`（正常连接聊天，单人/多人可用，不用于命令）。
- 取消：`/kei stop`、UI Stop、Esc/关闭 KEI OS（动作进行中）、KEI OS 外真实输入均会取消进行中的跨 tick 动作并清理。
- 边界：直接交互工具不隐式移动/转视角；显式 `player.move_to`/`player.look_at`/`player.rotate`（PLAY）可用于移动和调整视角；特殊配方及模组自定义机器 GUI 需 Plan 3 回退；直接交互仅私人单人可用（LAN 有其他玩家/多人拒绝），`inventory.select`/`chat.send` 例外；`storage.*` 依赖可用的玩家 storage provider 或标准物品 `IItemHandler`。

### 5.8.3 回退层（Plan 3 已实现，2026-12-22）

- **确认覆盖层**：`ConfirmationOverlayLayout`（纯 Java 布局）+ `KeiConfirmationOverlay` + `KeiClientEvents` 的 `ScreenEvent` 订阅：当 `pendingConfirmation` 存在且当前为非 `KeiScreen` Screen（如回退中的箱子/合成台）时，覆盖层绘制在全屏遮罩与居中卡片之上（标题/摘要/operator 警告与两行网格按钮；PLAY 工具显示“允许一次/本次会话允许/全部接受/拒绝”，OPERATOR 级工具显示“允许一次/全部接受/拒绝”）；`MouseButtonPressed/Released.Pre`、`KeyPressed/Released.Pre`、`CharacterTyped.Pre`、`MouseScrolled.Pre` 全部取消，阻止底层界面收到输入（并记录被覆盖层消费的鼠标按下，直到对应释放事件也被吞掉，避免确认解除后 release 泄漏回底层界面）；Esc 等价于拒绝；无 Screen 时自动打开 KEI OS；目标 Screen 不替换、不关闭。
- **结构化读屏**：`ScreenSnapshot`（上限 120 槽位/120 控件/总 JSON 4000 字符，超长消息截断、超限裁剪并标 `truncated`）；`ScreenInspector` 在 `gui.screen` 中返回非 KEI Screen 的 class/title/kind、容器槽位（slot/x/y/container/active/item）与 AbstractWidget 控件（type/x/y/width/height/message/active/visible，不读取输入框文本）；`KeiScreen`/`KeiSettingsScreen` 仍返回 `readable=false, reason=own_ui`。
- **界面截图**：`screen.screenshot` 新增 `include_screen`（默认 false）：为 true 时要求当前打开非 KEI Screen，`ScreenCaptureService` 在 `ScreenEvent.Render.Post`（先于确认覆盖层绘制）捕获主帧缓冲并缩放最大边 1280 保存；KEI OS 自身页面与无 Screen 时明确拒绝；默认截图仍排除所有 Screen。
- **模拟键鼠**：`InputSimulator` + `InputActions`/`InputSimulationState`/`KeyNames`；`input.mouse_move`、`input.click`、`input.key`、`input.scroll`、`input.text`（PLAY 级写工具，按 `confirmWrites` 确认并支持本次会话允许）。仅操作非 KEI Screen（否则拒绝）；容器界面点击直接经 `MultiPlayerGameMode.handleInventoryMouseClick` 走原版客户端预测+发包（支持拿起/放下/交换等槽位操作），普通界面调用 Screen 输入处理；`input.click` 的按下/释放跨相邻客户端 tick 并在 `KeiClientEvents` 处理 pending release；合成按下状态记录，取消/异常/回合结束/停止释放（`releaseAll`）。
- **回退会话与恢复**：`FallbackSession` 纯状态机；客户端 tick 跟踪从 KEI Screen 打开非 KEI Screen 时开始回退会话，关闭界面且回合结束/空闲后自动重新打开 KEI OS（若之前 KEI 打开）；玩家停止/超时/手动切回 KEI 时清理；`ClientActionGate` 在 overlay 可见、回退界面会话或 KEI Screen 打开时允许写操作，无 Screen 时打开 KEI OS，其它非回退界面返回 false 不抢屏。
- 提示词加入回退优先级规则（仅直接工具不支持时用 gui.screen/input.*，操作后复查，绝不操作 KEI OS，失败让玩家手动处理）；发布产物与测试统计更新。
- 审查加固（2026-12-22，整分支审查后）：`WebSearchTool.alwaysConfirm()` 保证 `web.search` 在 `confirmWrites=false`/operator 下仍按 ALWAYS 策略确认且不归类为写操作；`ServerBlockActions` 通过 `server.execute` 做取消清理（不受工作线程 interrupt 与暂停门禁影响），取消时 `stopUsingItem()`、发送 ABORT、取消 scheduler future、`ItemUseTool` 返回 Cancelled，并用 `BlockBreakGuard` 监听被取消的 `BlockEvent.BreakEvent` 快速报错（`getDestroyProgress<=0` 在开始时拒绝）；`MinecraftForgeConfigAccess` 拒绝且不列出 `mykei` 配置（`config.write` forge 模式无法改 `mykei-client.toml`）；调用确认前先检查 `ActionGate.ensureWritableVisible()`，避免确认后因可见性不一致拒绝；`settings.get`/`config.list` 增加过滤/分页/字符预算（`catalogTotal/catalogOffset/nextOffset` 与 `total/offset/configs/nextOffset/entriesTruncated`），在默认 8000 字符限制下保持合法 JSON；确认卡片按内容多行换行并动态增高、聊天裁剪到卡片上方，操作 HUD 改在 `ScreenEvent.Render.Post` 绘制（截图仍先于 HUD/覆盖层）；关闭 KEI OS/Esc 会取消 pending 确认（DENY）并停止动作，UI 停止按钮走 `KeiService.stopActive()`；回退中输入/关闭会用 `expectedScreen` 检测手动切换并重置（不抢焦点），工具活动时间窗触发回退会话（不把设置页链接等误判为回退），合成/真实键鼠输入可中断回退中的动作；请求指定方块面时要求该面是视线首次到达的面；`OptionsAccess.keybindConflicts` 返回冲突绑定提示；日志/配置/审计/预览使用动态 API Key 脱敏；服务器停止时取消挂起的 scheduler/bridge 等待。
- 复审加固（2026-12-22，commit d7f6b6b、2df4a1e、cdb2ac7）：`KeiSettingsScreen` 上的确认覆盖层恢复（`isOverlayEligible` 仅排除 `KeiScreen`）；关闭 KEI OS 且有 pending 确认时调用 `KeiService.stopActive()` 停止整个回合；`ToolContext.maxResultChars` 传入 `settings.get`/`config.list`，`settings.get` 同时对 `options` 与 `catalog` 过滤/分页并预算（`optionsTotal/optionsOffset/nextOptionsOffset`），`config.list` 支持 `entriesOffset/nextEntriesOffset`；`ActionEventGuard` 改为每次调用前 clear、调用后 consume（不再用全局时间窗），`BlockBreakGuard` 同样 clear/consume，Forge `RightClickBlock`/`LeftClickBlock`/`EntityInteract(Specific)`/`AttackEntityEvent` 取消（含 `useBlock/useItem` 软拒绝）在 `block.use/mine`、`entity.interact/attack` 报告 blocked，`entity.interact` 走 `ForgeHooks.onInteractEntityAt` + `Entity.interactAt` 再回退 `interactOn`；Forge 配置值经 `redactJson`（含列表递归）模式脱敏，`describeRaw` 仅供备份/回滚保留原值；`SecretRedactor` 模式集中共享到预览/审计/错误/日志/配置，单双引号敏感键、裸 `key` 边界与 `Bearer/Basic` 令牌启发式（避免 `basic configuration` 误报）；`ServerBlockActions` 每 tick 校验玩家存活/非观察者/连接/同维度失效并中止，`useItem` 区分 cancel/timeout/abort 用 `stopUsingItem`；`FallbackSession.onTick` 纯状态机处理手动切屏重置与快速关闭恢复；`CommandService` 用 Brigadier `ParseResults` 区分解析成功（0 返回值也算成功）；其余小项（容器实际移动数量、HUD 缩放、输入释放归属、参数 trim、空列表数字类型、回退输入释放去重等）一并处理。最终复审无 Critical/Important，当时 208 单测通过。
- 实测后能力补齐（2026-12-22，用户手动测试反馈）：`ToolRegistry` 修正确认策略：只有 `tool.permission()==OPERATOR` 的工具（`command.run`/`config.write`/`settings.set/rollback`）逐次确认且禁止会话允许；`PLAY` 级工具（`block.use` 等）即使在 operator 权限下也遵循 `confirmWrites` 并允许“本次会话允许”。`maxToolRounds` 默认与测试实例改为 32（范围 1~64）。`command.run` 新增 `commands` 数组（1~16 条，单次确认顺序执行，单任务返回逐条结果），保留单 `command` 兼容。新增玩家能力（PLAY，逐次确认/可会话允许）：`player.move_to`（方块脚下坐标 + 安全地面/2 格净空校验，A* 寻路限 32/64 格，支持 1 格上台阶与 1~3 格落差，`connection.teleport` 同步客户端且不改视角）、`player.look_at`（方块中心/坐标/实体 entityId 计算 yaw/pitch）、`player.rotate`（设置 yaw/pitch，pitch -90~90）；直接交互工具本身仍不隐式改视角/位置。新增批量工具：`block.use_many`（1~32 个目标一次服务端任务顺序执行，逐项返回 ok/error）、`container.take_all`（合并同类堆叠+空槽尽量搬空容器）、`container.put_all`（按 itemId 或主手物品将背包 0~35 槽批量存入容器）。提示词更新：优先批量接口、用 `player.move_to` 靠近建造位置后再执行 play 操作、需要时显式使用 `player.look_at`/`player.rotate`，并说明 play 会话允许与 operator 逐次确认区别。单测新增 `ToolRegistryTest` 确认策略、`CommandRunToolTest` 批量、`WalkPathfinderTest`、`PlayerToolsTest`、`ContainerBulkToolsTest`、`BlockToolsTest` 批量等；2026-12-23 精简 7 个低价值/重复用例后共 210 通过。
- 已知边界：2026-12-22 新增的 `player.move_to`/`player.look_at`/`player.rotate`、`block.use_many`、`container.take_all`/`container.put_all`、`command.run.commands` 尚待实机复验；`input.scroll`/`input.text` 目前仅 fake 单测覆盖，未实机验证；容器 `input.click` 走 PICKUP 语义（未支持 Shift 快速移动/拖拽/模组自定义 `slotClicked` 覆盖），`input.mouse_move` 对原版普通控件 hover 可能只在下一次点击/渲染更新；模组自定义 Screen 的控件/槽位兼容性为尽力而为，失败时提示玩家手动操作；合成台 GUI 理论走回退（容器/按钮点击已实机验证）；`settings.get`/`config.list` 在极低 `maxResultChars`（如 500）下固定字段/元数据仍可能超限；`CommandService.success` 表示语法解析成功，运行期返回 0 时需结合 `result/output` 判断；回退 2 秒工具活动窗内手动切屏仍可能被识别为工具发起；Forge 备份 manifest 对模式敏感值保留原始旧值以便回滚（仅本地）。

### 5.9 MCP-ready（后续阶段）

- Tool Registry 的 `name/description/inputSchema/permission` 可直接导出 MCP tool 定义；
- 后续提供本地 HTTP/MCP（`127.0.0.1`，token 认证，默认关闭），复用同一执行与权限层；
- 外部 agent（OpenCode / Claude Code / Codex）连接后获得与内置 agent 相同的工具与权限边界。

### 5.10 多人 / 服务端（后续阶段）

- 第一版只保证单人（integrated server）。
- 后续拆分为客户端 UI/agent + 服务端 companion：服务端工具（世界、任务、服务端命令、服务端配置）由服务端模组执行并校验权限；客户端工具留在客户端。

## 6. 项目结构（当前实现）

```text
my-KEI/
├── build.gradle / gradle.properties / settings.gradle
├── src/main/java/top/qwind/mykei/
│   ├── MyKeiMod.java            # 模组入口、事件注册、配置
│   ├── action/                  # 服务端直接动作、调度、寻路、回退输入
│   ├── agent/                   # LLM 客户端、tool-calling 循环、上下文/预算
│   ├── client/                  # /kei、KEI OS Screen/设置页、确认覆盖层、HUD、截图、输入模拟
│   ├── config/                  # ForgeConfigSpec、颜色/密钥脱敏
│   ├── knowledge/               # 物品/配方/任务/模组索引与检索
│   ├── session/                 # append-only 会话 JSONL 持久化
│   ├── tool/                    # KeiTool、Registry、权限、审计、结果封装
│   │   ├── game/                # 基础/命令/直接交互/回退工具
│   │   ├── knowledge/           # 知识类只读工具
│   │   ├── settings/            # 设置/配置读写工具
│   │   └── web/                 # web.search
│   ├── util/                    # 线程等工具
│   └── web/                     # 搜索客户端与解析
│   ├── script/                  # （规划，M5）Rhino 沙箱、脚本调度、取消
│   └── integration/             # （规划，M2/M6）FTB Quests / EMI / JEI 等可选集成
├── src/main/resources/          # mods.toml、lang、assets、字体
├── docs/                        # 现行文档 + archive/ 历史归档
└── README.md                    # 用户维护的产品说明
```

Java 包名已确认为 `top.qwind.mykei`；当前没有 `script/` 与 `integration/` 实现目录。

## 7. 风险与待验证点

1. **GregTech / 模组配方读取**：当前仅接原版 `RecipeManager`；GTCEu Modern 配方未必都在其中，需要验证 EMI API、GTCEu recipe API 或 KubeJS 数据的接入方式（Monifactory 独立副本兼容性冒烟仍待做）。
2. **FTB Quests 进度 API**：任务书 SNBT 文本解析已完成并在 Monifactory 验证；进度读取通过可选反射 provider 接入客户端同步的 TeamData（`quests.progress`），其他任务书模组需新增 `QuestProgressProvider`，未知模组只能走定义/截图兜底。
3. **Rhino 沙箱逃逸风险**：M5 尚未开始；后续需写安全测试（禁止 `java.type`、`Packages`、反射、文件、网络），并设置指令/时间预算。
4. **DeepSeek tool calling / 流式**：tool calls、多轮工具调用与图片输入已在 `deepseek-flash` 实测；当前只实现非流式，流式 delta 尚未实现。
5. **GUI 操作与设置修改**：设置/配置写入流程已实现并验证；Screen 控件/槽位反射在 221 模组 Monifactory 环境的兼容性仍待独立副本冒烟，模组自定义 Screen 仅尽力支持。
6. **性能**：索引异步构建、工具结果分页/截断已实现；大型整合包（221 模组）下启动与索引性能仍待 Monifactory 环境验证。
7. **IP / 命名**：`my-KEI` 是对 Blue Archive Kei 的名字致敬；公开仓库不得使用官方素材（README 目前没有单独声明，公开发布前建议由用户确认补充）。
8. **许可证**：已确认为 GPL-3.0。参考既有项目时注意 AURA 为 All Rights Reserved，不能复制其代码；Synapse/mc-blockpilot/PackMind 等为 MIT/Apache-2.0，与 GPL-3.0 不兼容，只能借鉴思路，不能复制代码。
9. **快捷键冲突**：`Shift+F8` 已通过 Forge `KeyMapping` 带 `KeyModifier.SHIFT` 注册并在 `my-KEI-Test` 验证；Monifactory 中 F8 已分配给 AURA，仍需在整合包独立副本确认 `Shift+F8` 不会误触 AURA。

## 8. 决策记录

| 决策 | 结果 |
| --- | --- |
| 项目名 / 模组 ID / 指令 | `my-KEI` / `mykei` / `/kei` |
| Java 包名 | `top.qwind.mykei` |
| 许可证 | GPL-3.0（GPLv3，仓库提供 `LICENSE` 全文） |
| 默认权限与写确认 | `observe`；PLAY 写操作逐次确认（可本次会话允许）；OPERATOR 级工具默认每次单独确认；所有权限确认卡提供「全部接受」（`ALLOW_ALL`，本会话后续确认全部跳过，无需二次确认） |
| UI 名称 / 呼出方式 | `KEI OS`；`/kei` 客户端命令或 `Shift+F8` |
| 产品特性（README） | 全知（含用户允许时的网络搜索，核心已实现）、全能（实现中，核心已实现；脚本沙箱/完整合成等未做）、角色扮演/角色卡（待实现） |
| 形态 | 游戏内自带 UI（玩家侧；agent 看不到该 UI） |
| 架构路线 | C：模组内完整 agent 循环 + MCP-ready 工具层 |
| 平台 | Minecraft 1.20.1 Forge 47.x，Java 17；首个目标 Monifactory |
| 默认 LLM | DeepSeek（OpenAI 兼容），可切换其他端点/Ollama |
| 权限模型 | observe / play / operator + 确认 + 审计 + 回滚 |
| 脚本 | Rhino 沙箱 JS，仅白名单工具 API（M5 规划，尚未实现） |
| 全能底座（Plan 1） | 已实现（2026-12-22）：权限设置页、operator 逐次确认、`/kei stop`、动作 HUD/取消、private singleplayer `command.run`（permission 4）、`settings.get/set/rollback`、`config.list/write`（Forge + raw 配置，备份/回滚/敏感保护）；147 单测 + my-KEI-Test 实机验证 |
| 直接交互（Plan 2） | 已实现（2026-12-22）：`block.use/mine`、`item.use`、`entity.interact/attack`、`inventory.select/move`、`container.read/take/put`、`chat.send` + `world.scan` entityId + 槽位统一；每 tick 调度/触及/视线/取消；167 单测 + my-KEI-Test 实机验证 block.mine/container/inventory/chat 与视角不变 |
| 回退层（Plan 3） | 已实现（2026-12-22）：确认覆盖层（不替换目标界面、拦截输入/吞掉 release）、结构化 `gui.screen`、`screen.screenshot(include_screen)`、`input.mouse_move/click/key/scroll/text`、`FallbackSession` 自动恢复；整分支审查发现的取消/确认/可见性/分页/HUD/长确认卡/隐藏面等问题已修复并补测 |
| 实测补齐（2026-12-22） | 修正确认策略（play 工具在 operator 下也可会话允许；operator 工具仍逐次确认）、`maxToolRounds` 默认 32、`command.run` 批量命令、`player.move_to/look_at/rotate`、`block.use_many`、`container.take_all/put_all`；210 单测通过 |
| 测试精简（2026-12-23） | 删除 7 个低价值/重复用例（元数据与 schema、默认值、纯格式化/字符串辅助、与现有测试重复的集成/兼容覆盖），将最大命令长度边界并入 `CommandRunToolTest`；210 单测通过 |
| 外观改造（2026-12-23） | 原创 SVG 光环图标接入模组列表/README/KEI OS 顶栏；`KeiTheme` token + 自绘控件层（按钮/输入框/选项卡/开关/滑条）替换原版控件，新增 `uiOpacity`（40–100，默认 100）设置；216 单测通过 |
| 长程任务与表格/全部接受（2026-12-23） | `maxToolRounds` 默认 64（范围 1–256）；Markdown 增加 GFM 管道表格渲染（块级边界终止、反斜杠转义、窄宽动态内边距、消息渲染缓存）；确认卡新增 `ALLOW_ALL`「全部接受」按钮（全权限、本会话后续免确认，顶栏提示可撤销，审计记录 approval 来源）；修复确认卡多行操作警告重叠、滑条步进吸附、主界面窄宽度输入框/按钮重叠；右侧栏改为 `1/2/3` 互斥 tab 按钮轨（再次点击当前 tab 收起，各数据项独立小卡片，上下文进度条/模型上限，缓存命中率无进度条，现实时间卡片，溢出可滚动）；232 单测通过 |
| 任务书进度（2026-12-23） | 新增可选 `QuestProgressProvider`/`QuestProgressRegistry` 抽象与 FTB Quests 进度 provider（反射读取客户端同步 TeamData：完成/进行中/未开始、百分比、时间、未领取奖励；不依赖打开任务书页面，不增加编译依赖）；`quests.search/chapters/chapter` 附加实时进度，新增 `quests.progress`（汇总/筛选/分页/当前查看任务），其他任务书模组后续只需加 provider，未适配时降级定义/截图；234 单测通过 |
| 复制/直连合成/扩展存储（2026-12-23） | 围栏代码块卡片 + 剪贴板复制按钮（`CodeBlockLayout`）；新增 `inventory.craft`（真实配方模拟、3×3 自动使用 4 格内工作台、批量原子写入、工具返还物）；provider 化玩家存储（Curios/精妙背包/ToolBelt/通用物品 `IItemHandler`）与 `storage.list/read/take/put/take_all/put_all`；`container.*` 支持方块 `IItemHandler`；`player.inventory` 合并 `curios`/`storages`；250 单测通过 |
| 长任务体验修正（2026-12-23） | `maxToolRounds` 默认改为 0（不限制工具调用轮数；正数保留为可选安全上限，范围 0–10000）；系统提示词明确忽略历史消息里旧的 8/64 轮上限说法与过时能力描述；`recipes.lookup` 每个原料槽最多列 4 个候选并附带 `ingredientAlternativeCounts`，避免长工具 tag 截断导致原料数量误读；`container/storage.take_all/put_all` 在 `moved=0` 时返回明确错误而不是成功空结果；253 单测通过 |
| 当前阶段 | M0–M2 核心 + 全能三阶段 + 实测后 play 能力补齐 + 暗色终端 UI 控件统一 + 长程任务/表格/全部接受/可收起右侧栏/任务书进度 provider + 代码块复制/直连合成/扩展存储 provider/无固定工具轮数上限已实现并通过 253 个单测；标签 `v2.0.ef08419` 已推送；后续待人工复测、Monifactory 兼容性冒烟与发布状态确认 |
