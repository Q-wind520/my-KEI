# 全能回退层：确认覆盖层 / 读屏 / 模拟键鼠 Implementation Plan（Plan 3/3）

> **归档文档（2026-12-23）**：本文是已完成的历史实施计划/设计，不再维护，复选框等执行痕迹未回填；实际完成状态以 [ROADMAP](../../ROADMAP.md) 与 [HANDOFF](../../HANDOFF.md) 为准，当前架构见 [DESIGN](../../DESIGN.md)。


> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 为直接通道覆盖不了的非 KEI 界面提供可选回退：在目标界面之上显示确认覆盖层而不替换界面；结构化读取界面槽位/控件；`screen.screenshot(include_screen=true)` 捕获界面画面；`input.mouse_move/click/key/scroll/text` 模拟键鼠操作；回合/界面关闭后自动恢复 KEI OS。

**Architecture:** `ConfirmationOverlayLayout`、`ScreenSnapshot`、`InputSimulationState`、`FallbackSession` 是纯 Java 可单测模型；`KeiConfirmationOverlay` 通过 Forge `ScreenEvent` 渲染/拦截输入；`ScreenInspector` 用 `AbstractContainerScreen.getGuiLeft()/getGuiTop()` 与 `Screen.children()`/`AbstractWidget` 构建 `ScreenSnapshot`；`InputSimulator` 在客户端线程向当前非 KEI Screen 投递合成输入并跟踪按键状态，取消/回合结束释放；`ScreenCaptureService` 增加界面绘制后截帧模式；`ClientActionGate` 扩展 overlay/fallback 可见性。任何路径都不得读取或操作 KEI OS/设置页自身。

**Tech Stack:** Minecraft 1.20.1、Forge 47.4.28、Java 17、Gson、LWJGL GLFW、JUnit Jupiter 5.10.2。

**Spec:** `docs/archive/specs/2026-12-22-omnipotence-design.md`（依赖 Plan 1 的确认/取消/ActionGate/ToolContext 与 Plan 2 的直接交互/界面打开流程）。

## Global Constraints

- 回退工具只操作**非 KEI Screen**：当前为 `KeiScreen`/`KeiSettingsScreen` 或无 Screen 时 `gui.screen` 保持 `readable=false, reason=own_ui`（有 Screen 时），所有 `input.*` 与 `include_screen=true` 截图拒绝执行；绝不把 KEI OS 像素/聊天记录送入模型。
- 确认覆盖层在已有非 KEI Screen 上绘制并拦截确认期间的鼠标/键盘输入（底层界面不得收到点击或按键），不替换/不关闭目标 Screen；无 Screen 时才自动打开 KEI OS 显示确认卡片；operator 不显示/不生效“本次会话允许”。
- `input.*` 全部 `PLAY`、`mutating`、`requiresConfirmation=true`（play 级确认策略沿用 Plan 1）；只用于回退非 KEI GUI，不用于游戏内移动/转视角。
- 所有合成输入在取消、超时、回合结束、异常、界面关闭时释放（`releaseAll`），不得遗留按住的键/鼠标按钮；保留玩家真实输入取消语义。
- 回退绝不修改玩家 yaw/pitch；不把 `***` 脱敏文本写回文件；工具结果受 `maxToolResultChars` 截断。
- 所有新增 UI 文案加入 `en_us.json`/`zh_cn.json`；不修改 `README.md`；测试命令 `JAVA_HOME=/usr/lib/jvm/zulu-17.0.20.1-jdk ./gradlew --no-daemon test`；实机只用 `my-KEI-Test` 且不打印/复制 API Key。

## Review Focus

1. 确认覆盖层期间底层界面不能收到任何点击/按键；拒绝/批准都不替换或丢失目标界面里的物品（箱子/合成台已放入物品保持不变）——`ConfirmationOverlayLayoutTest` 与实机验证（Task 1、6）。
2. 回退绝不操作/读取 KEI OS 或设置页自身，也不把其内容发给模型——`ScreenSnapshotTest`、`InputSimulatorGuardTest` 与实机验证（Task 2、3、4、6）。
3. 合成输入取消/异常/界面关闭后不遗留按住的键或鼠标按钮——`InputSimulationStateTest` 与实机验证（Task 4、6）。
4. `include_screen=true` 只捕获非 KEI 界面且在界面绘制完成后截帧；默认截图仍排除所有 Screen（含 KEI OS）——`ScreenScreenshotToolTest` 与实机验证（Task 3、6）。
5. KEI OS 自动恢复时序：回合结束/回退界面关闭后重开 KEI OS，但不抢占玩家手动打开的其它界面/手动接管——`FallbackSessionTest` 与实机验证（Task 5、6）。

