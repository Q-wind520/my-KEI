# my-KEI 全能（Omnipotence）设计

> **归档文档（2026-12-23）**：本文是已完成的历史设计，不再维护；实际完成状态以 [ROADMAP](../../ROADMAP.md) 与 [HANDOFF](../../HANDOFF.md) 为准，当前架构见 [DESIGN](../../DESIGN.md)。

> **2026-12-22 实测后修订（用户反馈）**：原设计曾声明不做移动/转视角并要求 operator 权限下所有 mutating 工具逐次确认；经用户实机测试后修订为：
> - 仅 `tool.permission() == OPERATOR` 的工具（`command.run`、`config.write`、`settings.set`、`settings.rollback`）逐次确认且禁止会话允许；`PLAY` 级工具（放置/破坏/交互/容器/移动/视角）在 `confirmWrites=true` 时支持一次确认后“本次会话允许”，即使当前权限为 operator。
> - 新增 `player.move_to`（安全寻路移动）、`player.look_at` / `player.rotate`（显式视角控制）、`block.use_many`、`container.take_all` / `container.put_all`、`command.run.commands` 批量命令，并提高默认 `maxToolRounds` 到 32；直接交互工具仍不隐式改视角/位置。
> - 以下历史文本中的“不得移动/转视角/禁止平面视角”等条款以本节修订为准。

- 状态：已实施并归档（历史设计；实测修订见顶部说明）
- 日期：2026-12-22
- 范围：README 特性「全能」的第一期实现设计——权限接线、任意 `/` 命令、设置/配置读写、不转视角的直接交互、以及可选的键鼠/读屏回退层
- 不在本期：M5 Rhino 脚本沙箱、M6 多人服务端 companion、角色扮演/角色卡

## 1. 意图与背景

README 对「全能」的描述是“让 KEI 完成某件事，为了王女她将践行所及的一切”。用户明确了期望形态：

1. KEI 可以执行**任何 `/` 命令**；在单人存档中按用户决定**直接以最高权限（permission level 4）**执行，不受存档是否开启作弊限制。
2. KEI 可以读写**任何设置**：Minecraft 客户端选项、Forge 模组配置，以及模组自己的配置文件（带备份/回滚）。
3. “玩家接管”不要求转动玩家视角：优先**直接与触及范围内（可及）的方块、实体或物品交互**；模拟键鼠和读取屏幕是**可选的回退项**，只用于直接通道无法处理的界面。
4. 保留原有安全模型：observe / play / operator 三级权限、写操作确认、审计、停止/取消。

### 现状（2026-12-22，HEAD `0dd0c35`）

- 已有 20 个只读工具（全知）、Tool Registry（`PermissionLevel`、确认接口、60 秒超时、审计日志、结果截断）、KEI OS 确认卡片、UI 停止按钮、append-only 会话存储、API 实时配置。
- `KeiChatController.executeTurn` 把权限硬编码为 `PermissionLevel.OBSERVE`；配置里的 `defaultPermission` 与 `confirmWrites` 均未接线，也没有权限切换 UI。
- 没有任何 `play` / `operator` 工具；`ToolRegistry` 的 `sessionApproved` 只按工具名缓存，审计只记录参数 key 不记录实际参数（含 `argKeys`，不含命令/值），`KeiTool.execute(args)` 拿不到取消令牌。
- 已有 `settings.get`（只读部分 Options）、`config.read`（只读文件 + 脱敏 + 路径越界保护）、`world.scan`（无实体 ID）、`gui.screen`（仅 class/title，屏蔽 KEI OS）、`screen.screenshot`（排除 KEI OS，可作视觉输入）、`player.inventory`（部分槽位）。
- `/kei` 客户端命令打开 KEI OS；没有 `/kei stop` 命令。`KeiScreen.isPauseScreen()` 返回 `false`，KEI OS 打开时单人世界继续运行。
- 单测 92 个全部通过；纯净 Forge 测试实例 `~/.minecraft/versions/my-KEI-Test`。

## 2. 目标 / 非目标 / 反目标

### 目标

1. **权限实时生效**：设置页新增权限页；`observe` / `play` / `operator` 与 `confirmWrites` 从配置读取并在运行时立即生效；KEI OS 显示当前权限与执行中的动作。
2. **单人 integrated server 直通**：新增动作执行层，所有会改变游戏状态的动作都在服务端线程通过原版/Forge 逻辑执行；拒绝在非单人环境执行命令与直接交互。
3. **命令通道**：`command.run` 可在单人世界以 permission level 4 执行服务端已注册的任意命令，捕获输出并返回结果。
4. **设置与配置读写**：`settings.get` 扩展为完整 Options 目录；新增 `settings.set`、`config.list`、`config.write`、`settings.rollback`（备份、diff、确认、验证、失败自动回滚）。
5. **直接交互（不转视角）**：按坐标/实体 ID/槽位对可及的方块、实体、物品与容器执行交互；不修改玩家 yaw/pitch，不伪造视角；遵守触及距离与视线检查、工具耐久、冷却、原版/Forge 事件与游戏模式限制；跨 tick 动作可取消。
6. **可选回退**：扩展 `gui.screen` 为结构化界面读取；`screen.screenshot` 支持在非 KEI 界面上捕获界面画面；新增模拟键鼠工具操作非 KEI Screen；KEI OS 自动恢复。
7. **安全与可观测**：operator 工具每次调用单独确认且永不走“本次会话允许”；确认卡片显示可读的实际命令/diff；审计记录脱敏后的实际参数摘要；取消令牌贯穿工具执行；`/kei stop`、UI 停止、Esc/关闭 KEI OS、真实游戏输入都能中断进行中的动作。
8. **测试与验证**：纯逻辑尽可能 JUnit 覆盖；其余在 `my-KEI-Test` 实机验收（含成就截图证据）；Monifactory 独立副本可做兼容性冒烟。

### 非目标

- 不做多人服务器直通或反作弊绕过；没有 integrated server 时不执行 `command.run` 与直接交互。键鼠/读屏回退是本地客户端行为，不保证服务器接受。
- 不做服务端 companion（后续 M6）。
- 不做 Rhino 脚本沙箱（后续 M5）。
- 不做寻路、自由移动、自动飞行、自动转视角；需要位移时可用最高权限命令（如 `/tp`）或回退键鼠（仅界面范围，见 §5.6）。
- 不做任意模组 GUI 的服务端“静默菜单”自动化：直接通道只覆盖原版/Forge 路径与 `Container` 方块实体；自定义 GUI 与合成台等走回退层。
- 不允许通过工具写 `mykei-client.toml`（KEI 自己的设置页是唯一写入口）；`config.read` 仍脱敏。
- 不提供世界回滚：`command.run` 的 `/fill`、`/kill` 等没有世界级撤销；靠确认卡片展示原始命令 + operator 逐次确认 + 审计。

