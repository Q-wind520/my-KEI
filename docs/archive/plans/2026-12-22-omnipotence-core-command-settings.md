# 全能底座：权限 / 命令 / 设置读写 Implementation Plan（Plan 1/3）

> **归档文档（2026-12-23）**：本文是已完成的历史实施计划/设计，不再维护，复选框等执行痕迹未回填；实际完成状态以 [ROADMAP](../../ROADMAP.md) 与 [HANDOFF](../../HANDOFF.md) 为准，当前架构见 [DESIGN](../../DESIGN.md)。


> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 把权限与确认策略真正接线，提供单人最高权限 `command.run`、Minecraft Options / Forge ModConfig / raw 配置文件读写与备份回滚、`/kei stop`、权限设置页与写操作可见性/取消底座。

**Architecture:** 纯 Java 的策略、备份、校验、diff、Options 元数据与 `SettingsManager` 编排逻辑保持可单测；Minecraft 相关部分通过 `OptionsAccess` / `ForgeConfigAccess` / `IntegratedServerBridge` 适配并严格切回客户端/服务端线程。写操作统一经 `ToolRegistry` → `ActionGate.ensureWritableVisible()` → `ActionController` → `ToolContext` 取消令牌执行；`KeiTool.execute(args, ToolContext)` 为默认委托重载，旧工具无需改动。配置读写全部先备份并写 manifest，失败自动回滚。

**Tech Stack:** Minecraft 1.20.1、Forge 47.4.28、Java 17、Gson、NightConfig（随 Forge 提供，用于 TOML 语法校验）、JUnit Jupiter 5.10.2。

**Spec:** `docs/archive/specs/2026-12-22-omnipotence-design.md`

## Global Constraints

- Minecraft 1.20.1、Forge 47.4.28、Java 17、`mod_id=mykei`、包 `top.qwind.mykei`、纯客户端模组；不新增外部依赖。
- 默认权限保持 `observe`；`defaultPermission`/`confirmWrites` 已存在于配置，不新增配置键。
- 确认策略：`web.search` 等强制确认工具始终确认（可本次会话允许），不受 `confirmWrites=false` 影响；operator 工具每次单独确认、忽略 `confirmWrites=false` 与会话允许；play/observe 的 mutating 工具按 `confirmWrites` 决定；确认卡片/审计使用脱敏 preview。
- `mykei-client.toml` 不可被 `config.write` 写入；任何读取/列表/确认/审计/错误不得泄露 API Key 或其他敏感值；含敏感键/值的 raw 配置文件拒绝整文件写入（v1 不做占位符合并）。
- 单人最高权限仅用于 `command.run`（`CommandSourceStack.withPermission(4)`），且仅在私人单人环境（integrated server 存在且在线玩家数 == 1）可用；多人/暂停/未进世界返回明确错误。
- 玩家视角不能被修改；写工具执行前必须满足 KEI OS 可见（KEI OS/设置页打开，或自动重新打开成功）；只读回合在 KEI OS 关闭后可后台继续；`/kei stop`、UI Stop、Esc 关闭 KEI OS（有进行中写动作时）、KEI OS 外真实游戏输入均能中断动作并清理。
- 所有新增 UI 文案进入 `assets/mykei/lang/en_us.json` 与 `zh_cn.json`，使用 `KeiAppearance` 字体/字号/主题；不修改 `README.md`。
- 测试命令：`JAVA_HOME=/usr/lib/jvm/zulu-17.0.20.1-jdk ./gradlew --no-daemon test`；实机验证使用 `/home/qwind/.minecraft/versions/my-KEI-Test`，不修改 Monifactory 原实例；不打印/复制本地 API Key。
- 工具名沿用点号约定（OpenAiClient 已做点号↔下划线映射）；工具结果受 `maxToolResultChars` 截断。

## Review Focus

1. `web.search` 在 `confirmWrites=false`、operator 权限、`ALLOW_SESSION` 下仍必须每次会话首次确认——`ToolRegistryTest` 覆盖（Task 1）。
2. operator 工具不能被 `ALLOW_SESSION` 或 `confirmWrites=false` 绕过，确认卡片不提供并忽略会话允许——`ToolRegistryTest`/`KeiChatControllerTest` 覆盖（Task 1、2）。
3. 旧工具（仅实现 `execute(JsonObject)`）与现有测试构造方式不能被新 `ToolContext`/`ToolRegistry` 签名破坏；取消令牌必须能传入工具并中止执行——`ToolRegistryTest` 覆盖（Task 3）。
4. 设置/配置写入失败、敏感文件或路径越界时不能造成数据丢失或密钥泄露：自动回滚、拒绝 `mykei-client.toml`/含敏感值的 raw 文件/`../`/符号链接——`BackupStoreTest`、`RawConfigServiceTest`、`SettingsManagerTest` 覆盖（Task 6、7）。
5. KEI OS 关闭时写工具必须自动重新打开 KEI OS；自动打开失败/游戏暂停时拒绝写操作；读请求仍可后台完成——`ActionControllerTest`/`ToolRegistryTest` 与实机验证覆盖（Task 3、9）。

---

### Task 1: 确认策略、preview 与脱敏审计

**Files:**
- Modify: `src/main/java/top/qwind/mykei/tool/KeiTool.java`
- Modify: `src/main/java/top/qwind/mykei/tool/ToolRegistry.java`
- Modify: `src/main/java/top/qwind/mykei/tool/ConfirmationHandler.java`
- Test: `src/test/java/top/qwind/mykei/tool/ToolRegistryTest.java`

**Interfaces:**
- `KeiTool` 新增：`default boolean alwaysConfirm() { return false; }`；`default boolean mutating() { return requiresConfirmation() && !alwaysConfirm(); }`；`default String preview(JsonObject args)` 默认 `"Run " + name() + " with " + args`（>300 字符截断）；保留原有 `execute(JsonObject)`。
- 确认模式判定（`ToolRegistry` 私有）：`alwaysConfirm` → ALWAYS；否则 `requiresConfirmation()` → MUTATING；否则 NONE。`mutating()` 等价于 MUTATING。
- `ToolRegistry` 新增构造：`ToolRegistry(Path auditDir, ConfirmationHandler confirmation, int maxResultChars, BooleanSupplier confirmWrites, String... secrets)`；旧构造委托 `() -> true`。
- `ConfirmationHandler` 新增 `default CompletableFuture<ConfirmationResult> confirm(String toolName, JsonObject args, String summary, boolean allowSession) { return confirm(toolName, args, summary); }`；`ToolRegistry` 改为调用 4 参版本，`allowSession = !(mode == MUTATING && permission == OPERATOR)`。
- `ToolRegistry.execute(...)` 确认判定：ALWAYS → 始终确认、`ALLOW_SESSION` 生效；MUTATING+OPERATOR → 始终确认、忽略 `confirmWrites` 与 `sessionApproved`、`ALLOW_SESSION` 不缓存；MUTATING+非 OPERATOR → `confirmWrites` 为真时按 `sessionApproved` 决定确认，`ALLOW_SESSION` 缓存；NONE → 不确认。
- 确认摘要使用 `SecretRedactor.redactAll(tool.preview(args), secrets)`（secrets 取自构造参数）；审计 JSON 增加 `"preview"` 字段（同样脱敏，截断 500 字符），保留现有 `argKeys`/`confirmed`/`ok` 等字段。