---

### Task 1: 非 KEI 界面上的确认覆盖层（渲染 + 输入拦截 + 自动弹 KEI OS）

**Files:**
- Create: `src/main/java/top/qwind/mykei/client/ConfirmationOverlayLayout.java`
- Create: `src/main/java/top/qwind/mykei/client/KeiConfirmationOverlay.java`
- Modify: `src/main/java/top/qwind/mykei/client/KeiClientEvents.java`
- Modify: `src/main/java/top/qwind/mykei/client/KeiScreen.java`（复用/共享绘制样式与按钮标签；不改变现有 KEI OS 内确认卡片行为）
- Test: `src/test/java/top/qwind/mykei/client/ConfirmationOverlayLayoutTest.java`

**Interfaces:**
- `ConfirmationOverlayLayout`（纯 Java）：
  - `record Rect(int x, int y, int w, int h) { boolean contains(int px, int py); }`
  - `record Layout(Rect panel, Rect allowOnce, Rect allowSession, Rect deny, int textWidth, int textTop, boolean showAllowSession) {}`
  - `static Layout compute(int screenWidth, int screenHeight, boolean allowSession)`：面板居中（宽 min(260, screenWidth-16)，高约 120），按钮在底部一行（deny / allowOnce / allowSession 若允许），所有 Rect 在屏幕内且不重叠；`screenWidth` 很小时按钮宽度仍 ≥ 1 且保留在 panel 内。测试：8 种小/大尺寸 + allowSession true/false 时 Rects 均在屏幕/panel 内、互不重叠、`contains` 边界正确、false 时不显示 session。
- `KeiConfirmationOverlay`（Minecraft 相关，静态工具类）：
  - `static boolean isShowingOverlay()`：`KeiService.controller().pendingConfirmation() != null` 且当前 `Minecraft.getInstance().screen` 为非 null 且非 `KeiScreen`（`KeiSettingsScreen` 也视为非 Kei 主界面，可在其上显示覆盖层；`KeiScreen` 自行绘制卡片）。
  - `static void onScreenRenderPost(ScreenEvent.Render.Post event)`：当 `isShowingOverlay()` 时，用 `event.getGuiGraphics()` 在 `ConfirmationOverlayLayout.compute` 位置绘制半透明遮罩（只盖覆盖层范围或全屏？用全屏半透明 + 居中卡片）、标题 `I18n.get("kei.confirm.title", toolName)`、`summary` 分行、operator 时 `kei.confirm.operator_warning`、按钮（`kei.button.deny`/`allow_once`/`allow_session`，operator 无 session）；高亮鼠标悬停；使用 `KeiAppearance` 字体/主题色。
  - 订阅（在 `KeiClientEvents` 或类上 `@Mod.EventBusSubscriber` FORGE client）：
    - `ScreenEvent.MouseButtonPressed.Pre` / `MouseButtonReleased.Pre`：若 `isShowingOverlay()`，`event.setCanceled(true)` 阻止底层界面；在鼠标按下时命中按钮则调用 `controller.resolveConfirmation(ALLOW_ONCE/ALLOW_SESSION/DENY)`（session 按钮仅 allowSession 时存在）；释放事件也取消。
    - `ScreenEvent.KeyPressed.Pre` / `KeyReleased.Pre` / `CharacterTyped.Pre` / `MouseScrolled.Pre`：若 `isShowingOverlay()` 全部 `setCanceled(true)`；`KeyPressed` 且 `keyCode == GLFW.GLFW_KEY_ESCAPE` → `resolveConfirmation(DENY)`。
  - `KeiClientEvents.onClientTick`：若 `controller != null && controller.pendingConfirmation() != null && Minecraft.getInstance().screen == null && !Minecraft.getInstance().isPaused()` → `Minecraft.getInstance().setScreen(new KeiScreen())`（每 tick 最多一次，等待确认时自动显示卡片）；若已有非 KEI Screen 则不切屏，由覆盖层展示。
- 复用/抽取 `KeiScreen.renderConfirmation` 的绘制与 `pending.allowSession()` 逻辑，保持 Plan 1 的 operator 警告与隐藏 session 行为一致；新增 i18n 仅复用已有 `kei.confirm.*` 键（若需要可加 `kei.confirm.in_other_screen_hint` 提示“目标界面已保留”，放入中英 lang）。