### 反目标（即使能工作也算失败）

- 修改玩家视角（yaw/pitch）、发送视角包或把玩家传送/旋转来“凑”交互。
- 绕过 Forge 保护事件或直接改方块/背包来跳过工具耐久、攻击冷却、容器槽位规则与游戏模式限制。
- 在多人环境尝试访问服务端内部对象或伪造权限。
- 把 API Key、其他模组密钥或完整敏感配置写入日志、审计、确认卡片或模型上下文。
- 静默修改设置/配置：没有 diff、没有备份、没有确认或无法回滚。
- operator 操作被“本次会话允许”或 `confirmWrites=false` 自动放行。
- 回退输入操作 KEI OS 自身界面，或把 KEI OS 像素发给模型。
- 确认卡片关闭后仍继续执行需要确认的写操作。

## 3. 约束

- Minecraft 1.20.1、Forge 47.4.28、Java 17；模组纯客户端（`clientSideOnly=true`）。
- 单人存档中 integrated server 是世界权威；客户端 `LocalPlayer` 与服务端 `ServerPlayer` 是两个对象，需分别走客户端线程与服务端线程。
- KEI OS 为非暂停 Screen；KEI OS 打开时世界继续 tick，这是跨 tick 动作能推进的前提。
- 必须与 220+ 模组共存：优先 Forge 事件/API，不新增 Mixin；`Options` 私有字段用 `ObfuscationReflectionHelper` 或等价方式安全访问；交互尽量调用原版方法让 Forge 事件正常触发。
- 工具名需符合 DeepSeek 约束 `^[a-zA-Z0-9_-]+$`（现有 OpenAiClient 对点号做双向映射）。
- 所有新 UI 文案进 `assets/mykei/lang/en_us.json` / `zh_cn.json`，沿用主题色/字体/字号。
- 既有 append-only 会话语义、API Key 安全约束、README 由用户维护的约束不变。
- 确认流程中 `KeiChatController` 等 60 秒超时自动拒绝；确认请求需要 KEI OS 可见（见 §5.8）。

## 4. 方案选择

| 方案 | 描述 | 结论 |
| --- | --- | --- |
| **A. 单人 integrated server 直通 + 客户端回退层（选定）** | 写动作在服务端线程调用原版/Forge 逻辑；命令以玩家身份 + permission 4 走 `Commands.performPrefixedCommand`；客户端只负责设置读写、界面读取/截图和可选的键鼠回退；不改视角 | **选定**。单人最稳、最贴近原版规则、无需 Mixin，直接满足用户“最高权限 + 直接交互 + 回退”的要求 |
| B. 客户端构造/发送交互包 | 客户端直接向服务器构造 `ServerboundUseItemOnPacket` 等包，模仿原版交互 | 多人部分可用，但容易被服务器校验/反作弊拒绝，拿不到最高命令权限，仍依赖 GUI 回退；不作为主通道 |
| C. 客户端 + 服务端 companion | 拆双端模组，由服务端模组执行并校验 | 多人最可靠，但打破纯客户端定位，留待 M6 |

选择 A 的代价：多人模式下 `command.run` 与直接交互不可用（明确报错）；未来做 companion 时复用同一动作抽象即可。

## 5. 详细设计

### 5.1 权限、确认与审计接线

#### 权限来源
- `KeiConfig` 新增 `permissionLevel()`（解析 `defaultPermission` 为 `PermissionLevel`，非法值回退 `OBSERVE`）、`updatePermission(String)`、`updateConfirmWrites(boolean)`，均 `.set()` + `ModConfig.save()`，立即生效。
- `AgentRuntime` / `KeiChatController` 每次工具调用时取当前权限（通过权限 supplier；保留现有 `PermissionLevel` 参数重载用于测试）。默认权限仍为 `observe`。
- 设置页 `KeiSettingsScreen` 新增第 4 个页签「权限」（API / 主题与字体 / 权限 / 关于与赞助）：
  - 三档单选项 observe / play / operator，各带一句能力说明；选择 operator 时显示醒目警告（“可执行任意命令、修改任意设置与配置，写操作仍逐次确认”）。
  - `confirmWrites` 开关（“写操作每次确认”，默认开）。
  - 保存后立即生效并写入 `config/mykei-client.toml`；所有文案中英双语。
  - KEI OS 主界面/侧栏显示当前权限等级标签（配色区分，operator 用警示色）。

#### ToolRegistry 策略
- `KeiTool` 增加：
  - `default boolean mutating()`：写操作语义标记；新增写工具声明 `mutating=true`、`requiresConfirmation=true`。
  - 独立的强制确认标记（等价于确认模式 NONE / MUTATING / ALWAYS，如 `alwaysConfirm()`）：现有 `web.search`（OBSERVE + `requiresConfirmation=true`）必须保留“每次/本次会话需用户显式允许”的既有产品规则，标记为 ALWAYS，不受 `confirmWrites=false` 或权限等级影响。
  - `default String preview(JsonObject args)`：给确认卡片与审计用的可读摘要（命令原文、设置 old → new、配置 diff 摘要、方块坐标/实体名等）；默认 `tool + args` 截断。调用前经 `SecretRedactor` 脱敏。
  - `default ToolResult execute(JsonObject args, ToolContext ctx)`，默认委托旧 `execute(args)`；`ToolContext` 提供取消检查（`BooleanSupplier cancelled`）和 `ActionController` 等，旧工具无需改动。
- `ToolRegistry` 注入确认策略（`confirmWrites` 读取 + 权限判断）和 `SecretRedactor`：
  - 判定顺序：
    1. 强制确认 ALWAYS（如 `web.search`）→ 始终确认，**不**受 `confirmWrites=false` 影响；允许“本次会话允许”（保持既有 `web.search` 行为）。
    2. MUTATING 且 `permission == OPERATOR` → 始终逐次确认，忽略 `confirmWrites=false` 与 `sessionApproved`；确认卡片不提供/不生效“本次会话允许”。
    3. MUTATING 且 `permission < OPERATOR` → `confirmWrites=true` 时确认（`ALLOW_SESSION` 可按工具名放行本次会话）；`confirmWrites=false` 时跳过确认。
    4. NONE（只读且无强制确认）→ 不确认。
  - 确认请求：摘要使用 `tool.preview(args)`（脱敏、截断）；传给 `ConfirmationHandler` 的 toolName/args 保留以兼容现有卡片；operator 工具带权限标记。确认超时/拒绝语义不变。