- [ ] **Step 1: 写失败测试**，在 `ToolRegistryTest` 增加：
  - `operatorToolsAlwaysConfirmAndIgnoreSessionAndConfirmWrites`：`AtomicBoolean confirmWrites=false`；handler 返回 `ALLOW_SESSION` 并计数；注册 `OPERATOR` + `requiresConfirmation=true` 工具，连续两次 `execute(..., OPERATOR)` → 两次均确认且无缓存、两次都执行。
  - `webSearchStyleAlwaysConfirmSurvivesConfirmWritesFalse`：`OBSERVE` + `requiresConfirmation=true` + `alwaysConfirm=true`，`confirmWrites=false`，handler 第一次 `ALLOW_SESSION`、第二次不需要再确认 → 第一次确认次数 1、两次都执行。
  - `playMutatingSkippedWhenConfirmWritesFalse`：`PLAY` + `requiresConfirmation=true`，`confirmWrites=false` → handler 不被调用、工具执行。
  - `playMutatingAllowsSessionApproval`：`PLAY` + `requiresConfirmation=true`，`confirmWrites=true`，`ALLOW_SESSION` → 两次调用只确认一次，`clearSessionApprovals()` 后再确认。
  - `previewRedactsSecretsInSummaryAndAudit`：工具覆写 `preview` 返回 `"run /give secret sk-live-123"`，registry secrets 含 `"sk-live-123"`；捕获 summary 断言含 `"run /give"` 且不含密钥；读取最新审计行断言 `preview` 含 `***` 且不含密钥。
- [ ] **Step 2: 运行 RED**：`JAVA_HOME=/usr/lib/jvm/zulu-17.0.20.1-jdk ./gradlew --no-daemon test --tests 'top.qwind.mykei.tool.ToolRegistryTest'`，Expected: 编译失败/新增测试失败。
- [ ] **Step 3: 实现** `KeiTool` 默认方法、`ConfirmationHandler` 4 参默认方法、`ToolRegistry` 策略与脱敏 preview/审计字段（策略抽私有方法 `needsConfirmation(mode, permission)` 便于阅读）。
- [ ] **Step 4: 运行 GREEN**：`... test --tests 'top.qwind.mykei.tool.*'`，Expected: PASS（现有 ToolRegistryTest 也全部通过）。
- [ ] **Step 5: Commit**：`git add src/main/java/top/qwind/mykei/tool src/test/java/top/qwind/mykei/tool/ToolRegistryTest.java && git commit -m "feat: add confirmation policy and redacted tool previews"`

---

### Task 2: 权限配置接线、运行时权限 supplier、`/kei stop`

**Files:**
- Modify: `src/main/java/top/qwind/mykei/tool/PermissionLevel.java`
- Modify: `src/main/java/top/qwind/mykei/config/KeiConfig.java`
- Modify: `src/main/java/top/qwind/mykei/agent/AgentRuntime.java`
- Modify: `src/main/java/top/qwind/mykei/client/KeiChatController.java`
- Modify: `src/main/java/top/qwind/mykei/client/KeiService.java`
- Modify: `src/main/java/top/qwind/mykei/client/KeiClientEvents.java`
- Test: `src/test/java/top/qwind/mykei/tool/PermissionLevelTest.java`
- Test: `src/test/java/top/qwind/mykei/agent/AgentRuntimeTest.java`
- Test: `src/test/java/top/qwind/mykei/client/KeiChatControllerTest.java`

**Interfaces:**
- `PermissionLevel.parseOrDefault(String raw, PermissionLevel fallback)` 返回 `fromId(raw).orElse(fallback)`。
- `KeiConfig` 新增：`PermissionLevel permissionLevel()`（`parseOrDefault(DEFAULT_PERMISSION_VALUE.get(), OBSERVE)`）；`void updatePermission(String level)`（非法值抛 `IllegalArgumentException`，合法则 `DEFAULT_PERMISSION_VALUE.set(level); save();`）；`void updateConfirmWrites(boolean value)`（`CONFIRM_WRITES.set(value); save();`）。
- `AgentRuntime` 新增重载：`AgentTurnResult run(List<AgentMessage> history, String userMessage, Supplier<PermissionLevel> permissionSupplier, AtomicBoolean cancelled, AgentListener listener)`；旧 `PermissionLevel` 版本委托 `() -> permission`；每次 `executeTool` 时调用 `permissionSupplier.get()`（null 视为无权限拒绝）。
- `KeiChatController` 新增字段 `Supplier<PermissionLevel> permissionSupplier` 与构造：
  `KeiChatController(ChatModel model, SessionStore store, ToolRegistry registry, Executor executor, int maxToolRounds, Supplier<String> apiKeySupplier, Supplier<PermissionLevel> permissionSupplier)`；现有 6 参构造委托 `() -> PermissionLevel.OBSERVE`；`executeTurn` 使用 `runtime.run(historyRef, question, permissionSupplier, cancel, listener)`。
- `ConfirmationPrompt` 改为 `record ConfirmationPrompt(String toolName, String summary, boolean allowSession)`；`KeiChatController.confirm(toolName, args, summary, allowSession)` 记录 allowSession；`resolveConfirmation(ALLOW_SESSION)` 在 `!allowSession` 时按 `ALLOW_ONCE` 完成（不缓存会话）。
- `KeiService.stopActive()`：若已创建 controller 则调用 `stop()` 并返回 true，否则 false（synchronized，不触发懒创建）。
- `KeiClientEvents.onRegisterClientCommands`：`/kei` 保留打开 UI，追加 `.then(Commands.literal("stop").executes(ctx -> { KeiService.stopActive(); return 1; }))`。
- `KeiService.create()` 使用 Task 1 新构造传 `KeiConfig::confirmWrites`；controller 新构造传 `() -> KeiConfig.apiKey()` 与 `KeiConfig::permissionLevel`。

- [ ] **Step 1: 写失败测试**：
  - `PermissionLevelTest`：`parseOrDefault("play", OBSERVE)==PLAY`、`parseOrDefault("bogus", OBSERVE)==OBSERVE`、`parseOrDefault(null, OBSERVE)==OBSERVE`。
  - `AgentRuntimeTest.permissionSupplierResolvedForEachToolCall`：FakeModel 一次返回两个 `write` 工具调用；`AtomicReference<PermissionLevel>` 初值 PLAY；工具第一次被调用后把引用改为 OBSERVE；断言第一次执行成功、第二次权限拒绝（工具只执行一次）。
  - `KeiChatControllerTest.operatorConfirmationDoesNotAllowSession`：模型请求 `OPERATOR` 确认工具；捕获 `pendingConfirmation().allowSession()` 为 false；调用 `resolveConfirmation(ALLOW_SESSION)`；工具执行且会话未缓存（第二次请求仍需确认）——同时验证 3 参旧 `confirm` 的默认 allowSession=true 兼容旧测试。
  - `KeiChatControllerTest.permissionSupplierIsReadAtToolTime`：用 `AtomicReference<PermissionLevel>` 传 PLAY 后切 OBSERVE，验证工具调用被权限拒绝且模型收到错误结果。