- [ ] **Step 1: 写失败测试** `ConfirmationOverlayLayoutTest`（上述边界/包含/allowSession 断言）。
- [ ] **Step 2: 运行 RED** `... test --tests 'top.qwind.mykei.client.ConfirmationOverlayLayoutTest'`。
- [ ] **Step 3: 实现**布局、覆盖层事件与 tick 自动打开 KEI OS；确保 `isShowingOverlay()` 在 pending 清空后立即为 false，输入放行。
- [ ] **Step 4: 运行 GREEN** 与编译。
- [ ] **Step 5: Commit**：`git commit -am "feat: add confirmation overlay for non-KEI screens"`

---

### Task 2: 结构化读屏 `gui.screen`

**Files:**
- Create: `src/main/java/top/qwind/mykei/client/ScreenSnapshot.java`
- Create: `src/main/java/top/qwind/mykei/client/ScreenInspector.java`
- Modify: `src/main/java/top/qwind/mykei/tool/game/MinecraftGameQueries.java`（`currentScreen()` 改用 `ScreenInspector`）
- Modify: `src/main/java/top/qwind/mykei/tool/game/GuiScreenTool.java`（description 更新）
- Test: `src/test/java/top/qwind/mykei/client/ScreenSnapshotTest.java`

**Interfaces:**
- `ScreenSnapshot`（纯 Java 模型/序列化，无 Minecraft import）：
  - 常量上限：`MAX_SLOTS=120`、`MAX_WIDGETS=120`、`MAX_TEXT=4000`；
  - `void setHeader(String screenClass, String title, String kind)`；
  - `void addSlot(int index, int x, int y, boolean containerSlot, boolean active, String itemId, String itemName, int count)`；
  - `void addWidget(String type, int x, int y, int w, int h, String message, boolean active, boolean visible)`（message 截断 120）；
  - `JsonObject toJson()`：`{readable:true, screen, title, kind, slots?, widgets?, truncated?}`；超过上限截断并设 `truncated=true`；总 JSON 长度超 `MAX_TEXT` 时裁剪列表/文本并设 truncated；测试：空 snapshot、槽位/控件字段与顺序、上限截断、超长消息截断、总大小上限。
- `ScreenInspector`（Minecraft 相关，在客户端线程调用）：
  - `static JsonObject inspect(Screen screen)`：
    - `screen == null` → `{"readable":true,"screen":"none"}`；
    - `screen instanceof KeiScreen || screen instanceof KeiSettingsScreen` → `{"readable":false,"reason":"own_ui","screen":"KEI OS"}`（保持现有字段）；
    - 否则构建 `ScreenSnapshot`：`screenClass=screen.getClass().getSimpleName()`、`title=screen.getTitle().getString()`；`AbstractContainerScreen`：`kind="container"`，遍历 `screen.getMenu().slots`（`slot.index`、屏幕坐标 `getGuiLeft()+slot.x`/`getGuiTop()+slot.y`、`containerSlot = !(slot.container instanceof net.minecraft.world.entity.player.Inventory)`、`slot.isActive()`、非空物品 id/count/name）；一般 Screen `kind="screen"`；遍历 `screen.children()` 中 `AbstractWidget` 子类：type 简单类名，`getX/getY/getWidth/getHeight`，`getMessage().getString()`，`isActive()`，`visible`；`EditBox` 只暴露 label/placeholder 与 `getValue()`？——**不读取 EditBox 当前文本**（可能含密钥/密码；只输出 `message`/控件类型/位置），避免泄露；未知控件跳过；非 AbstractWidget 的数量不超过上限；返回 `snapshot.toJson()`。
  - 不读取 KEI OS 子控件（已由 own_ui 分支拦截）。
- `MinecraftGameQueries.currentScreen()` 直接委托 `ScreenInspector.inspect(screen)`（保持 `KeiThreads.callClient` 包装）；`GuiScreenTool` 更新描述为结构化槽位/控件读取。

- [ ] **Step 1: 写失败测试** `ScreenSnapshotTest`（json 字段/截断/上限/长文本裁剪）。
- [ ] **Step 2: 运行 RED**。
- [ ] **Step 3: 实现**（`AbstractContainerScreen.getGuiLeft()/getGuiTop()` 是公开方法；`Slot.container` 可判断玩家背包与容器；`screen.children()` 公开；不读 EditBox 文本）。
- [ ] **Step 4: 运行 GREEN** 现有 `BasicGameToolsTest`（fake GameQueries）仍通过。
- [ ] **Step 5: Commit**：`git commit -am "feat: expose structured screen slots and widgets via gui.screen"`