- **确认覆盖层（Confirmation Overlay）**：把确认卡片从 `KeiScreen` 的专属绘制中抽成可在任意屏幕上显示的共享覆盖层（presenter/renderer + 输入拦截）。
  - 当已有非 KEI Screen 打开（例如回退层正在操作箱子/合成台）而需要确认时，覆盖层绘制在当前 Screen 之上并拦截确认期间的鼠标/键盘输入（防止误点底层界面），**不替换、不关闭**目标 Screen；批准/拒绝后仍在同一目标 Screen 上继续。
  - 当前没有 Screen 时，在客户端线程自动打开 KEI OS 显示确认卡片（游戏暂停时不弹，请求按超时/拒绝处理）。
  - KEI OS 打开时复用同一确认逻辑（外观/按钮行为一致）；operator 不显示“本次会话允许”。
- **写操作可见性前置条件**：任何 mutating 工具（或回退 `input.*`）执行前必须处于以下之一：KEI OS 已打开；确认覆盖层正在显示；当前处于 KEI 发起的回退界面会话（非 KEI Screen）。若只读回合在 KEI OS 关闭后继续运行、随后模型发起写工具（包括 `confirmWrites=false` 的 play 写操作），客户端线程先自动重新打开 KEI OS 再执行（让用户看到 HUD 并可停止）；若自动打开失败（游戏暂停等）或用户随即关闭/停止，则取消该写操作并停止当前回合。只读问答不受此限制，仍可在 KEI OS 关闭后后台完成。
- 审计：`argKeys` 保留，同时增加 `preview`（脱敏摘要）与 `permission`/`confirmed`/`ok`/`error`/`durationMs`；可选 `argsSummary` 截断（如命令/设置新值/diff 头 500 字符），由 `AuditLogger` 统一 redact。禁止把原始配置全文或敏感键写入审计。

#### 取消与中断
- `ToolRegistry` 在工具执行前、执行中（新工具通过 `ctx.cancelled()`、等待 future 时轮询/取消）、执行后检查取消；取消结果 `ToolResult.error("Cancelled")`。
- `/kei stop`：在 `RegisterClientCommandsEvent` 为 `/kei` 增加 `stop` 子命令（客户端命令），调用 `KeiService.controller().stop()` 并取消当前动作/回退输入；即使 KEI OS 关闭也可从聊天执行（聊天打开时世界继续 tick？单人聊天 Screen 不是 pause screen，所以动作仍在推进，命令会生效）。
- UI 停止按钮继续调用 `controller.stop()`；`stop()` 同时通知 `ActionController.cancel()`。
- 存在进行中的写动作时：
  - 关闭 KEI OS（含 Esc）触发 `controller.stop()`（只读问答在 KEI OS 关闭后仍可后台继续，保持现状）。
  - KEI OS 未打开且玩家产生真实游戏输入（移动键、鼠标点击/按键、攻击/使用）时取消动作并停止当前回合；KEI OS 打开时玩家输入属于 UI，不会误触发（只在键鼠回退界面操作期间需特殊处理，见 §5.6）。
- 跨 tick 动作被取消时必须做清理：中止挖掘（发送原版 ABORT 语义）、停止使用物品、释放所有模拟按键/鼠标状态、清除 HUD 指示。

### 5.2 单人与线程架构（新增 `top.qwind.mykei.action`）

- `IntegratedServerBridge`（或合并进 `ActionService`）：
  - **私人单人环境判定**（`isPrivateSingleplayer`）：客户端线程取 `Minecraft.getInstance().getSingleplayerServer()` 非 `null`，且 integrated server 当前在线玩家数（`playerList.getPlayerCount()`）等于 1（仅本地主机玩家）。不满足时（多人服务器、未进世界、LAN 共享且已有其他玩家在线、或游戏暂停）返回明确错误 `"Direct actions require a private single-player integrated server"`。LAN 共享但无其他玩家在线仍按单人；若动作期间有玩家加入导致环境失效，后续调用拒绝并取消进行中的直连动作。`chat.send` 与 `inventory.select` 不走该环境门槛（见 §5.5）。
  - 提供 `callServer(Callable<T>, timeout)`：把任务投递到 `MinecraftServer` 线程（`server.execute` / 等价 API）并用 `CompletableFuture` 等待，异常原样带回；服务端已停止/超时给出明确错误。沿用 `KeiThreads.callClient` 模式，客户端/服务端任务不能互相阻塞等待（先回到调用线程再换线程，避免死锁）。
  - 前置校验：玩家与世界存在、玩家存活且非 spectator（取决于动作）、游戏未暂停（`Minecraft.isPaused()` 时跨 tick 动作无法推进，直接返回 `"Game is paused"`）。
  - 单人存档的“最高权限”只用于 `command.run` 的 `CommandSourceStack.withPermission(4)`；其余直接交互仍使用玩家真实 `ServerPlayer` 与游戏模式。
- `ActionController`（单例/服务持有）：
  - 记录当前进行中的动作（工具名、摘要、阶段、取消令牌、开始时间），同一时刻只允许一个写动作执行（工具调用本身串行，额外做互斥保护）。
  - 对外暴露 `cancel()`、`active()`（给 HUD/侧栏/停止逻辑用）；提供 `awaitServerTicks(predicate, timeout, cancelled)` 之类的每 tick 推进帮助器（服务端 tick 回调中轮询，任务不阻塞服务端线程）。
  - 取消与回合取消（`AtomicBoolean`）合并检查：任一为真即停止。
- HUD 与 UI：
  - 动作进行时在屏幕顶部显示半透明横幅：“KEI 正在执行：<preview> · 按 Esc / `/kei stop` 停止”；仅作提示，不进入模型上下文；KEI OS 打开时也可显示（可放在 KEI OS 内/上方，确保 `screen.screenshot` 不把它当世界内容；若会被截入则调整渲染顺序或排除）。
  - KEI OS 状态栏/活动行显示当前权限与正在执行的工具。

### 5.3 命令通道：`command.run`

- 声明：`name="command.run"`，`permission=OPERATOR`，`mutating=true`，每次确认（operator 策略）。
- 参数 schema：
  - `command`：字符串，必填；允许带或不带前导 `/`（只去掉一个）；空字符串/纯空白拒绝；长度上限 4096 字符。