- [ ] **Step 2: 运行 RED**：`... test --tests 'top.qwind.mykei.tool.PermissionLevelTest' --tests 'top.qwind.mykei.agent.AgentRuntimeTest' --tests 'top.qwind.mykei.client.KeiChatControllerTest'`。
- [ ] **Step 3: 实现**上述接口与接线（注意 `KeiChatController` 现有测试构造器保持 6 参可用；`KeiService` 的 controller 构造使用新参数）。
- [ ] **Step 4: 运行 GREEN** 上述测试与全部 `./gradlew --no-daemon test`。
- [ ] **Step 5: Commit**：`git commit -am "feat: wire live permissions and add /kei stop command"`

---

### Task 3: ActionController、写操作可见性门禁、取消令牌与 HUD

**Files:**
- Create: `src/main/java/top/qwind/mykei/action/ActionController.java`
- Create: `src/main/java/top/qwind/mykei/action/ActionGate.java`
- Create: `src/main/java/top/qwind/mykei/tool/ToolContext.java`
- Create: `src/main/java/top/qwind/mykei/client/ClientActionGate.java`
- Create: `src/main/java/top/qwind/mykei/client/KeiActionHud.java`
- Modify: `src/main/java/top/qwind/mykei/tool/KeiTool.java`
- Modify: `src/main/java/top/qwind/mykei/tool/ToolRegistry.java`
- Modify: `src/main/java/top/qwind/mykei/client/KeiService.java`
- Modify: `src/main/java/top/qwind/mykei/client/KeiScreen.java`
- Modify: `src/main/java/top/qwind/mykei/client/KeiClientEvents.java`
- Modify: `src/main/resources/assets/mykei/lang/en_us.json`、`zh_cn.json`
- Test: `src/test/java/top/qwind/mykei/action/ActionControllerTest.java`
- Test: `src/test/java/top/qwind/mykei/tool/ToolRegistryTest.java`

**Interfaces:**
- `ActionController`（纯 Java）：`record ActionToken(String toolName, String preview, long startedAt)`；`ActionToken begin(String toolName, String preview)`（重置 cancelled、记录 active，若已有 active 抛 `IllegalStateException("Another action is active")`）；`void end(ActionToken token)`（仅当 token 匹配当前 active 时清除）；`void cancel()`；`boolean isCancelled()`；`ActionToken active()`；`boolean isActive()`。
- `ActionGate`：`boolean ensureWritableVisible(); ActionController controller(); static ActionGate noop()`（always true + 独立 controller）。
- `ToolContext`：`ToolContext(BooleanSupplier cancelled, ActionController actions)`；`boolean cancelled()`；`ActionController actions()`；`static ToolContext none()`。
- `KeiTool` 新增 `default ToolResult execute(JsonObject args, ToolContext ctx) throws Exception { return execute(args); }`。
- `ToolRegistry.setActionGate(ActionGate gate)`（默认 `ActionGate.noop()`）；`execute` 在确认通过后、执行 mutating 工具前：`actionGate.ensureWritableVisible()` 为 false → `ToolResult.error("Write actions require KEI OS to be visible")`；为真时 `ActionToken token = actions.begin(tool.name(), preview)`，传给工具的取消 supplier 为 `() -> cancel.getAsBoolean() || actions.isCancelled()`，`finally` 调用 `actions.end(token)`；非 mutating 工具只传原始取消 supplier + gate 的 `ActionController`（不 begin）。
- `ClientActionGate`：持有 `ActionController`；`ensureWritableVisible()` 通过 `KeiThreads.callClient` 执行：若 `mc.isPaused()` 返回 false；若当前 `screen instanceof KeiScreen || screen instanceof KeiSettingsScreen` 返回 true；若 screen 为 null 或其它可替换 Screen，则 `mc.setScreen(new KeiScreen())` 后返回 true（Plan 3 会扩展 overlay/fallback 例外）。
- `KeiActionHud.render(GuiGraphics graphics, int width)`：若 `KeiService.actionController()` 有 active，绘制顶部居中半透明条 + `I18n.get("kei.action.hud", preview)`；在 `KeiClientEvents.onRenderGuiPost` 中先调用 `ScreenCaptureService.onRenderGuiPost(event)` 再调用 `KeiActionHud.render`，保证截图不被 HUD 覆盖。
- 新增 i18n：`kei.action.hud` = `"KEI 正在执行：%s · 按 Esc / /kei stop 停止"` / `"KEI is running: %s · Press Esc / /kei stop to stop"`；`kei.action.blocked` = `"写操作需要 KEI OS 可见"` / `"Write actions require KEI OS to be visible"`；`kei.action.cancelled` = `"操作已取消"` / `"Action cancelled"`。
- `KeiScreen.onClose()`：若 `KeiService.actionController()!=null && isActive()` 先调用 `KeiService.stopActive()` 再执行原关闭逻辑。
- `KeiClientEvents` 订阅 `net.minecraftforge.client.event.InputEvent.Key` 与 `InputEvent.MouseButton`：当 `KeiService.actionController().isActive()`、`Minecraft.getInstance().screen == null` 且事件为按下类型时，调用 `KeiService.stopActive()`。
- `KeiClientEvents.onClientTick`：若 controller 存在且 `pendingConfirmation() != null`、`Minecraft.getInstance().screen == null` 且 `!Minecraft.getInstance().isPaused()`，则 `setScreen(new KeiScreen())` 显示确认卡片（Plan 3 会在此之上补充非 KEI Screen 上的覆盖层）。

- [ ] **Step 1: 写失败测试**：
  - `ActionControllerTest`：begin 后 `isActive()`、`active().preview()` 正确；`cancel()` 后 `isCancelled()`；`end(token)` 清空；第二次 begin 重置 cancelled；已有 active 时 begin 抛异常；end 错 token 不清除。
  - `ToolRegistryTest`：
    - `mutatingToolBlockedWhenVisibilityGateReturnsFalse`：自定义 `ActionGate` 返回 false，PLAY mutating 工具不执行，结果 error 含 `"visible"`。
    - `mutatingToolRunsInsideActionAndUsesCombinedCancel`：gate 返回 true，工具在 `execute(args, ctx)` 内断言 `ctx.cancelled()==false`，外部调用 controller.cancel()；另写一个带 latch 的工具：`execute(args, ctx)` 循环等待 `ctx.cancelled()` 变为 true 后返回 `ToolResult.error("Cancelled")`；在另一线程执行 registry.execute 后调用 cancel，断言在 2 秒内完成且未挂起；测试结束 active 已清空。
    - `legacyToolExecuteWithoutContextStillWorks`：仅实现旧 `execute(JsonObject)` 的测试工具仍可执行并收到相同结果。