---

### Task 3: `screen.screenshot(include_screen=true)` 界面截图

**Files:**
- Modify: `src/main/java/top/qwind/mykei/client/ScreenCaptureService.java`
- Modify: `src/main/java/top/qwind/mykei/tool/game/GameQueries.java`
- Modify: `src/main/java/top/qwind/mykei/tool/game/MinecraftGameQueries.java`
- Modify: `src/main/java/top/qwind/mykei/tool/game/ScreenScreenshotTool.java`
- Modify: `src/main/java/top/qwind/mykei/client/KeiClientEvents.java`（注册 `ScreenEvent.Render.Post` 截帧回调，注意与确认覆盖层同一事件的先后顺序：先截帧后画覆盖层或截帧时跳过覆盖层？要求捕获当前非 KEI 界面且不含覆盖层/KEI OS）
- Test: `src/test/java/top/qwind/mykei/tool/game/ScreenScreenshotToolTest.java`（现有测试文件内追加）

**Interfaces:**
- `GameQueries` 新增 `default ScreenshotResult screenshot(boolean includeScreen) throws Exception { if (includeScreen) throw new IllegalStateException("Screen screenshots are not supported"); return screenshot(); }`；`MinecraftGameQueries` 实现重载：
  - `includeScreen=false` 保持现有 `RenderGuiEvent.Post` 截帧（世界+HUD，排除所有 Screen）。
  - `includeScreen=true`：在客户端线程校验当前 `Minecraft.getInstance().screen` 非 null 且非 `KeiScreen`/`KeiSettingsScreen`（否则抛 `IllegalStateException("include_screen requires an open non-KEI screen")`）；调用 `ScreenCaptureService.request(screenShotDir, future, true)`，在下一帧目标 Screen 绘制完成后（`ScreenEvent.Render.Post`）截取主帧缓冲并缩放最大边 1280 保存 `mykei/screenshots/screen-<timestamp>.png`，返回 data + 图片路径；超时/取消同现有语义（12s）；若截帧前屏幕关闭/变成 KEI 界面则失败返回明确错误。
- `ScreenCaptureService`：`request(Path dir, CompletableFuture<ScreenshotResult> future)` 委托 `request(dir, future, false)`；新 `request(Path dir, CompletableFuture<ScreenshotResult> future, boolean includeScreen)`；一个 pending 截帧请求（新请求覆盖/取消旧请求）；`onScreenRenderPost(ScreenEvent.Render.Post event)` 仅处理 includeScreen=true 的 pending，捕获 `event.getGuiGraphics()` 对应帧缓冲（使用现有 framebuffer 读取/缩放/PNG 保存逻辑），并确保不与渲染状态/事件递归冲突；`cancel(future)` 同时清理两种 pending。截帧事件在覆盖层渲染前执行或截图时明确不包含确认覆盖层/KEI UI（计划要求：先完成截帧，再由 `KeiConfirmationOverlay` 绘制；若同帧无法控制，则截帧时跳过覆盖层绘制，保证模型不会看到自身 UI）。
- `ScreenScreenshotTool`：schema 增加 `include_screen` boolean（默认 false）；description 说明默认世界画面、`include_screen=true` 仅在非 KEI 界面时捕获完整界面用于回退；execute 解析 bool → `queries.screenshot(includeScreen)`；preview 可省略（不确认）；结果图片附加逻辑沿用 `ToolResult.ok(data, List.of(path))` 与 `AgentRuntime` 现有图片消息管线。

- [ ] **Step 1: 写失败测试**：`ScreenScreenshotToolTest` 增加 `includeScreenFlagIsPassedToQueries`（fake GameQueries 记录收到的 boolean 并返回结果/图片路径；断言 `include_screen=true` 传递 true、默认 false）；`includeScreenErrorIsReturned`（fake 重载抛 `"include_screen requires..."` 时 ToolResult.error 包含原因）。
- [ ] **Step 2: 运行 RED**。
- [ ] **Step 3: 实现**（截帧模式需复用现有 PNG 写入与缩放；注意 `ScreenEvent.Render.Post` 的 `getGuiGraphics()` 可访问；事件订阅在 FORGE client bus，只处理客户端）。
- [ ] **Step 4: 运行 GREEN** 并 `compileJava`。
- [ ] **Step 5: Commit**：`git commit -am "feat: add include_screen mode to screen screenshot"`

---

### Task 4: 模拟键鼠 `input.*` 与服务