- 行为（服务端线程）：
  - 要求 integrated server；取当前 `ServerPlayer`。
  - 构造自定义 `CommandSource`（收集 `sendSystemMessage` 文本，输出上限例如 4000 字符，超出标记 truncated），构造 `CommandSourceStack`：以玩家的位置/旋转/维度/实体为上下文（`withEntity(player)`、`withPosition(player.position())`、`withRotation(player.getRotation())`、`withLevel(player.serverLevel())`），`withSource(collector)`（不要 `withSuppressedOutput()`，否则收集不到反馈），`withPermission(4)`。这样 `@s`、`~ ~ ~` 等选择器/相对坐标仍以玩家为执行者，但权限为 4，单人无需开启作弊。
  - 用 `server.getCommands().performPrefixedCommand(stack, normalizedCommand)` 执行；记录返回值、收集的反馈文本；Brigadier 语法/执行错误也通过 collector 捕获并放入结果。
  - 返回 `ToolResult` 数据：`{ ok, command, exitCode/result, output, truncated? }`。`ok` 依据命令返回值与是否解析/执行失败综合判定；失败时仍把 output 交给模型帮助纠正。
  - 命令在服务端线程同步执行，无法中途取消（设计上明确）；取消只在派发前检查。等待超时（如 30 秒）仅返回超时，不强行打断服务端线程；`/stop` 等危险命令由确认卡片展示原文由用户决定。
- 多人/未进世界：返回明确错误；不自动改走聊天发送。

### 5.4 设置与配置读写

#### 5.4.1 Minecraft Options
- `OptionsCatalog`（客户端侧）：定义可读写键目录，每个键包含：`key`、类别、类型（int/double/bool/enum/string/keybind）、取值范围或枚举值、apply 模式（live / reload / restart）、读取/写入方式（`OptionInstance` getter/setter、`Options` 公有字段、`ObfuscationReflectionHelper` 访问私有字段）。
  - 覆盖原版 Options 界面的主要设置：视频（renderDistance、simulationDistance、entityDistanceScaling、fov、fovEffectScale、gamma、guiScale、graphicsMode、particles、fullscreen、bobView、framerateLimit、enableVsync、mipmapLevels、prioritizeChunkUpdates、entityShadows 等）、声音（soundDevice、各 `SoundSource` 音量、narrator、showSubtitles 等）、鼠标（sensitivity、invertYMouse、rawMouseInput）、聊天（chatVisibility、chatOpacity、textBackgroundOpacity、chatLinks、reducedDebugInfo、autoSuggestions、onlyShowSecureChat 等）、控制（keyMappings 按键绑定）、语言（languageCode）以及杂项（autoJump、mainHand、attackIndicator、pauseOnLostFocus、hideGui、highContrast 等）。
  - 资源包选择、模组自定义选项界面不属于 `Options` 字段，分别通过原始配置/回退 GUI 处理；目录中明确列出不支持键并返回 `unsupported`，不假装可写。
  - apply 模式：
    - `live`：`OptionInstance.set()` 更新并在需要时触发回调/界面重算（如 guiScale 需刷新分辨率/布局），再 `options.save()` 写 `options.txt`。
    - `reload`：保存后触发对应重载流程（如语言切换后 `reloadResourcePacks()`，全屏 `toggleFullScreen()`），结果中标注。
    - `restart`：只写盘并提示重启生效。
- `settings.get`（OBSERVE）：保留现有字段兼容侧栏/旧调用；新增 `options` 目录/当前值列表（含 key、value、type、allowed/range、apply、writable）。读取在客户端线程。
- `settings.set`（OPERATOR，mutating，每次确认）：
  - 参数 `{key, value}`（value 用 JSON 原生类型或枚举字符串/按键名）。
  - 流程：客户端线程解析并校验键与值（未知键/越界/非法枚举直接报错并给出可用值）→ 备份 `options.txt` 与旧值（`mykei/backups/<id>/`）→ 应用新值 → `options.save()` → 读回验证 → 失败则自动用备份恢复并返回错误 → 成功返回 `{key, oldValue, newValue, apply, backupId}`。
  - 按键绑定：按 `keyMappings` 的 name 定位（如 `key.<绑定名>`），接受 `key.keyboard.g` 形式/`none`，设置后刷新映射并返回与其他绑定冲突的提示（冲突本身不做拦截或按原版允许，仅警告）。
  - 确认预览：`旧值 → 新值（生效方式）`，附 operator 警告。
- 读/写 Options 都在客户端线程执行；等待结果用 `KeiThreads.callClient`。

#### 5.4.2 已加载的 Forge ModConfig
- `config.list`（OBSERVE）：通过 `ConfigTracker.INSTANCE.configSets()` / `fileMap()` 枚举已加载的 `ModConfig`：modId、type（CLIENT/COMMON/SERVER）、文件名/路径、键路径、当前值（敏感键脱敏）、是否可写。支持按 modId/type 过滤与分页/截断。
- `config.write`（OPERATOR，mutating，每次确认）两种模式：
  1. **Forge 配置值模式**：参数 `{mode:"forge", mod, type?, path, value}`。用 `ForgeConfigSpec` 的 `ConfigValue`（`spec.getValues()` / path 匹配）校验并 `.set(value)`，再 `ModConfig.save()` 触发模组重载事件；返回旧值→新值、生效说明（是否立即生效由模组决定，无法保证时标注可能需要重启/重进世界）。若模组使用的是自定义 `IConfigSpec` 而非 `ForgeConfigSpec`，返回错误并提示用 raw 模式或回退。
  2. **原始配置文件模式**：参数 `{mode:"raw", file, content}`。仅允许 `config/` 下普通文件（规范化路径防 `..`/符号链接越界），禁止 `mykei-client.toml`、`mykei/backups/` 和其它实例外路径；大小上限（如 128KB）。写入前扫描现有文件内容与拟写入内容：若任一方命中敏感模式（如 `apiKey`/`token`/`secret`/`password` 等键名或明显凭据值），**拒绝 raw 写入**并提示使用 Forge 值模式或手动编辑（v1 不支持 `***` 占位符合并，避免用脱敏后的内容覆盖真实密钥或把密钥带回模型上下文）。读取旧内容 → 备份 → 确认卡片展示有界 unified diff → 原子写入（临时文件 + 移动）→ 尽量做格式校验（`.json` 解析、`.toml` 解析；失败则不写入并报错）→ 返回 `restartHint=true`。提示：模组可能在退出时覆写该文件。
  - 敏感键/内容脱敏：键名或文本命中敏感模式（`apiKey`、`token`、`secret`、`password`、`key` 等，复用并扩展 `SecretRedactor`）时，`config.list`/`config.read`/确认预览/审计一律显示 `***`；Forge 值模式拒绝修改敏感键，raw 模式按上述规则整文件拒绝，防止密钥进入模型上下文或破坏原值。
  - 备份写入前先复制目标文件到 `mykei/backups/<id>/` 并在 `manifest.json` 记录 `{id, time, kind, file, key, oldValue, newValue, apply}`（敏感值不记明文，必要时记哈希/占位）。