- [ ] **Step 2: 运行 RED**。
- [ ] **Step 3: 实现**上述类与接线；`KeiService.create()` 创建 `ClientActionGate` 并 `registry.setActionGate(gate)`，暴露 `public static ActionController actionController()`（未创建时返回 null）。
- [ ] **Step 4: 运行 GREEN**（`ActionControllerTest`、`ToolRegistryTest`、全量单测）。
- [ ] **Step 5: Commit**：`git commit -am "feat: add action pipeline, visibility gate, HUD and cancellation"`

---

### Task 4: 权限设置页、operator 确认卡片与 i18n

**Files:**
- Modify: `src/main/java/top/qwind/mykei/client/KeiSettingsScreen.java`
- Modify: `src/main/java/top/qwind/mykei/client/KeiScreen.java`
- Modify: `src/main/resources/assets/mykei/lang/en_us.json`、`zh_cn.json`
- Test: `src/test/java/top/qwind/mykei/i18n/LangFilesTest.java`

**Interfaces:**
- `KeiSettingsScreen` 4 个页签：index 0 API、1 主题与字体、2 权限、3 关于与赞助；`tabKeys = {"kei.settings.tab.api","kei.settings.tab.appearance","kei.settings.tab.permissions","kei.settings.tab.about"}`，`tabW = Math.max(56,(contentW - tabGap*3)/4)`；`switchTab` 夹紧到 `0..3`；`init()` 按 `tab` 分发 `initApiTab/initAppearanceTab/initPermissionTab/initAboutTab`；`render()` 对应 `renderPermissions/drawAbout`。
- `initPermissionTab(margin, contentW)`：三个 `Button`（高度 18，纵向排列在 y=72/98/124 附近）显示 `"●/○ " + I18n.get("kei.settings.permissions.<id>")`；点击调用 `KeiConfig.updatePermission(id)`，设置 status=`I18n.get("kei.settings.permissions.saved")` 并 `rebuildWidgets()`；一个确认开关按钮显示 `I18n.get("kei.settings.permissions.confirm_on/off")`，点击 `KeiConfig.updateConfirmWrites(!KeiConfig.confirmWrites())` 并更新；捕获 `RuntimeException` 显示错误状态。
- `renderPermissions`：显示标题、三档说明、operator 警告（`kei.settings.permissions.warning`）、当前确认开关说明；复用 `KeiAppearance` 绘图与颜色。
- `KeiScreen.renderConfirmation`：使用 `pending.allowSession()`；当为 false 时 `allowSessionButton.visible=false` 且不启用；标题/警告显示 `kei.confirm.operator_warning`（如 `"管理员操作：请确认命令或改动内容无误"` / `"Operator action: verify the command or change carefully"`）；`operator` 标题使用警示色（如 `0xFFFF8C8C`）。
- 新增 i18n 键（中英都要，`LangFilesTest` 要求的键清单同步添加）：`kei.settings.tab.permissions`、`kei.settings.permissions.title`、`kei.settings.permissions.observe`、`kei.settings.permissions.play`、`kei.settings.permissions.operator`、三个 `.desc`、`kei.settings.permissions.warning`、`kei.settings.permissions.confirm_on`、`kei.settings.permissions.confirm_off`、`kei.settings.permissions.saved`、`kei.confirm.operator_warning`。

- [ ] **Step 1: 写测试/更新 `LangFilesTest` 必含上述新键**（现有测试只检查键存在与中英数量一致；若不改测试则先加键再让测试失败于缺失）。运行 RED（缺少键）。
- [ ] **Step 2: 实现**设置页第 4 页签与确认卡片 operator 样式（同时更新原有 `tab==2` 关于页为 `tab==3`，`switchTab` 上限 3）。
- [ ] **Step 3: 运行 GREEN** `./gradlew --no-daemon test --tests 'top.qwind.mykei.i18n.LangFilesTest'` 与 `compileJava`。
- [ ] **Step 4: Commit**：`git commit -am "feat: add permissions settings tab and operator confirmation styling"`

---

### Task 5: 单人 integrated server 桥接与 `command.run`

**Files:**
- Create: `src/main/java/top/qwind/mykei/action/SingleplayerGuard.java`
- Create: `src/main/java/top/qwind/mykei/action/IntegratedServerBridge.java`
- Create: `src/main/java/top/qwind/mykei/tool/game/CommandText.java`
- Create: `src/main/java/top/qwind/mykei/tool/game/CommandService.java`
- Create: `src/main/java/top/qwind/mykei/tool/game/CommandRunTool.java`
- Modify: `src/main/java/top/qwind/mykei/client/KeiService.java`
- Test: `src/test/java/top/qwind/mykei/action/SingleplayerGuardTest.java`
- Test: `src/test/java/top/qwind/mykei/tool/game/CommandTextTest.java`
- Test: `src/test/java/top/qwind/mykei/tool/game/CommandRunToolTest.java`

**Interfaces:**
- `SingleplayerGuard.isPrivateSingleplayer(boolean hasIntegratedServer, int onlinePlayerCount)` → `hasIntegratedServer && onlinePlayerCount == 1`；测试 true/单玩家、无 integrated server、2 玩家、0 玩家均符合。
- `IntegratedServerBridge`：
  - `interface ServerTask<T> { T run(MinecraftServer server) throws Exception; }`
  - `static MinecraftServer requirePrivateServer() throws Exception`：通过 `KeiThreads.callClient` 在客户端线程取 `Minecraft.getInstance()`；若 `mc.getSingleplayerServer()==null` 抛 `IllegalStateException("Direct actions require a private single-player integrated server")`；若 `mc.isPaused()` 抛 `IllegalStateException("Game is paused")`；若 `SingleplayerGuard.isPrivateSingleplayer(true, server.getPlayerList().getPlayerCount())` 为 false 抛同一错误；返回 server。调用方在 agent 线程调用它，拿到 server 后再投递任务。
  - `static <T> T callServer(ServerTask<T> task, long timeoutSeconds) throws Exception`：先调用 `requirePrivateServer()` 取 server（确保校验发生在客户端线程路径），再用 `server.execute(...)` 把 `task.run(server)` 提交到服务端线程并通过 `CompletableFuture` 等待；超时抛 `IllegalStateException("Server action timed out")`；`ExecutionException` 拆包（Error 重抛）；`InterruptedException` 恢复中断标志并抛 `IllegalStateException("Cancelled")`；若 `server.isRunning()==false` 抛不可用错误。不得在客户端线程阻塞任务内部再等服务端，也不要在服务端线程内再调用 `callServer`。
  - `static ServerPlayer requireLocalPlayer(MinecraftServer server)`：取唯一在线 `ServerPlayer`（`server.getPlayerList().getPlayers().get(0)`），无则抛错。