**Files:**
- Create: `src/main/java/top/qwind/mykei/action/InputActions.java`
- Create: `src/main/java/top/qwind/mykei/action/InputSimulationState.java`
- Create: `src/main/java/top/qwind/mykei/client/InputSimulator.java`
- Create: `src/main/java/top/qwind/mykei/client/KeyNames.java`
- Create: `src/main/java/top/qwind/mykei/tool/game/InputMouseMoveTool.java`
- Create: `src/main/java/top/qwind/mykei/tool/game/InputClickTool.java`
- Create: `src/main/java/top/qwind/mykei/tool/game/InputKeyTool.java`
- Create: `src/main/java/top/qwind/mykei/tool/game/InputScrollTool.java`
- Create: `src/main/java/top/qwind/mykei/tool/game/InputTextTool.java`
- Modify: `src/main/java/top/qwind/mykei/client/KeiService.java`（注册工具与服务；`stopActive()` 时在客户端线程调用 `InputSimulator.releaseAllIfNeeded()`）
- Modify: `src/main/java/top/qwind/mykei/client/KeiChatController.java`（回合结束/停止时触发释放？通过 `KeiService` 回调或 client tick 检查 `!controller.isRunning()` 与 action 结束调用 releaseAll——在 `KeiClientEvents.onClientTick` 检查并释放，避免跨层依赖）
- Test: `src/test/java/top/qwind/mykei/action/InputSimulationStateTest.java`
- Test: `src/test/java/top/qwind/mykei/tool/game/InputToolsTest.java`

**Interfaces:**
- `InputActions` 接口（便于 fake）：`JsonObject mouseMove(int x, int y) throws Exception`；`JsonObject click(int x, int y, String button) throws Exception`；`JsonObject key(String keyName, String action, int modifiers) throws Exception`；`JsonObject scroll(int x, int y, double delta) throws Exception`；`JsonObject typeText(String text) throws Exception`。
- `InputSimulationState`（纯 Java）：`void pressKey(int keyCode)`、`void releaseKey(int keyCode)`、`void pressButton(int button)`、`void releaseButton(int button)`、`List<Integer> releaseAll()`（返回仍按下的键码列表并清空，幂等）、`int heldKeyCount()`、`int heldButtonCount()`；测试 press/release/repeat/releaseAll。
- `KeyNames`（尽量纯 Java；可用 GLFW 常量）：`static int resolve(String key)` 支持 `"escape"`/`"enter"`/`"tab"`/`"space"`/`"backspace"`/`"delete"`/`"shift"`/`"ctrl"`/`"alt"`/`"up"`/`"down"`/`"left"`/`"right"`/单字符字母数字（大小写不敏感）/`F1..F12`/`"key.keyboard.<name>"`（去前缀后按名称映射）以及数字字符串或 `keyCode` 整数；非法抛 `IllegalArgumentException`；测试常见名称与非法输入。
- `InputSimulator implements InputActions`（客户端线程执行，所有方法经 `KeiThreads.callClient`）：
  - `requireExternalScreen()`：`Minecraft mc = Minecraft.getInstance(); Screen screen = mc.screen;` 若 screen == null 抛 `IllegalStateException("Input fallback requires an open game screen")`；若 `screen instanceof KeiScreen || screen instanceof KeiSettingsScreen` 抛 `IllegalStateException("Input fallback refuses to operate KEI OS")`；返回 screen。
  - `mouseMove(x,y)`：`screen.mouseMoved(x, y)`；返回 `{screen: simpleName, x, y}`（不移动游戏视角：不调用 `MouseHandler.turnPlayer` 或设置原始捕获）。
  - `click(x,y,button)`：解析 `"left"→0 / "middle"→2 / "right"→1`；`screen.mouseMoved(x,y)`；对 `AbstractContainerScreen` 在调用前确保悬停槽位与坐标一致（通过 `AbstractContainerScreen` 的 `hoveredSlot` 更新/查找逻辑，可用坐标命中测试或调用其 `mouseClicked` 本身已处理的 `findSlot`；实现后在实机验证槽位点击）；`boolean down = screen.mouseClicked(x,y,button); state.pressButton(button); state.releaseButton(button); boolean up = screen.mouseReleased(x,y,button);` 返回 `{screen: currentSimpleName, x, y, button, handled: down||up}`；不在同一 tick 触发视角/移动键。
  - `key(keyName, action, modifiers)`：resolve key；`action` ∈ `"tap"`(默认)/`"press"`/`"release"`；press 调 `screen.keyPressed(key, 0, modifiers)` 并 `state.pressKey`，release 调 `screen.keyReleased(key, 0, modifiers)` 并 `state.releaseKey`，tap 依次 press+release；若当前屏幕切换/关闭则仍尝试 release 已按下键；返回 `{key, action, screen: currentSimpleName? "none"}`。
  - `scroll(x,y,delta)`：`screen.mouseScrolled(x,y,0.0,delta)`；返回 `{screen, delta}`。
  - `typeText(text)`：对每个字符调用 `screen.charTyped(c, 0)`（必要时用 `Component`/IME 不支持则返回明确 error）；长度上限 256；返回 `{typed:true, length}`；不返回原文本内容避免回显敏感（或截断回显由工具控制）。
  - 取消/清理：`state` 跟踪按住状态；`releaseAllIfNeeded()` 在客户端线程对每个仍按住的键/按钮调用当前/原 Screen `keyReleased`/`mouseReleased`（若 screen 不可用仍清空 state），返回释放数量；`KeiService.stopActive()` 与 `KeiClientEvents.onClientTick`（当无 KEI 动作/回合结束/屏幕变为 KEI 或 none 时）调用。`isHeldEmpty()` 供测试/验证。