- 已加载的 `mykei-client.toml` 不通过 `config.write` 修改（KEI OS 设置页负责）；`config.read` 仍可读且脱敏 API Key。

#### 5.4.3 备份与回滚
- 备份目录：`mykei/backups/<timestamp>-<seq>/`（或短 id），每次写入生成一份；保留最近 50 份（用户数据目录，不进入 git）。
- `settings.rollback`（OPERATOR，mutating，每次确认）：
  - 参数 `{backupId?}`，省略时用最近一份；返回该备份的摘要供确认卡片展示（写什么将恢复成什么）。
  - 恢复：Minecraft Options 逐项写回旧值并保存（应用失败时保留错误信息与备份）；Forge ModConfig 写回旧值并保存；raw 文件原样恢复；验证后返回结果。
  - 写操作失败/读回不一致时自动回滚并告知；自动回滚也记审计。
- 备份目录与 `mykei-client.toml` 对 `config.write`/回退输入不可写。

### 5.5 直接交互层（不转视角）

#### 通用规则
- 目标寻址：坐标 `pos`、实体 `entityId`、槽位编号等，不依赖玩家视线；服务端用 `ServerPlayer` + `ServerLevel` 执行。
- **视角不变**：任何直接工具都不得调用 `setYRot/setXRot/lookAt` 或发送视角包；验证时对比调用前后玩家 yaw/pitch/位置不变。
- 可及性与视线（服务端校验，失败返回清晰错误）：
  - 方块：玩家眼睛到目标交互点距离 ≤ 方块触及距离（Forge `BLOCK_REACH` 属性/等价 API，考虑创造模式加成），且默认用 `level.clip(ClipContext)` 从眼睛到目标交互点检查上方没有其它方块遮挡（视线检查；不同动作要求的交互点不同，见各工具）。
  - 实体：眼睛到实体距离 ≤ 实体触及距离（Forge `ENTITY_REACH`），且眼睛到实体位置无方块遮挡。
  - 容器/使用方块：同样先做触及 + 视线检查，再调用原版逻辑（原版/Forge 内部还会再次校验）。
- 游戏模式与保护：spectator 不能交互；创造/生存规则由原版路径决定；Forge 的 `PlayerInteractEvent`（Left/RightClickBlock）、`BlockEvent.BreakEvent`、实体交互相关事件等继续触发，若被模组取消则返回 denied；不直接 `setBlock`/改背包来绕过原版逻辑与掉落、耐久、冷却、菜单槽位规则。
- 线程与同步：所有改动在服务端线程执行，通过原版网络同步到客户端；`inventory.select` 同时同步客户端与服务端的选中槽位（避免客户端手持显示滞后）。涉及客户端读取（如获取玩家当前状态）先回客户端线程取，再投递服务端，避免互相等待。
- 写工具均为 `PLAY`、`mutating=true`、默认逐次确认；play 级允许“本次会话允许”（用户可在确认卡片选）。确认预览展示目标坐标/实体名/物品与动作。
- 跨 tick 动作通过 `ActionController` 在服务端 tick 上推进，带总超时与取消检查；取消时执行原版中止/清理。

#### 工具清单（直接层）

| 工具 | 权限 | 作用与实现要点 |
| --- | --- | --- |
| `block.use` | PLAY | 目标 `pos` + 可选 `face`（缺省按眼睛到方块可见面的射线自动选面）+ 可选命中点偏移；服务端构造 `BlockHitResult`，调用 `ServerPlayerGameMode.useItemOn(serverPlayer, serverLevel, stack, hand, hit)`。覆盖右键方块/使用物品/放置手持方块/按钮拉杆/打开容器界面；返回交互结果与方块状态。不改视角。 |
| `block.mine` | PLAY | 目标 `pos`；触及 + 视线检查后，通过 `ServerPlayerGameMode.handleBlockBreakAction(pos, START_DESTROY_BLOCK, face, maxY, seq)` 按原版规则开始挖掘，由服务端 tick 自然推进（保留硬度/工具/耐久/掉落/创造即时破坏/Forge 事件），`ActionController` 等待方块变为空气或超时；取消时发送 ABORT 语义。不直接调用 `destroyBlock` 绕过时间/事件。 |
| `item.use` | PLAY | 使用当前（或指定手）物品：调用 `ServerPlayerGameMode.useItem`；对可蓄力/需持续使用的物品（食物、弓等）按参数或类型跨 tick 推进并在完成后调用释放/完成逻辑；取消则中止。 |
| `entity.interact` | PLAY | 目标 `entityId`、可选手；触及 + 视线检查后调用 `player.interactOn(entity, hand)`（并处理原版交互后的挥手等），返回交互结果。 |
| `entity.attack` | PLAY | 目标 `entityId`、可选手；触及 + 视线检查、攻击冷却检查（`getAttackStrengthScale` 达标）后调用 `player.attack(entity)` + `swing` + 重置攻击强度计时；尊重原版伤害/击退/事件。 |
| `inventory.select` | PLAY | 切换快捷栏 0–8 槽位；通过正常客户端选中 + 发包同步客户端与服务端，不改变物品与视角；单人/多人均可用。 |
| `inventory.move` | PLAY | 在玩家背包槽位间移动/合并/拆分物品（参数：源槽、目标槽、数量/整组），遵循堆叠上限与原版槽位限制；供整理背包/准备物品。槽位编号与 `player.inventory` 展示统一（0–8 快捷栏、9–35 主背包、36–39 护甲、40 副手）。 |
| `container.read` | OBSERVE | 目标方块 `pos`（需触及 + 视线？观察类可要求触及以避免隔墙透视；若不满足返回错误），若方块实体实现 `Container`（箱子、木桶、漏斗、熔炉等），返回槽位列表与物品；否则提示需打开界面走回退层。 |
| `container.take` / `container.put` | PLAY | 目标 `pos`、容器槽位、玩家背包槽位/数量；直接通过服务端 `Container` API 移动物品（遵守 `canTakeItem`/`canPlaceItem`、堆叠上限、触及 + 视线、`setChanged`），不打开界面、不改变 KEI OS。仅支持 `Container` 方块实体；自定义机器/合成台走 `block.use` 打开界面 + 回退键鼠。 |
| `chat.send` | PLAY | 以玩家身份发送一条普通聊天消息（不用于命令；命令走 `command.run`）；单人/多人均可用，走正常连接发送。 |

辅助调整：
- `world.scan` 返回的实体增加 `entityId`（`entity.getId()`），让模型能寻址目标；方块结果可标注是否带 `Container` 方块实体（方便选择 `container.*`）。
- `player.inventory` 统一并明确槽位编号（保留已有字段，补充 `slot` 数字与区域含义）。