- `CommandText.normalize(String raw)`：null/空白抛 `IllegalArgumentException("Command must not be empty")`；trim；若以 `/` 开头去掉一个；再次 trim 后为空抛错；长度 > 4096 抛错；返回不含前导 `/` 的命令。
- `CommandService`：`public JsonObject run(String command) throws Exception`（也提供 `public interface CommandExecutor { JsonObject run(String rawCommand) throws Exception; }` 由 `CommandService` 实现以便 Tool 单测）。实现：`IntegratedServerBridge.callServer(server -> { ServerPlayer player = IntegratedServerBridge.requireLocalPlayer(server); CommandSource 收集器 = ...; CommandSourceStack stack = player.createCommandSourceStack().withSource(collector).withPermission(4); int result = server.getCommands().performPrefixedCommand(stack, command); ... return data; }, 30)`。收集器实现 `CommandSource`：`sendSystemMessage(Component)` 把 `getString()` 追加到 `StringBuilder`（超过 4000 字符截断并标记 truncated）；`acceptsSuccess()=true`、`acceptsFailure()=true`、`shouldInformAdmins()=false`、`getAdvancement`/等其余接口按 1.20.1 要求实现（返回空/默认）。返回 JSON `{command, result, output, truncated, success}`，`success = result > 0`。命令异常/语法错误通过 collector 文本与 result=0 反映在 data 里（不抛基础设施异常）。
- `CommandRunTool implements KeiTool`：`name="command.run"`、`permission=OPERATOR`、`requiresConfirmation=true`、`alwaysConfirm=false`、schema `{"type":"object","properties":{"command":{"type":"string","description":"Server command to execute (with or without leading /)"}},"required":["command"]}`；`preview(args)` 返回 `"Run command: /" + CommandText.normalize(cmd)`（非法输入返回 `"Run command: " + raw`，截断 500）；`execute(args, ctx)` 校验字符串参数 → `CommandText.normalize` → 检查 `ctx.cancelled()` → 调 `CommandExecutor.run` → 返回 `ToolResult.ok(json)`；校验/执行异常转 `ToolResult.error(ToolSupport.errorMessage(e))`。构造接受 `CommandExecutor`。
- `KeiService.create()` 注册 `new CommandRunTool(new CommandService())`。

- [ ] **Step 1: 写失败测试**：
  - `SingleplayerGuardTest`（4 组断言）。
  - `CommandTextTest`：`"/give @s diamond 1"`→`"give @s diamond 1"`；`"  /time set day  "`→`"time set day"`；`"//foo"`→`"/foo"`；空/null/空白/4097 字符抛 `IllegalArgumentException`。
  - `CommandRunToolTest`（fake `CommandExecutor`）：name/permission/requiresConfirmation/schema；`preview` 去前导 `/` 且截断；正常返回透传 JSON 且 fake 收到规范化命令；`execute` 空白参数返回 error；fake 抛异常返回 error；`ctx.cancelled()` 为 true 时 fake 不被调用。
- [ ] **Step 2: 运行 RED**。
- [ ] **Step 3: 实现**上述类并注册工具（`requirePrivateServer()` 通过 `KeiThreads.callClient` 取得 server 并校验；`callServer(ServerTask)` 将带 server 参数的任务投递到该 server 线程并等待）。
- [ ] **Step 4: 运行 GREEN** `... test --tests 'top.qwind.mykei.action.SingleplayerGuardTest' --tests 'top.qwind.mykei.tool.game.Command*'`。
- [ ] **Step 5: Commit**：`git commit -am "feat: add private single-player bridge and command.run tool"`

---

### Task 6: BackupStore、SettingChange、敏感检测与配置写入守卫/diff

**Files:**
- Create: `src/main/java/top/qwind/mykei/tool/settings/SettingChange.java`
- Create: `src/main/java/top/qwind/mykei/tool/settings/BackupStore.java`
- Create: `src/main/java/top/qwind/mykei/tool/settings/ConfigWriteGuard.java`
- Create: `src/main/java/top/qwind/mykei/tool/settings/ConfigDiff.java`
- Modify: `src/main/java/top/qwind/mykei/knowledge/FileTools.java`
- Test: `src/test/java/top/qwind/mykei/tool/settings/BackupStoreTest.java`
- Test: `src/test/java/top/qwind/mykei/tool/settings/ConfigWriteGuardTest.java`
- Test: `src/test/java/top/qwind/mykei/tool/settings/ConfigDiffTest.java`
- Test: `src/test/java/top/qwind/mykei/knowledge/FileToolsTest.java`

**Interfaces:**
- `SettingChange(String target, String key, JsonElement oldValue, JsonElement newValue, String applyMode)`；`target` ∈ `"option"` / `"modconfig"` / `"raw"`。
- `BackupStore(Path root)`：
  - `record BackupRef(String id, Path directory, JsonObject manifest)`；
  - `BackupRef create(String kind, Map<String,String> metadata, List<SettingChange> changes, Path fileToCopy, String copyName) throws IOException`：在 `root` 下创建唯一目录（时间戳+序号，已存在则递增），可选复制 `fileToCopy` 为 `copyName`，写 `manifest.json`：`{id,time,kind,metadata,file:copyName?,changes:[{target,key,oldValue,newValue,applyMode}]}`；调用后 `prune(50)`。
  - `List<BackupRef> list()` 按目录名/时间倒序（最新在前）；`Optional<BackupRef> latest(String kind)`（`kind == null` 时取任意类型中最新一份）；`Optional<BackupRef> find(String id)`；`void restoreCopy(BackupRef ref, Path target) throws IOException`（从备份目录的复制文件原子覆盖目标：写临时文件再 move；copy 文件名记录在 manifest 的 `file`/`copy` 字段）；`void prune(int maxKept)` 删除最旧多余目录。
- `ConfigWriteGuard`：`static Path validateRawTarget(Path configDir, String relative)`：拒绝 null/空白、绝对路径、规范化后越出 `configDir`、文件名等于 `mykei-client.toml`（忽略大小写）、以 `.tmp` 结尾、路径任一段为符号链接或 realPath 越出；允许新建子路径但父目录已存在时校验真实路径；返回目标 `Path`。`static boolean isSensitiveKey(String key)`：大小写不敏感匹配 `api key/secret/token/password/passwd/credential/private key/access key` 及 `key` 作为独立字段名（如路径末段为 `key`）时视为敏感。
- `FileTools` 新增 `static boolean containsSensitiveData(String text)`：用现有 `SECRET_LINE` 模式 `matcher.find()` 判断含敏感键赋值；`redactConfigText` 行为不变；测试安全文本 false、`apiKey = "sk-..."` true、`password: hunter2` true。
- `ConfigDiff.unified(String oldText, String newText, int maxChars)`：按行比较生成简洁 diff（相同返回 `"(no changes)"`；变更行以 `- ` / `+ ` 表示，包含变化的上下文行），总长度超过 `maxChars` 截断并追加 `"\n...(truncated)"`；null 按空串处理。