- 工具（均 `PLAY`、`mutating`、`requiresConfirmation=true`；构造 `InputActions` + 预览）：
  - `input.mouse_move`：schema `{x:int,y:int}`；preview `"Move cursor to (x,y) on current screen"`。
  - `input.click`：schema `{x:int,y:int,button?: "left"|"right"|"middle"}`；preview `"Click <button> at (x,y) on current screen"`。
  - `input.key`：schema `{key:string required, action?: "tap"|"press"|"release", modifiers?:int 0..}`；preview `"Press key <key> (<action>)"`（截断 80）。
  - `input.scroll`：schema `{x:int,y:int,delta:number}`；preview `"Scroll <delta> at (x,y)"`。
  - `input.text`：schema `{text:string required}`（1..256）；preview `"Type text (N chars)"`（不展开敏感文本，最多展示前 40 字符？固定只显示长度更安全，preview `"Type text (N chars)"`）。
  - 各工具校验参数、检查 `ctx.cancelled()`、调用 fake/真实 actions、异常转 `ToolResult.error`；取消时通过 actions/finally 触发 releaseAll（真实服务可由 `InputSimulator` 在 `ctx` 取消后释放；工具在异常/取消路径调用 `InputActions` 可选默认 `releaseAll()` 方法——接口增加 `default void releaseAll() {}`，`InputSimulator` 实现）。
- `KeiService` 创建并注册 `InputSimulator` 与 5 个工具，暴露 `static InputSimulator inputSimulator()`（惰性，供停止清理；注意单测不依赖 KeiService MC 初始化）。

- [ ] **Step 1: 写失败测试**：
  - `InputSimulationStateTest`：按键/按钮 press/release 计数、重复 press 不重复计数、releaseAll 返回全部并清空、再次 releaseAll 为空。
  - `KeyNamesTest`（可并入 `InputSimulationStateTest` 或单独）：escape/enter/e/E/F5/F12/`key.keyboard.space`/整数；非法名称抛错（测试尽量避免初始化 MC，仅用 GLFW 常量/纯映射；若依赖 MC 类则改为纯字符串映射到常量表）。
  - `InputToolsTest`（fake `InputActions`）：五个工具 name/permission/mutating/requiresConfirmation/preview/schema；参数校验（缺 x/y、越界/负坐标按屏幕无关仅整数校验、非法 button、非法 action、空 text、>256 text）；正常透传、异常转 error、取消前置检查；`input.text` preview 不包含完整文本；取消路径调用 releaseAll/取消结果。
- [ ] **Step 2: 运行 RED**。
- [ ] **Step 3: 实现**（重点：只操作非 KEI Screen；`click` 在容器屏幕的槽位交互需实机调通；`KeyNames` 纯逻辑；`InputSimulator.releaseAll` 清理）。
- [ ] **Step 4: 运行 GREEN** 并 `compileJava`。
- [ ] **Step 5: Commit**：`git commit -am "feat: add input simulation tools for non-KEI screens"`

---

### Task 5: FallbackSession、KEI OS 恢复、ClientActionGate 扩展与系统提示