#### 暂不直接支持、交给回退/后续
- 合成台与模组自定义机器 GUI 的槽位操作、任务书/设置界面等 Screen 交互：走 §5.6 回退层。
- 玩家移动、跳跃、转视角：不做；位移可用命令（如 `/tp`）或玩家自己操作。
- 需要服务端菜单对象语义的特殊容器：报错并提示回退。

### 5.6 回退层：读屏 + 模拟键鼠（可选）

定位：只处理直接通道覆盖不了的界面（自定义机器 GUI、合成台、任务书等），不操作 KEI OS 自身；不使用视角转动/鼠标视角移动。

#### 界面读取
- 扩展 `gui.screen`（OBSERVE）：
  - 当前为 `KeiScreen` / `KeiSettingsScreen`：保持 `readable=false, reason=own_ui`（增加识别 `KeiSettingsScreen`）。
  - 当前无 Screen：`screen="none"`，可附带玩家/世界上下文提示。
  - 其它 Screen：返回 `screen` 类名/标题、是否容器界面；针对 `AbstractContainerScreen` 返回菜单槽位列表（slot 索引、屏幕坐标/bounds、物品 id/count、是否可点击）与容器区信息；针对一般 Screen 返回可见控件树（按钮/输入框/复选/滑块/自定义 widget 的类名、bounds、文案、active/visible），通过公开渲染列表/受保护字段兼容访问（失败则降级返回空并标注）。
  - 所有结果有数量/字符上限并分页或标注截断；不泄露 KEI OS 内容。
- `screen.screenshot` 扩展：
  - 保持默认行为（世界 + HUD，排除任何 Screen，包括 KEI OS）。
  - 新增可选参数 `include_screen=true`：当前 Screen 为非 KEI Screen 时，在该界面绘制完成后捕获完整画面并作为视觉消息附加（供回退定位控件/槽位）；当前 Screen 为 KEI OS/设置页时拒绝该模式（返回错误或退回默认），防止模型看到自身 UI。仍保存到 `mykei/screenshots/` 并走现有图片附加管线。

#### 模拟键鼠工具（`input.*`，PLAY，mutating，默认确认）
- 目标：当前 `Minecraft.screen` 必须存在且不是 `KeiScreen`/`KeiSettingsScreen`，否则拒绝（`"Input fallback refuses to operate KEI OS"`）。
- 工具：
  - `input.mouse_move`：移动当前界面内虚拟指针到 `(x, y)`（更新 Screen 悬停状态/槽位 hover）。
  - `input.click`：在 `(x, y)` 对指定按键（左/右/中）执行按下 + 释放（必要时先移动指针），直接驱动 `Screen.mouseClicked` / `mouseReleased`（容器界面确保 `hoveredSlot` 与坐标一致；右键拆分/拖拽等尽量按原版点击流程）。
  - `input.key`：按 GLFW 键名/键码向当前 Screen 发送按下并释放（或单独 press/release），带可选修饰键（Shift/Ctrl/Alt）；用于 Esc 关闭界面、Tab 切槽、快捷键等。
  - `input.scroll`：在 `(x, y)` 滚动指定 delta。
  - `input.text`：把文本输入到当前焦点输入框（按 `charTyped`/输入框逻辑；仅非 KEI 界面）。
- 行为约束：
  - 在客户端线程调用 Screen 的输入处理；工具返回执行后的界面摘要（调用 `gui.screen` 同款读取）供模型确认结果。
  - 记录合成的按下状态，回合结束/取消/超时/异常时自动释放，避免按键卡住；触发取消条件同 §5.1（玩家在 KEI 界面外产生真实输入可中断）。
  - 每次操作给用户确认并展示界面名 + 坐标/按键/文本；play 级允许本次会话允许（按工具名）。
  - KEI OS 处理：若回退动作需要打开游戏内界面（如用 `block.use` 打开箱子），打开的 Screen 会替换并关闭 KEI OS；动作/回合结束后若之前 KEI OS 处于打开状态且当前没有其它 Screen（或已由 `input.key ESC` 关闭），客户端自动重新打开 KEI OS 并保持同一控制器/会话状态；若用户中途手动切走/停止则不再强制打开。回退期间请求确认时使用 §5.1 的确认覆盖层显示在目标 Screen 上方（不替换/不关闭目标界面）；只有当前没有 Screen 时才自动打开 KEI OS。
  - 回退只操作非 KEI Screen；回退登出/切换界面不得把 KEI OS 像素发给模型。

#### 系统提示更新
- `KeiPrompt.systemPrompt()` 增加规则：
  - 命令用 `command.run`；修改设置先 `settings.get`/`config.list` 了解键与合法值，再用 `settings.set`/`config.write`；设置失败或需要重启要如实告知。
  - 交互优先 `block.use`/`block.mine`/`entity.*`/`inventory.*`/`container.*` 等直接工具（按坐标/实体 ID）；不要尝试转视角；只有直接工具明确不支持或失败时才用 `gui.screen` + `input.*` + `screen.screenshot(include_screen)` 回退。
  - 用户可随时用停止按钮、`/kei stop`、Esc 或手动输入中断；被取消时不要重试已取消的动作，改为询问用户。
  - 不读取/泄露 `mykei-client.toml` 密钥；不尝试绕过 Forge 事件/权限限制；不操作 KEI OS 自身。

### 5.7 设置页面与 i18n
- `KeiSettingsScreen` 页签：API / 主题与字体 / **权限** / 关于与赞助（或按现有布局改为 4 个页签，空间足够；窄屏自动换行/缩小）。
- 权限页内容：三个单选项 + 说明 + operator 警告 + `confirmWrites` 开关；保存按钮/即时应用（与现有 API 保存交互一致），失败显示错误。
- 新文案全部加入 `en_us.json` / `zh_cn.json`，`LangFilesTest` 检查新增键存在；沿用 `KeiAppearance` 字体/字号/主题。
- KEI OS 状态/侧栏显示：当前权限徽标（observe 绿/play 蓝/operator 橙红警示）、进行中动作摘要；确认卡片 operator 警示色与隐藏“本次会话允许”。