- [ ] **Step 1: 写失败测试**：
  - `BackupStoreTest`：temp 目录创建 51 份备份（含 copy 文件与多条 changes）断言保留 50、最新在前、`latest("raw")` 命中、manifest 字段和 changes 序列化正确、`find(id)`、`restoreCopy` 恢复原字节（含中文/换行）、缺失 copy 抛 `IOException`。
  - `ConfigWriteGuardTest`：`"some.toml"`/`"sub/a.json"` 合法；`"../x"`、`"/etc/passwd"`、`"mykei-client.toml"`、`"MYKEI-CLIENT.TOML"`、`"a.tmp"`、符号链接逃逸全部抛 `IllegalArgumentException`；`isSensitiveKey` 命中 `apiKey`、`mod.password`、`token`、末段 `key`，不误伤 `keyboard`。
  - `ConfigDiffTest`：相同文本 `"(no changes)"`；修改一行包含 `- old`、`+ new`；`maxChars=20` 输出长度 ≤20+截断标记长度并含 truncated。
  - `FileToolsTest` 新用例上述敏感检测。
- [ ] **Step 2: 运行 RED**。
- [ ] **Step 3: 实现**。
- [ ] **Step 4: 运行 GREEN** `... test --tests 'top.qwind.mykei.tool.settings.*' --tests 'top.qwind.mykei.knowledge.FileToolsTest'`。
- [ ] **Step 5: Commit**：`git commit -am "feat: add backup store and config write safety helpers"`

---

### Task 7: Options/Config 访问抽象、Options 校验、RawConfigService 与 SettingsManager

**Files:**
- Create: `src/main/java/top/qwind/mykei/tool/settings/OptionSpec.java`
- Create: `src/main/java/top/qwind/mykei/tool/settings/OptionsAccess.java`
- Create: `src/main/java/top/qwind/mykei/tool/settings/MinecraftOptionsAccess.java`
- Create: `src/main/java/top/qwind/mykei/tool/settings/ForgeConfigAccess.java`
- Create: `src/main/java/top/qwind/mykei/tool/settings/RawConfigService.java`
- Create: `src/main/java/top/qwind/mykei/tool/settings/SettingsManager.java`
- Test: `src/test/java/top/qwind/mykei/tool/settings/OptionSpecTest.java`
- Test: `src/test/java/top/qwind/mykei/tool/settings/RawConfigServiceTest.java`
- Test: `src/test/java/top/qwind/mykei/tool/settings/SettingsManagerTest.java`

**Interfaces:**
- `OptionSpec`：`record OptionSpec(String key, String category, OptionType type, List<String> enumValues, Double min, Double max, String applyMode, String description)`；`enum OptionType { INT, DOUBLE, BOOL, ENUM, STRING, KEYBIND }`；`static JsonElement validate(OptionSpec spec, JsonElement value)` 返回规范化值（int 检查整数且 min/max 含边界；double 数值且范围；bool 布尔；enum 字符串在 enumValues 中忽略大小写后返回规范值；string 必须文本；keybind 接受 `"none"` 或 `"key.keyboard.<name>"` / `"key.mouse.<button>"` 非空格式）；非法抛 `IllegalArgumentException` 带 key 和期望。
- `OptionsAccess`：`record OptionChange(JsonElement oldValue, JsonElement newValue, String applyMode) {}`；`JsonObject snapshot() throws Exception`（key→current）；`JsonArray catalog() throws Exception`（元素 `{key,category,type,min?,max?,values?,apply,description}`）；`OptionChange apply(String key, JsonElement value) throws Exception`（校验+应用+保存+读回验证）；`Path optionsFile()`。
- `MinecraftOptionsAccess implements OptionsAccess`：在 `KeiThreads.callClient` 中操作 `Minecraft.getInstance().options`；覆盖原版 Options 界面所有主要设置与全部 keyMappings（可参考 `Options` 的 `OptionInstance` getter：renderDistance、simulationDistance、entityDistanceScaling、fov、fovEffectScale、gamma、guiScale、graphicsMode、particles、fullscreen、bobView、framerateLimit、enableVsync、mipmapLevels、prioritizeChunkUpdates、entityShadows、soundDevice、narrator、showSubtitles、sensitivity、invertYMouse、rawMouseInput、chatVisibility、chatOpacity、textBackgroundOpacity、chatLinks、reducedDebugInfo、autoSuggestions、onlyShowSecureChat、autoJump、mainHand、attackIndicator、highContrast、pauseOnLostFocus、hideGui 等，以及各 `SoundSource` 音量键 `volume.<source>`、`language`、`key.<绑定名>`）；`key.<name>` 从 `options.keyMappings` 动态生成/查写（`InputConstants.getKey` / 等价 API），修改后刷新映射；apply 模式标注 `live`/`reload`/`restart`（guiScale 保存后触发界面尺寸更新；language 触发 `reloadResourcePacks`；fullscreen 走 `toggleFullScreen`）；`OptionInstance` 通用读写，普通字段用 `ObfuscationReflectionHelper` 访问；保存调用 `options.save()`。
- `ForgeConfigAccess` 接口：`JsonArray list() throws Exception`（每项 `{mod,type,file,entries:[{path,value,sensitive}]}`）；`JsonObject describe(String mod, String type, String path) throws Exception`（`{mod,type,path,value,sensitive}`）；`JsonObject setValue(String mod, String type, String path, JsonElement value) throws Exception`（返回 `{oldValue,newValue,apply}`，敏感键/未找到/类型不支持抛错）；`JsonObject restoreValue(String mod, String type, String path, JsonElement oldValue) throws Exception`；`Path fileOf(String mod, String type) throws Exception`。
- `RawConfigService(Path configDir, BackupStore backups, int maxChars)`：
  - `String previewWrite(String file, String content)`：校验目标/大小/敏感/语法（失败返回 `"Invalid config write: <reason>"`）；读取旧内容（不存在视为空）返回 `ConfigDiff.unified(old, content, 2000)`。
  - `JsonObject write(String file, String content) throws Exception`：`ConfigWriteGuard.validateRawTarget`；长度 ≤ 128*1024；旧内容与新内容均 `!FileTools.containsSensitiveData`（否则抛 `"Refusing to write a raw config file that contains sensitive data; edit it manually"`）；格式校验：`.json` 用 Gson `JsonParser.parseString` 且须为 JSON 对象/数组，`.toml` 用 NightConfig `TomlParser().parse(content)`；旧内容存在先复制备份（`BackupStore.create("raw", Map.of("file", relative), changes(target="raw", key=file, oldValue=old, newValue=content, applyMode="restart"), targetFile, "file")`，不存在则不复制仍记录 changes? 备份记录 `metadata.file` 为目标相对路径）；原子写入（同目录临时文件 + `Files.move(REPLACE_EXISTING, ATOMIC_MOVE)` 失败回退普通 move）；返回 `{file, backupId, diff, restartHint:true}`。
  - `JsonObject restore(BackupStore.BackupRef ref) throws Exception`：校验备份 kind 为 raw；从备份目录 copy 恢复目标（不存在则删除新建文件）；返回 `{file, backupId}`。