**Files:**
- Create: `src/main/java/top/qwind/mykei/client/FallbackSession.java`
- Modify: `src/main/java/top/qwind/mykei/client/ClientActionGate.java`
- Modify: `src/main/java/top/qwind/mykei/client/KeiClientEvents.java`
- Modify: `src/main/java/top/qwind/mykei/client/KeiService.java`
- Modify: `src/main/java/top/qwind/mykei/agent/KeiPrompt.java`
- Test: `src/test/java/top/qwind/mykei/client/FallbackSessionTest.java`

**Interfaces:**
- `FallbackSession`（纯 Java 状态机）：
  - 字段/方法：`void begin(boolean keiWasOpen)`（如果 keiWasOpen 记录并 active=true）；`boolean isActive()`；`boolean keiWasOpen()`；`boolean canReopenKei()`（active && keiWasOpen）；`void close()`；`void reset()`；
  - 场景测试：inactive 时 canReopen false；begin(true) 后 active/canReopen true；begin(false) 后 canReopen false；close 清除；重复 begin 不覆盖原始 keiWasOpen？固定 `begin(true)` 幂等，`begin(false)` 在 inactive 时记录 false；测试覆盖。
- `ClientActionGate.ensureWritableVisible()` 更新：`KeiConfirmationOverlay.isShowingOverlay()` 为真 → true（不切换屏幕）；`FallbackSession.isActive()` 且当前 screen 为非 KEI 非 null → true；当前 screen 是 KeiScreen/KeiSettingsScreen → true；当前 screen == null 且未暂停 → `setScreen(new KeiScreen())` 返回 true；当前 screen 为其它非 KEI 且非 fallback/overlay → 返回 false（不替换玩家当前界面）；游戏暂停 → false。可达性测试通过 fake ActionGate 逻辑由 client tick/实机验证（不在单测加载 MC）。
- `KeiClientEvents` / `KeiService` 维护单例 `FallbackSession`（`KeiService.fallbackSession()`，未初始化时 null）：
  - 在客户端 tick 记录屏幕切换：若上一 tick 屏幕为 `KeiScreen`/`KeiSettingsScreen`，当前屏幕变为非 KEI 且非 null（由 `block.use` 打开容器 GUI 或 `input` 切换）且 controller 正在运行/存在会话 → `fallbackSession.begin(true)`；若当前屏幕非 KEI 且前一个为 null（用户在 KEI 关闭时自己打开）不记录 fallback（除非 controller 正在运行且处于回退界面动作？简化：仅从 KEI screen 切换到非 KEI 时 begin(true)）。
  - 回合结束时（`controller.isRunning()` 从 true→false）若 `fallbackSession.isActive()` 且当前 screen 为 null 或非 KEI 关闭后的 none，且 `canReopenKei()` → `mc.setScreen(new KeiScreen())`；若当前屏幕仍是非 KEI GUI（回合结束时 GUI 仍打开），不要强关玩家界面？设计：动作/回合结束后若之前 KEI OS 打开且当前没有其它 Screen（或已由 `input.key ESC` 关闭），自动重新打开 KEI OS；若仍有其它 Screen 等其关闭（接下来 tick 检测 screen==null 后再开）→ 记录 pending reopen 直到 screen==null/KEI；玩家手动打开另一个非 KEI Screen 或手动停止(`controller.stop`) 则 `reset()` 不再强制重开。测试覆盖 `FallbackSession` 状态 + 实机验证时序。
  - 玩家手动切走/停止时重置：`KeiService.stopActive()` 中 `fallbackSession.reset()`？停止时若回退界面仍开，不应抢屏；设计“若用户中途手动切走/停止则不再强制打开”。在 `stopActive` 或 tick 检测到非回退屏幕变化时 reset。
- `KeiPrompt.systemPrompt()` 追加回退规则：优先使用直接工具；只有直接工具明确不支持/失败（例如合成台/自定义机器 GUI）时才用 `gui.screen` 查看界面 → `screen.screenshot(include_screen=true)` 可选 → `input.click/key/scroll/text` 操作；绝不尝试操作 KEI OS 自身；每次操作后建议再看 `gui.screen` 确认结果；不会/不可操作时如实告知让玩家手动操作；被取消/拒绝不要重试已取消动作。
- 更新 i18n 若有新增错误/提示文案（保持中英一致）。

- [ ] **Step 1: 写失败测试** `FallbackSessionTest` 覆盖状态转移（开始/重复开始/无 KEI 记录/关闭/reset）。
- [ ] **Step 2: 运行 RED**。
- [ ] **Step 3: 实现**状态机、tick 屏切换跟踪、KEI 自动恢复、ClientActionGate 扩展与提示词。
- [ ] **Step 4: 运行 GREEN** 全量测试。
- [ ] **Step 5: Commit**：`git commit -am "feat: add fallback session lifecycle and screen visibility integration"`