### 5.8 错误处理与边界
- 通用边界：`command.run`、`block.*`、`item.use`、`entity.*`、`container.*` 与 `world.scan` 的实体数据等直接服务端通道要求私人单人环境（§5.2）；不满足时返回明确错误。`settings.get/set`、`config.list/write/read`（本地客户端/文件）、`gui.screen`、`screen.screenshot`、`input.*` 属于本地客户端能力，不受单人门槛限制。`chat.send` 与 `inventory.select` 走普通客户端/连接路径，单人与多人均可用（多人时仍受服务器与确认约束）。
- 无 integrated server 或 integrated server 上有其他玩家在线（含 LAN 共享）：会话仍可正常对话与使用本地工具；写操作可见性前置条件（§5.1）与确认策略不变。
- 游戏暂停（Esc 菜单等）：跨 tick 动作/命令等待直接报 `"Game is paused"`，不阻塞。
- 玩家死亡/旁观/切换维度/退出世界：动作前校验，执行中检测失效则取消失败；服务端停止时等待中的 future 以错误完成。
- 线程超时：客户端/服务端调用默认 15s，工具级动作超时（如挖掘 60s、蓄力 30s、命令 30s）返回错误并清理；不要在客户端线程阻塞等服务端线程。
- 确认超时/拒绝：沿用 60s 自动拒绝；取消同时撤销 pending 确认。
- 截断：命令输出上限、容器列表/屏幕控件列表上限、diff 上限、工具结果仍受 `maxToolResultChars` 约束。
- 敏感信息：统一走 `SecretRedactor`（支持新增的敏感键/模式）；错误消息与审计同样脱敏。
- 配置回滚冲突：raw 文件在备份后被外部修改时提示仍按备份恢复（用户确认过）；options 读回失败自动恢复。

### 5.9 测试与验收

#### 单元测试（JUnit，纯逻辑优先，保持现有 92 个通过）
- 权限：`KeiConfig` 权限解析/更新；`ToolRegistry` 确认策略（operator 永远确认、不可会话放行、忽略 confirmWrites=false；play 可会话放行；confirmWrites=false 跳过 play 写确认；observe 不确认；`web.search` 等 ALWAYS 工具忽略 confirmWrites=false 且保留会话允许；写操作可见性前置条件判定）；确认预览与审计脱敏（含参数值摘要）。
- 取消：`ToolContext` 取消令牌传入工具；等待中取消返回 `Cancelled`；旧工具默认实现兼容。
- 命令参数校验/前导斜杠归一化；输出收集器/截断逻辑（如可脱离 MC 类测试）。
- Options 目录校验：键存在、类型/范围/枚举校验、apply 模式标注（目录定义与校验与 MC 对象解耦的部分）。
- 配置文件写入安全：路径越界/符号链接拒绝、`mykei-client.toml` 与备份目录拒绝、大小上限、敏感键检测、含敏感值的 raw 文件整文件拒绝写入、JSON/TOML 无效内容拒绝、diff 生成上限。
- 私人单人环境判定（无 integrated server / 在线玩家数 > 1 时拒绝直连工具，LAN 无其他玩家允许）与 `web.search` 确认回归测试。
- 备份/回滚：临时目录中 raw 文件写→备份 manifest→回滚逐字节恢复；自动回滚失败路径；保留上限清理。
- 屏幕/输入参数校验与拒绝操作 KEI Screen；回退键位状态跟踪与清理（纯逻辑）。
- `LangFilesTest` 覆盖新 UI 文案；更新受 `KeiTool`/`ToolRegistry` 签名影响的旧测试。

#### 实机验收（`my-KEI-Test`，纯净 Forge 1.20.1-47.4.28，截图存 `/tmp/opencode`）
1. **权限页**：切到 operator 保存立即生效（配置写入、无需重启）；确认卡片显示 operator 警告且无“本次会话允许”；切回 observe 后写工具被拒；`confirmWrites` 开关行为符合策略。
2. **命令**：在未开作弊的单人存档（新世界或测试存档）用 operator + 确认执行 `/give @s minecraft:diamond 1`、`/setblock`、`/time set day`、`/tp` 等原版命令及一个模组命令（如测试实例装有 Create/Waystones 的命令），成功并返回输出；无效命令返回可读错误；确认拒绝/取消不执行；审计日志含脱敏命令摘要。
3. **设置读写**：`settings.get` 列出完整目录；`settings.set` 改 renderDistance / FOV / 音量 / guiScale 等，验证游戏内生效 + `options.txt` 写入 + 备份存在；`settings.rollback` 恢复旧值；非法值拒绝；按键绑定修改并显示冲突。
4. **Forge 配置与 raw 配置**：`config.list` 列出测试实例已加载配置（脱敏）；`config.write` 修改一个模组配置项并保存（如可即时生效的项），验证备份/回滚；raw 模式修改一个测试配置文件，验证 diff、无效 JSON/TOML 拒绝、回滚逐字节恢复；写 `mykei-client.toml` 被拒且读取仍脱敏；对含敏感键的测试配置文件 raw 写入被拒。
5. **直接交互**：
   - 放置/使用/破坏：在触及范围内放置方块、按按钮/拉杆、用工具挖方块（有耐久消耗、耗时符合原版、取消时中止且不破坏）；触及外、隔墙/被遮挡目标被拒；spectator 被拒；模组保护事件可取消（如测试实例有保护机制则验证）。
   - 实体：`world.scan` 返回 entityId；`entity.interact` 与 `entity.attack` 对测试实体生效，冷却/触及受限。
   - 容器/背包：`container.read/take/put` 对箱子（及熔炉/漏斗之一）工作且不打开界面；`inventory.select/move` 同步正确。
   - **视角不变**：每次直接交互前后记录 yaw/pitch/位置完全一致（player.state/日志证据）。
   - 停止/中断：UI Stop、`/kei stop`（KEI OS 关闭时从聊天执行）、Esc 关闭 KEI OS、KEI OS 关闭时按真实移动/攻击键均中断进行中的挖掘/动作并清理 HUD；无残留状态。
6. **回退层**：直接 `block.use` 打开合成台/箱子界面，`gui.screen` 返回槽位/控件；`screen.screenshot(include_screen=true)` 捕获该界面（非 KEI OS）；`input.click`/`input.key` 完成一次合成台/容器操作并把物品放回背包；在目标界面打开期间触发确认时，确认覆盖层显示在界面之上、批准/拒绝后原界面与其中物品保持不变（不被 KEI OS 替换关闭）；KEI OS 自动恢复；回退工具在 KEI OS 打开时被拒；取消时合成按键释放；确认卡片显示界面与操作。
7. **写操作可见性与中断**：只读回合期间关闭 KEI OS，随后模型发起写工具（play 关闭确认 / operator 等）时 KEI OS 自动重新打开并显示 HUD；若随即被玩家关闭/停止则不执行。玩家真实游戏输入在 KEI OS 外取消动作并停止回合。
8. **多人/LAN 边界**：在多人或 integrated server 有其他玩家在线时验证 `command.run` 与直接交互返回明确错误，`chat.send`/`inventory.select` 仍可用（单元/代码路径验证，必要时 LAN 实测）；游戏暂停时返回明确错误。
9. **兼容性冒烟**：更新 `docs/DESIGN.md`、`docs/ROADMAP.md`、`docs/HANDOFF.md` 记录实现与验证证据；在 Monifactory 独立副本（不修改原实例）冒烟启动与一次命令/配置/交互验证（如时间允许），确认不影响 220+ 模组加载。
10. 全部单测通过并按现有发布流程提交、打 tag、发布新版本（含更新说明）。