- `SettingsManager(OptionsAccess options, ForgeConfigAccess forge, RawConfigService raw, BackupStore backups)`：
  - `JsonObject get()` → `{options: snapshot, catalog: catalog}`。
  - `String previewSet(String key, JsonElement value)`：读 `options.snapshot().get(key)`，非法返回错误文本，否则 `"settings.set <key>: <old> -> <validatedNew> (<apply>)"`（按 catalog 中 apply 标注）。
  - `JsonObject setOption(String key, JsonElement value) throws Exception`：读旧值（键不存在抛错）→ 取 apply 元数据 → 创建 options 备份（复制 `options.optionsFile()` 为 `options.txt`，changes target="option"，key，old/new，apply）→ `options.apply(key,value)` → 失败/异常时尝试 `options.apply(key, old)` 自动回滚并把备份 id 附在错误里重新抛出 → 返回 `{key, oldValue, newValue, apply, backupId}`。
  - `String previewModConfig(String mod, String type, String path, JsonElement value)`、`JsonObject setModConfig(...)`：校验 `forge.describe`（敏感则拒绝）；备份（复制 `forge.fileOf(mod,type)`，target="modconfig"，key=`mod|type|path`，old/new，apply="mod-dependent"），调用 `setValue`，失败用 `restoreValue(...,old)` 回滚；返回 `{mod,type,path,oldValue,newValue,apply:"mod-dependent",restartHint:true,backupId}`（说明是否重启取决于模组）。
  - `JsonObject writeRaw(String file, String content) throws Exception` 委托 `raw.write`。
  - `JsonObject rollback(String backupIdOrNull) throws Exception`：`backups.find(id)` 或 `backups.latest(null)`（空/缺省时取最近一份任意 kind；若指定 kind 由调用者传 id）；按 manifest `kind` 与 changes 分派：`option` 逐条（逆序）`options.apply(change.key, change.oldValue)`；`modconfig` 解析 `mod|type|path` 调 `forge.restoreValue`；`raw` 调 `raw.restore(ref)`；返回 `{backupId, kind, restored, changes:[...]}`；任何失败抛错（不丢备份）。

- [ ] **Step 1: 写失败测试**：
  - `OptionSpecTest`：int 边界/超界、double、bool、enum 大小写规范化、不支持 enum 值、keybind 合法/非法、错误消息含 key。
  - `RawConfigServiceTest`：合法 JSON 文件写→返回 backupId/diff/restartHint、备份副本存在、回滚后原文恢复；新建文件写与回滚删除；TOML 无效拒绝（文件不变）；JSON 无效拒绝；`mykei-client.toml` 拒绝；路径 `../x` 拒绝；超 128KB 拒绝；旧文件含 `apiKey = "sk-x"` 拒绝；新内容含 `password: x` 拒绝；`previewWrite` 含 `- `/`+ ` 且不落盘。
  - `SettingsManagerTest`（fake `OptionsAccess` 读写 `Map`、fake `ForgeConfigAccess`、temp `BackupStore`+`RawConfigService`）：`setOption` 成功写备份、返回 old/new/apply；`apply` 抛异常时自动恢复旧值并抛出且备份保留；`previewSet` 校验非法值；`rollback(backupId)` 恢复 options 旧值；modconfig 成功与失败回滚；`writeRaw` 委托；`rollback` 无备份抛错/空 `backupId` 取最近一份。
- [ ] **Step 2: 运行 RED**。
- [ ] **Step 3: 实现**（`MinecraftOptionsAccess` 的 MC 细节可先在 Task 9 实机验证中修正，但需编译通过）。
- [ ] **Step 4: 运行 GREEN** `... test --tests 'top.qwind.mykei.tool.settings.*'` 与全量测试（确保未破坏现有 `GameQueries` 测试）。
- [ ] **Step 5: Commit**：`git commit -am "feat: add options validation, raw config service and settings manager"`

---

### Task 8: ForgeConfigAccess 实现与设置/配置工具接线

**Files:**
- Create: `src/main/java/top/qwind/mykei/tool/settings/MinecraftForgeConfigAccess.java`
- Create: `src/main/java/top/qwind/mykei/tool/settings/SettingsSetTool.java`
- Create: `src/main/java/top/qwind/mykei/tool/settings/SettingsRollbackTool.java`
- Create: `src/main/java/top/qwind/mykei/tool/settings/ConfigListTool.java`
- Create: `src/main/java/top/qwind/mykei/tool/settings/ConfigWriteTool.java`
- Modify: `src/main/java/top/qwind/mykei/tool/game/MinecraftGameQueries.java`（`settings()` 增加完整 `options` 快照与 `catalog`？——只读目录可经 `SettingsManager.get()`；为保持 `SettingsGetTool` 兼容，`settings.get` 由 `SettingsGetTool` 委托新 `SettingsManager.get()` 或在 `MinecraftGameQueries.settings()` 加入 `options`/`catalog` 字段；选择：扩展 `MinecraftGameQueries.settings()` 输出，仍用 `GameQueries` 接口，追加 `options`、`catalog`（通过新 `MinecraftOptionsAccess` 获取），保留现有全部字段）
- Modify: `src/main/java/top/qwind/mykei/client/KeiService.java`
- Modify: `src/main/java/top/qwind/mykei/agent/KeiPrompt.java`
- Test: `src/test/java/top/qwind/mykei/tool/settings/SettingsToolsTest.java`

**Interfaces:**
- `MinecraftForgeConfigAccess implements ForgeConfigAccess`：从 `ConfigTracker.INSTANCE.configSets()` 遍历 `ModConfig`（去重，按 modId/type/fileName）：
  - `list()`：每个 ModConfig 生成 `{mod,type(小写 client/common/server),file(fileName),entries:[{path,value,sensitive}]}`；对 `ForgeConfigSpec` 用 `spec.getValues()` 遍历 `ConfigValue`（兼容遍历 `valueMap()`/`getValues()` 中 `ForgeConfigSpec.ConfigValue`），路径 `String.join(".", cv.getPath())`，值序列化为 JSON（枚举→name，List→array，基础类型→primitive）；键命中 `ConfigWriteGuard.isSensitiveKey(path)` 时 value=`"***"`、sensitive=true；非 `ForgeConfigSpec` 只列文件不列 entries 并标注 `unsupported:true`。
  - `describe(mod,type,path)`：按 modId + type（缺省时要求唯一匹配，否则报错）查找 ConfigValue，返回 value（敏感返回 `"***"` 且 `sensitive:true`）。
  - `setValue(...)` / `restoreValue(...)`：敏感键抛 `IllegalArgumentException`；按路径找 ConfigValue；按旧值运行时类型校验/转换（Boolean/Integer/Long/Double/String/Enum/List；不支持则抛说明）；`cv.set(converted)` + `modConfig.save()` 触发重载事件；读回 `cv.get()` 验证；返回 `{oldValue,newValue,apply:"mod-dependent"}`；`fileOf` 返回 `configTracker` 对应 `ModConfig.getFullPath()`。
  - 同时提供 `static JsonElement toJson(Object value)` 纯转换用于测试（`ForgeConfigValueCodecTest` 可并入 `SettingsToolsTest` 或新建 `ForgeConfigValueCodecTest`）。