---

### Task 6: 实机构建验证（回退层）与文档更新

**Files:**
- Modify: `docs/DESIGN.md`、`docs/ROADMAP.md`、`docs/HANDOFF.md`

**Steps:**
- [ ] **Step 1: 全量测试与构建**：`JAVA_HOME=/usr/lib/jvm/zulu-17.0.20.1-jdk ./gradlew --no-daemon test`（全绿）→ `./gradlew --no-daemon build`（BUILD SUCCESSFUL）。
- [ ] **Step 2: 部署 `build/libs/mykei-1.0.0.jar` 到 `/home/qwind/.minecraft/versions/my-KEI-Test/mods/mykei-0.1.0.jar`**（不复制到 Monifactory 原实例；不打印 API Key）。
- [ ] **Step 3: 实机验证（`DISPLAY=:1`，脚本 `/tmp/opencode/launch_mykei_test.sh`；截图存 `/tmp/opencode/omnipotence-fallback-*.png`）**：
  1. 权限 `play`；在 KEI OS 中触发 `block.use` 打开测试实例的箱子/合成台 → 当前 Screen 变为非 KEI 容器界面，KEI OS 关闭；`gui.screen` 返回 `kind:"container"`、槽位坐标/物品/容器标记与控件（日志/模型结果验证）；`input.mouse_move`/`input.click` 在容器/合成台完成一次物品移动或合成（如原木→木板/木棍或箱子取出物品），再验证背包/容器内容变化与截图（GUI 真实响应，不是仅日志）。
  2. `screen.screenshot` 默认（世界+HUD，无 GUI 遮挡）与 `include_screen=true`（捕获当前非 KEI GUI 完整画面，保存 PNG 非空且可读）；KEI OS 打开时 `include_screen=true` 被拒；KEI OS 打开时 `gui.screen` 仍返回 `own_ui`、`input.*` 全部被拒。
  3. 在容器/合成台界面仍打开时触发需要确认的 `input.click`（play + `confirmWrites=true`）：确认覆盖层显示在当前界面之上（截图可见两者），底层界面不响应点击；点击“允许一次”后操作执行且原界面/其中物品保持不变；点击“拒绝”或按 Esc 后界面保持、物品不变；operator 下无“本次会话允许”按钮。确认/拒绝期间键盘/鼠标事件不泄漏到底层 GUI。
  4. `input.key`（如 Esc 关闭界面、在输入框输入字符用 `input.text`）、`input.scroll` 至少各验证一次；构造 `input.key` press 后取消/停止（或模拟异常）验证 `releaseAll` 释放按键无卡键；回合结束/关闭 GUI 后自动恢复 KEI OS（若此前 KEI OS 打开且由 KEI 发起回退），玩家手动切屏/停止时不抢焦点。
  5. 回退与直接交互边界：合成台/自定义机器 GUI 走回退成功；KEI OS 自身操作全部拒绝；确认卡片/截图不含 KEI OS 自身像素；测试结束后恢复测试配置（`defaultPermission="observe"`、`confirmWrites=true`，保留 API Key 不打印），日志无 mykei 报错。
  6. 可选兼容性冒烟（时间允许时）：在 `/tmp/opencode/Monifactory-KEI-Test` 独立副本启动并验证一次命令/设置/直接交互/回退不破坏 220+ 模组加载；不修改 Monifactory 原实例。
- [ ] **Step 4: 更新文档**：`docs/DESIGN.md` 回退层/确认覆盖层/读屏/截图/输入实现；`docs/ROADMAP.md` 追加 Plan 3 验证记录（测试总数、截图路径、已知限制如模组自定义 Screen 兼容性）；`docs/HANDOFF.md` 更新当前实现状态、测试总数与验证证据；确认 README 未修改。
- [ ] **Step 5: Commit**：`git add docs && git commit -m "docs: record omnipotence fallback input implementation"`

---

## 完成后

- 运行全部单测与 `./gradlew --no-daemon build`，按既有发布流程由用户决定提交/打 tag/release（tag 格式 `v<major>.<minor>.<build-fingerprint>`）。
- 若任一阶段的实机验证发现设计假设不成立（例如原版服务端直接调用 `useItemOn`/`handleBlockBreakAction` 行为异常、Options 反射失败、Screen 合成输入对槽位无效），先回到 `docs/archive/specs/2026-12-22-omnipotence-design.md` 更新设计与记录，再调整实现。