## 6. 实施切分建议（供计划阶段细化）

1. **底座与门禁**：权限配置 + 权限设置页 + ToolRegistry 策略/预览/审计/取消令牌 + `/kei stop` + 动作 HUD/ActionController 骨架。
2. **命令与设置**：`command.run`；`settings.get/set` + OptionsCatalog + 备份；`config.list/write`（Forge API + raw）+ `settings.rollback`。
3. **直接交互**：桥接层 + `block.use/mine`、`item.use`、`entity.*`、`inventory.select/move`、`container.read/take/put`、`chat.send`、`world.scan`/`player.inventory` 辅助扩展。
4. **回退层**：`gui.screen` 结构化读取、`screen.screenshot(include_screen)`、`input.*`、KEI OS 自动恢复。
5. **提示词与验证**：系统提示更新、单测、`my-KEI-Test` 实机验收（含视角不变与取消证据）、Monifactory 独立副本冒烟、文档更新与发布。

## 7. 风险与待验证点

- `ServerPlayerGameMode.useItemOn` / `handleBlockBreakAction` 由模组直接在服务端调用时的行为（序列号、`lastSentState`、创意即时破坏、ABORT 清理、方块更新/掉落/耐久/Forge 事件）需在实机重点验证；必要时在动作层模拟原版包处理顺序但保持不转视角。
- `Options` 私有字段在生产环境（SRG 名）与开发环境的反射差异；使用 `ObfuscationReflectionHelper` 的正确名称并在 reobf 构建产物（实际发布 jar）中实测。
- 部分 Options（guiScale、语言、全屏、资源包相关）涉及窗口/资源重载与 Screen 重建，需验证在 KEI OS 打开时触发的副作用与稳定性。
- Forge 配置热重载：不同模组对 `ModConfig.save()` 的反应不同；COMMON/SERVER 配置在单人进程中的加载状态与是否可写需实测；某些配置只写盘不立即生效，结果需如实标注。
- Raw 配置文件覆盖面：语法校验仅对常见 JSON/TOML 尽力；未知格式只能靠确认+备份+回滚，模组可能退出时覆写，需在结果中提示。
- 直接容器操作仅覆盖 `Container` 方块实体；合成台/机器 GUI 的回退层依赖直接调用 Screen 输入处理，可能受模组自定义 Screen/控件实现影响；`hoveredSlot`、拖拽、文本输入等需按原版流程补齐并验收。
- 自动重新打开 KEI OS 与确认弹窗在界面切换/停止/多人环境下的时序需防止抢屏或覆盖玩家当前界面；玩家手动接管时不得强制抢回焦点。
- 命令 `withPermission(4)` 会绕过存档作弊设置（用户明确决定）：误操作可能造成不可逆世界变化（如 `/kill`、`/fill`、`/stop`）；缓解只有确认卡片原始命令展示、operator 逐次确认、审计和玩家停止能力，没有世界回滚，需在 UI 与提示词中明确。
- 线程死锁/超时：客户端线程与服务端线程互相等待的风险需通过严格单跳调用和实机取消压力测试排除；服务端暂停/退出时 future 需正确完成。
- 回退输入属于高风险能力：必须拒绝操作 KEI OS、保存并释放所有合成输入、用户可随时中断；若实机验证发现模组界面兼容性问题，应优先回退为“不可用并提示用户手动操作”，不强行点击。
- 确认覆盖层需要在不替换目标 Screen 的前提下绘制并拦截输入（Forge `ScreenEvent` 渲染/输入事件），要防止底层界面收到点击、覆盖层与 KEI OS 自己的确认卡片行为一致，并在窗口大小变化/界面切换/取消时正确清理；如果覆盖层在原版/模组 Screen 上不稳定，退路是在进入回退界面前先完成确认（或暂停并提示用户手动批准），不替换目标界面。
- 写操作可见性/自动重开 KEI OS 的时序（关闭只读回合屏幕后很快出现写工具）要避免抢屏或抢占玩家手动打开的界面；以代码路径和实机时序验证为准。

## 8. 决策记录

| 决策 | 结果 |
| --- | --- |
| 动作主通道 | 单人 integrated server 直通（方案 A）；多人无直接能力，未来 companion |
| 命令权限 | 单人 `command.run` 以 permission level 4 执行；operator 权限且每次单独确认 |
| 视角 | 永不修改玩家 yaw/pitch/位置；不自动转视角；交互按目标坐标/实体寻址 |
| 回退定位 | 模拟键鼠 + 结构化读屏 + 可选界面截图，仅用于直接通道不支持的 GUI，绝不操作 KEI OS |
| 设置范围 | Minecraft Options（目录化、实时/重载/重启标注）+ 已加载 Forge ModConfig + `config/` 下 raw 配置文件（备份/diff/回滚） |
| 写确认策略 | 默认逐次确认；play 可本次会话允许；operator 永不自动放行（忽略 confirmWrites=false 与会话允许）；`web.search` 等 ALWAYS 工具保留强制确认且不受 confirmWrites=false 影响；`mykei-client.toml` 不可由工具写入 |
| 确认覆盖层 | 非 KEI 界面打开时确认卡片作为覆盖层显示在其上并拦截输入，不替换/不关闭目标 Screen；无 Screen 时才自动打开 KEI OS |
| 写操作可见性 | 写工具执行前必须 KEI OS 可见 / 确认覆盖层显示 / 处于回退界面会话；只读回合在 KEI OS 关闭后仍可后台继续，遇到写工具先自动重开 KEI OS |
| 单人环境边界 | 仅当 integrated server 存在且在线玩家数 == 1 时开放命令与直接服务端交互；LAN 有其他玩家按多人处理；`chat.send` 与 `inventory.select` 例外，单人/多人可用 |
| 敏感 raw 配置 | 现有文件或新内容含敏感键/凭据时拒绝 raw 写入（不做占位符合并），提示手动编辑或用 Forge 值模式 |
| 审计 | 记录脱敏后的实际参数摘要/preview，而不仅是 argKeys |
| 取消 | UI 停止、`/kei stop`、Esc/关闭 KEI OS（有写动作时）、KEI OS 外真实游戏输入均中断动作并清理 |
| 实施顺序 | 底座门禁 → 命令/设置 → 直接交互 → 回退层 → 提示词/实机验证 |