- `SettingsSetTool`：name `settings.set`，OPERATOR，mutating/requiresConfirmation=true；schema `{key,value}`（value 任意 JSON）；`preview` 调 `SettingsManager.previewSet`（异常返回截断错误文本）；`execute` 校验 key 非空与 value 存在 → `manager.setOption(key,value)` → `ToolResult.ok`，异常转 error。构造 `(SettingsManager manager)`。
- `SettingsRollbackTool`：name `settings.rollback`，OPERATOR，requiresConfirmation=true；schema `{backupId?}`；`preview` 若未指定 id 显示 `"Restore latest backup"`，指定则显示 `"Restore backup <id>"`（不泄露敏感内容）；`execute` 调 `manager.rollback(backupId)`。
- `ConfigListTool`：name `config.list`，OBSERVE，无需确认；schema `{mod?,type?}`；过滤后返回 `ForgeConfigAccess.list()` 的匹配项（截断交给 registry），异常转 error。
- `ConfigWriteTool`：name `config.write`，OPERATOR，requiresConfirmation=true；schema `{mode:"forge"|"raw", mod?, type?, path?, value?, file?, content?}`；`preview`: forge 模式调用 `manager.previewModConfig(...)`；raw 模式调用 `raw.previewWrite(file, content)`；参数不完整返回错误文本；`execute`: 校验 mode（未知模式报错）；forge 模式校验必填字段后 `manager.setModConfig(...)`；raw 模式校验 `file`/`content` 后 `manager.writeRaw(...)`；敏感/越界/语法错误转 `ToolResult.error`。
- `KeiService.create()`：构造 `BackupStore(gameDir.resolve("mykei").resolve("backups"))`、`MinecraftOptionsAccess()`、`MinecraftForgeConfigAccess()`、`RawConfigService(configDir, backups, ...)`、`SettingsManager`，注册 `SettingsSetTool`、`SettingsRollbackTool`、`ConfigListTool`、`ConfigWriteTool`；`SettingsGetTool` 保持只读接口但 `MinecraftGameQueries.settings()` 追加完整 options/catalog（供模型读取后选择写入键）。
- `KeiPrompt.systemPrompt()` 追加规则：命令用 `command.run`；修改 Minecraft 设置/模组配置/raw 配置前先用 `settings.get`/`config.list`/`config.read` 查看当前值与合法范围，再用 `settings.set`/`config.write`；写失败/需要重启要如实告知；不要修改 `mykei-client.toml`；不要把密钥或敏感值写入工具参数/输出；被拒绝或取消时不要臆造成功。

- [ ] **Step 1: 写失败测试**：
  - `ForgeConfigValueCodecTest`：`toJson`/`fromJson` 对 bool/int/long/double/string/enum/list 的转换与非法类型报错。
  - `SettingsToolsTest`：用 fake `SettingsManager` 依赖（或真实 `SettingsManager` + fake Options/Forge/Raw + temp BackupStore）：`SettingsSetTool` 名称/权限/requiresConfirmation/preview 含 old→new/成功与参数缺失与 manager 异常；`SettingsRollbackTool` preview/execute；`ConfigListTool` OBSERVE 与过滤；`ConfigWriteTool` forge 模式 preview/execute/sensitive 错误、raw 模式 preview/execute/越界错误、未知 mode 报错。
- [ ] **Step 2: 运行 RED**。
- [ ] **Step 3: 实现**上述实现、`MinecraftGameQueries.settings()` 扩展与 KeiService/Prompt 接线。
- [ ] **Step 4: 运行 GREEN** 全部 `./gradlew --no-daemon test`（预期 92+ 新测试全通过）。
- [ ] **Step 5: Commit**：`git commit -am "feat: add settings and config write tools with rollback"`

---

### Task 9: 构建、纯净实例实机验证与文档更新

**Files:**
- Modify: `docs/DESIGN.md`、`docs/ROADMAP.md`、`docs/HANDOFF.md`（追加 Plan 1 实现与验证记录；不改 README）

**Steps:**
- [ ] **Step 1: 全量构建**：`JAVA_HOME=/usr/lib/jvm/zulu-17.0.20.1-jdk ./gradlew --no-daemon build`，Expected: `BUILD SUCCESSFUL`，测试结果统计无失败。
- [ ] **Step 2: 部署到纯净测试实例**：备份/覆盖 `/home/qwind/.minecraft/versions/my-KEI-Test/mods/mykei-0.1.0.jar` 为本次 `build/libs/mykei-1.0.0.jar`（保持测试实例 `config/mykei-client.toml` 中 API Key 不外泄；不要复制到 Monifactory 原实例）。
- [ ] **Step 3: 启动 `my-KEI-Test`**（`DISPLAY=:1 /tmp/opencode/launch_mykei_test.sh`，按既有启动流程 xtool/截图），验证并截图：
  1. 设置页 4 个页签正常显示；切到权限页选择 operator/play/observe 与确认开关，确认 `config/mykei-client.toml` 中 `defaultPermission`/`confirmWrites` 更新且无需重启即影响后续工具；operator 警告与中英文文案正确。
  2. 在单人测试存档（如可，使用关闭作弊的世界）用 operator + 确认触发 `command.run`：`/give @s minecraft:diamond 1`、`/time set day` 成功且返回输出；无效命令返回可读错误；拒绝确认不执行；确认卡片显示原始命令、operator 警告且无“本次会话允许”；切回 observe 后 `command.run` 被权限拒绝。
  3. `settings.get` 返回完整 options/catalog；通过工具（真实模型或 mock LLM 脚本触发 `settings.set`）修改 `renderDistance` 或 `fov`/`volume.master`，验证游戏生效、`options.txt` 更新、`mykei/backups/` 生成 manifest；`settings.rollback` 恢复旧值且游戏状态恢复；非法值拒绝。
  4. `config.list` 列出测试实例配置（敏感值显示 `***`）；`config.write` forge 模式修改一个测试模组配置并回滚；raw 模式修改测试 `config/` 文件（备份/diff/恢复）、无效 JSON/TOML 被拒、含 `apiKey` 的测试 raw 文件被拒、`mykei-client.toml` 被拒。
  5. `/kei stop` 可从聊天停止当前回合/确认；关闭 KEI OS 后的只读回合遇写操作会自动重新打开 KEI OS；有进行中写动作时 Esc 关闭触发停止（命令很快，可用确认等待或慢工具观察）。
  6. 测试后恢复 `defaultPermission = "observe"`、`confirmWrites = true`（不改 API Key），确认日志无 mykei 相关报错。
- [ ] **Step 4: 更新文档**：`docs/DESIGN.md` §5.1/5.2/5.5/5.8 与决策表补充 Plan 1 已实现项；`docs/ROADMAP.md` 追加验证记录（测试数量、截图路径 `/tmp/opencode/...`）；`docs/HANDOFF.md` 更新当前状态与测试数。
- [ ] **Step 5: Commit**：`git add docs && git commit -m "docs: record omnipotence core command and settings implementation"`

---

## 后续计划

- Plan 2（`docs/archive/plans/2026-12-22-omnipotence-direct-interaction.md`）：不转视角的直接方块/实体/容器/背包交互与实机验证。
- Plan 3（`docs/archive/plans/2026-12-22-omnipotence-fallback-input.md`）：确认覆盖层、结构化读屏、界面截图、模拟键鼠与 KEI OS 恢复。
