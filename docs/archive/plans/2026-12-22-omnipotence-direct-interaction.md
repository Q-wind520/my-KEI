# 全能直接交互（不转视角）Implementation Plan（Plan 2/3）

> **归档文档（2026-12-23）**：本文是已完成的历史实施计划/设计，不再维护，复选框等执行痕迹未回填；实际完成状态以 [ROADMAP](../../ROADMAP.md) 与 [HANDOFF](../../HANDOFF.md) 为准，当前架构见 [DESIGN](../../DESIGN.md)。


> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 在私人单人 integrated server 上实现按下述目标寻址的直接交互：`block.use`、`block.mine`、`item.use`、`entity.interact`、`entity.attack`、`inventory.select`、`inventory.move`、`container.read/take/put`、`chat.send`，全程不修改玩家 yaw/pitch，遵守触及距离/视线/原版与 Forge 规则，支持跨 tick 推进与取消。

**Architecture:** `ServerActionScheduler` 是纯 Java 的每 tick 等待队列（可单测），由 Forge `ServerTickEvent` 驱动；`ServerActionSupport` 在服务端线程校验上下文/触及/视线并提供交互点；每个工具只做参数解析/预览，实际动作委托给 `BlockActions` / `EntityActions` / `InventoryActions` / `ContainerActions` / `ChatActions` 接口（便于 fake 单测），服务端实现全部经 `IntegratedServerBridge.callServer` 执行。视角永不改动；所有跨 tick 动作用 `ToolContext.cancelled()` 与调度器等待并清理。

**Tech Stack:** Minecraft 1.20.1、Forge 47.4.28、Java 17、Gson、JUnit Jupiter 5.10.2。

**Spec:** `docs/archive/specs/2026-12-22-omnipotence-design.md`（依赖 Plan 1 的 `ActionController`/`ActionGate`/`ToolContext`/`IntegratedServerBridge`/`SingleplayerGuard`/`ToolRegistry` 策略）。

## Global Constraints

- 仅私人单人环境（integrated server 存在且在线玩家数 == 1，游戏未暂停）允许直接服务端交互；不满足时返回明确错误。LAN 有其他玩家按多人处理；`chat.send` 与 `inventory.select` 例外（走普通客户端/连接路径，单人/多人可用）。
- 永不调用 `setYRot`/`setXRot`/`lookAt` 或发送视角包；不为交互转向/移动玩家；所有目标由坐标、`entityId`、槽位寻址。
- 触及检查使用 Forge 触及属性（`player.getBlockReach()` / `player.getEntityReach()`），方块交互默认要求视线无遮挡（`level.clip`）；spectator 不可交互；尊重游戏模式、工具硬度/耐久、攻击冷却、容器 `canPlaceItem`/`canTakeItem`、Forge 交互/破坏/实体事件；不直接 `setBlock` 或跳过原版计时。
- 直接写工具均为 `PLAY`、`mutating`、`requiresConfirmation=true`；`container.read`、`world.scan` 为 `OBSERVE`；operator 规则与确认策略沿用 Plan 1。
- 所有服务端改动在服务端线程执行并通过原版同步；不得在客户端线程阻塞等服务端线程或反之。
- 跨 tick 动作在取消/超时/异常时必须清理（中止挖掘、停止使用物品），并配合 `ActionController` HUD 与 `/kei stop`/Esc/真实输入停止。
- 不修改 `README.md`；新增 UI/提示文案进入 `en_us.json`/`zh_cn.json`（若提示词在 Java 中则更新 `KeiPrompt` 并保持中文/英文一致风格）；测试实例只用 `my-KEI-Test`，不动 Monifactory 原实例；测试命令 `JAVA_HOME=/usr/lib/jvm/zulu-17.0.20.1-jdk ./gradlew --no-daemon test`。

## Review Focus

1. 触及/视线/游戏模式/旁观者边界：触及外、隔着方块、spectator、死亡/未进世界、非私人单人环境必须被拒且不改世界——`ReachCheckTest`、`ActionArgsTest`、工具 fake 测试与本任务实机验证（Task 1、2、4、5）。
2. 视角不变量：任何直接工具（含 `block.use` 放置、`entity.attack`、`inventory.select`）前后玩家 yaw/pitch/位置不变——实机验证逐项记录（Task 5）。
3. 跨 tick 挖掘/蓄力取消与超时：取消时发送原版中止语义、不破坏方块、不卡住工作线程、不残留调度等待——`ServerActionSchedulerTest`、`BlockMineToolTest` 与实机取消验证（Task 2、5）。
4. 容器/背包规则与同步：`container.*` 仅接受 `Container` 方块实体、遵守槽位限制并同步客户端；`inventory.*` 槽位编号统一且不复制/丢失物品——`InventorySlotMapTest`、fake 工具测试与实机验证（Task 4、5）。
5. 动作期间玩家中断与可见性：KEI OS 关闭/按 Esc/真实游戏输入/`/kei stop` 能停止进行中的挖掘/使用；写工具在 KEI OS 关闭时先自动打开 KEI OS，暂停时拒绝——Plan 1 `ActionControllerTest` + 本计划实机验证（Task 5）。

---

### Task 1: 每 tick 等待调度器、触及数学与服务器动作支持

**Files:**
- Create: `src/main/java/top/qwind/mykei/action/ServerActionScheduler.java`
- Create: `src/main/java/top/qwind/mykei/action/ReachCheck.java`
- Create: `src/main/java/top/qwind/mykei/action/ServerActionSupport.java`
- Create: `src/main/java/top/qwind/mykei/action/ServerTickHook.java`
- Test: `src/test/java/top/qwind/mykei/action/ServerActionSchedulerTest.java`
- Test: `src/test/java/top/qwind/mykei/action/ReachCheckTest.java`

**Interfaces:**
- `ServerActionScheduler`（纯 Java，无 Minecraft import）：
  - `public static final ServerActionScheduler INSTANCE = new ServerActionScheduler();`
  - `public CompletableFuture<Boolean> await(BooleanSupplier condition, long timeoutMs, BooleanSupplier cancelled)`：默认时钟 `System.nanoTime()`；在调用 `tick()` 时于服务端线程（生产）依次检查每个等待：`cancelled` 为真 → complete(false)；`condition.getAsBoolean()` 为真 → complete(true)；超过 `timeoutMs` → complete(false)；否则保留。返回的 future 由调用线程等待（可被中断，取消时 complete(false)）。
  - `public void tick()`：处理所有等待；`public int pendingCount()`；包内/测试用 `CompletableFuture<Boolean> await(BooleanSupplier condition, long timeoutMs, BooleanSupplier cancelled, LongSupplier clock)` 便于注入假时钟。
- `ReachCheck`（纯 Java）：`static boolean withinDistance(double eyeX, double eyeY, double eyeZ, double targetX, double targetY, double targetZ, double maxDistance)`（含边界 `<=`）；`static boolean validReach(double maxDistance)`（>0 且有限）。
- `ServerActionSupport`（Minecraft 相关，须在服务端线程调用）：
  - `record Context(MinecraftServer server, ServerPlayer player, ServerLevel level) {}`；
  - `static Context requireContext(MinecraftServer server)`：取唯一 `ServerPlayer`/`server.overworld()`？使用玩家当前维度 `player.serverLevel()`；拒绝玩家死亡/未连接/`isSpectator()`；返回 Context。
  - `static void requireBlockReach(Context ctx, BlockPos pos, Vec3 hitPoint)`：眼睛到 `hitPoint` 距离 ≤ `ctx.player().getBlockReach()`，否则 `IllegalArgumentException("Target block is out of reach")`。
  - `static void requireBlockLineOfSight(Context ctx, BlockPos target, Vec3 hitPoint)`：从眼睛到 `hitPoint` 用 `level.clip(new ClipContext(eye, hitPoint, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player))`，结果必须为 `MISS` 或命中目标 `BlockPos`（防止隔墙交互），否则 `IllegalArgumentException("Target block is not visible")`。
  - `static void requireEntityReachAndSight(Context ctx, Entity target)`：距离 ≤ `player.getEntityReach()` 且眼睛到实体中心/位置的方块 clip 未命中其它方块（同公式）。
  - `static Vec3 eye(Context ctx)`、`static BlockHitResult resolveHit(Context ctx, BlockPos pos, Direction faceOrNull)`：`faceOrNull==null` 时从眼睛朝方块中心做 `level.clip` 取命中面/命中点（若未命中目标方块则返回错误 `"Target block is not visible"`）；指定 face 时取该面中心/朝向玩家的可见点，校验触及+视线后构造 `new BlockHitResult(hitVec, face, pos, false)`。
- `ServerTickHook`：`@Mod.EventBusSubscriber(modid = MyKeiMod.MOD_ID, bus = Bus.FORGE)`；`@SubscribeEvent onServerTick(TickEvent.ServerTickEvent event)` 在 `event.phase == END` 调用 `ServerActionScheduler.INSTANCE.tick()`。设计上 `tick()` 由服务端线程调用；条件 lambda 只能在服务端线程读取世界/实体。

- [ ] **Step 1: 写失败测试**：
  - `ReachCheckTest`：等距离边界 true、超出 0.001 false、负/NaN/0 触及参数 `validReach` false。
  - `ServerActionSchedulerTest`（假时钟 `AtomicLong now`）：条件初始 false，`await(cond, 1000, ()->false, now::get)` 未完成；`now.add(100); tick()` 仍 pending；设条件 true 后 `tick()` future 为 true 且 pendingCount 0；取消 supplier true 后 tick → false；推进时钟超时 → false；future cancel/中断不会让后续 tick 卡住；多个等待混合（一个条件满足、一个超时）各自完成。
- [ ] **Step 2: 运行 RED**：`JAVA_HOME=/usr/lib/jvm/zulu-17.0.20.1-jdk ./gradlew --no-daemon test --tests 'top.qwind.mykei.action.ReachCheckTest' --tests 'top.qwind.mykei.action.ServerActionSchedulerTest'`。
- [ ] **Step 3: 实现**（`ServerActionScheduler` 用 `CopyOnWriteArrayList` 或同步列表 + 完成时移除；注意 `tick()` 抛异常不能让单个坏条件终止整批）。
- [ ] **Step 4: 运行 GREEN**。
- [ ] **Step 5: Commit**：`git commit -am "feat: add server tick scheduler and direct action validation helpers"`

---

### Task 2: `block.use`、`block.mine`、`item.use`

**Files:**
- Create: `src/main/java/top/qwind/mykei/action/ActionArgs.java`
- Create: `src/main/java/top/qwind/mykei/action/BlockActions.java`
- Create: `src/main/java/top/qwind/mykei/action/ServerBlockActions.java`
- Create: `src/main/java/top/qwind/mykei/tool/game/BlockUseTool.java`
- Create: `src/main/java/top/qwind/mykei/tool/game/BlockMineTool.java`
- Create: `src/main/java/top/qwind/mykei/tool/game/ItemUseTool.java`
- Modify: `src/main/java/top/qwind/mykei/client/KeiService.java`（注册三工具）
- Test: `src/test/java/top/qwind/mykei/action/ActionArgsTest.java`
- Test: `src/test/java/top/qwind/mykei/tool/game/BlockToolsTest.java`

**Interfaces:**
- `ActionArgs`（纯 Java）：`static BlockPos pos(JsonObject args, String key)` 接受 `{x,y,z}` 对象（整数，缺省或非数字抛 `IllegalArgumentException("Argument '<key>' must be an object with integer x, y, z")`）；`static Direction direction(JsonObject args, String key, Direction fallback)` 接受 `up/down/north/south/east/west`（大小写不敏感，缺省 fallback，非法抛错）；`static InteractionHand hand(JsonObject args)` 接受 `"main"`（默认）/`"offhand"`；`static int intInRange(JsonObject args, String key, int min, int max, int fallback)`；`static int requiredInt(JsonObject args, String key, int min, int max)`；`static String requiredString(JsonObject args, String key, int maxLength)`。
- `BlockActions` 接口（便于 fake）：
  - `JsonObject use(BlockPos pos, Direction faceOrNull, InteractionHand hand) throws Exception`
  - `JsonObject mine(BlockPos pos, BooleanSupplier cancelled) throws Exception`
  - `JsonObject useItem(InteractionHand hand, int holdTicks, BooleanSupplier cancelled) throws Exception`
- `ServerBlockActions implements BlockActions`（全部经 `IntegratedServerBridge.callServer(..., 30)`，长动作等待用 `ServerActionScheduler.INSTANCE.await(..., timeoutMs, cancelled)` 在 agent 线程等待）：
  - `use`：服务端线程取 Context → `ServerActionSupport.resolveHit(ctx, pos, face)`（内部触及+视线）→ 校验 `ctx.player().level()==ctx.level()` → 取对应手 `ItemStack` → `ctx.player().gameMode.useItemOn(ctx.player(), ctx.level(), stack, hand, hit)` → 返回 `{pos:{x,y,z}, block:"<block id>", face, hand, result:"<InteractionResult 枚举名>", consumed:<result.consumesAction()>}`（任何失败抛异常带明确原因；不得改视角；如结果为 FAIL 可在 data 中说明但不算基础设施异常）。
  - `mine`：服务端线程取 Context → 先取 `resolveHit(ctx, pos, null/face)` 取得 face 与触及/视线校验（若方块已为空气返回错误 `"Block is already air"`）→ 记录原始 block id → 调用 `ctx.player().gameMode.handleBlockBreakAction(pos, ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK, face, ctx.level().getMaxBuildHeight(), 0)`；若调用后仍非空气，则 `boolean done = ServerActionScheduler.INSTANCE.await(() -> ctx.level().getBlockState(pos).isAir(), 60_000L, cancelled).get()`；若因取消/超时未破坏，则调用 `ctx.player().gameMode.handleBlockBreakAction(pos, ServerboundPlayerActionPacket.Action.ABORT_DESTROY_BLOCK, face, ctx.level().getMaxBuildHeight(), 0)` 清理进度；返回 `{pos, block, broken:<air>, cancelled:<!done && cancelled>, timedOut:<!done && !cancelled>}`。若 START 后立刻 air（创造模式等）直接返回 broken=true。取消导致的返回使用 `ToolResult.error("Cancelled")` 或 data 标记，由工具统一处理（见工具接口）。若原版/模组事件拒绝了开始（保护事件取消、无破坏进度等），必须较快失败并返回 blocked 错误，不能等满 60 秒超时（实现时监听/探测开始状态，实机验证被拒场景）。**不要**直接调 `destroyBlock` 绕过原版时间/事件。
  - `useItem`：服务端线程取 Context → `stack = player.getItemInHand(hand)`，若空返回错误 `"Nothing in hand"`；`result = player.gameMode.useItem(player, level, stack, hand)`；若 `holdTicks>0`：调用 `player.startUsingItem(hand)`（若适合）并通过 `ServerActionScheduler.INSTANCE.await(() -> !player.isUsingItem() || ticks>=holdTicks, holdTicks*50+1000, cancelled)` 推进（在服务端 tick 中 `ServerPlayer`/`LivingEntity` 自然消耗使用时间；完成或取消后若 `player.isUsingItem()` 调 `player.releaseUsingItem()`）；返回 `{hand, item:"<item id>", result, heldTicks}`；取消时清理并返回受控取消结果。
- 工具接口：
  - `BlockUseTool(BlockActions actions)`：name `block.use`，PLAY，mutating，requiresConfirmation=true；schema `pos`（必填 `{x,y,z}`）、`face`（可选枚举字符串）、`hand`（可选）；`preview` → `"Use block at (x,y,z) face=<auto|face> hand=<hand>"`；`execute(args, ctx)` 解析参数→检查 `ctx.cancelled()`→`actions.use(...)`→`ToolResult.ok(data)`，`Cancelled` 结果转 `ToolResult.error("Cancelled")`，其他异常转 error。
  - `BlockMineTool(BlockActions actions)`：name `block.mine`，PLAY/mutating/confirm；schema `pos` 必填；`preview` → `"Mine block at (x,y,z)"`；execute 同上（取消返回 `ToolResult.error("Cancelled")`；超时返回错误 `"Mining timed out"` 或 data ok=false 由实现固定为 `ToolResult.ok(data)` 带 `timedOut` 布尔，统一按 data 约定：`broken=true` 成功 ok，`cancelled` → error `"Cancelled"`，`timedOut` → error `"Mining timed out"`）。
  - `ItemUseTool(BlockActions actions)`：name `item.use`，PLAY/mutating/confirm；schema `hand?`、`holdTicks?`（0..200 默认 0 整数）；`preview` → `"Use held item (main/offhand)"`（含 holdTicks）；execute 同上。
- `KeiService.create()` 构造 `new ServerBlockActions()` 并注册三工具。

- [ ] **Step 1: 写失败测试**：
  - `ActionArgsTest`：合法/缺字段/错误类型 pos、8 方向与非法方向、hand 默认/offhand/非法、int 范围与必填、requiredString 空/超长。
  - `BlockToolsTest`（fake `BlockActions` 记录参数）：三个工具的 name/permission/mutating()/requiresConfirmation()/schema/preview；`block.use` 解析 pos/face/hand 传给 fake、返回 data、取消前置检查；`block.mine` 传 `cancelled` supplier、fake 抛异常→error；`item.use` holdTicks 范围校验与默认值；三工具参数缺失返回 error 且 fake 不被调用。
- [ ] **Step 2: 运行 RED**。
- [ ] **Step 3: 实现**（注意 `ServerBlockActions` 内 `ServerActionScheduler.await` 的 `BooleanSupplier` 在服务端线程被调用，读取 `ServerLevel` 状态是线程安全的；工具在 worker 线程 `.get()`，被取消/超时时 future 完成）。
- [ ] **Step 4: 运行 GREEN** `... test --tests 'top.qwind.mykei.action.ActionArgsTest' --tests 'top.qwind.mykei.tool.game.BlockToolsTest'`。
- [ ] **Step 5: Commit**：`git commit -am "feat: add direct block and item interaction tools"`

---

### Task 3: `entity.interact`、`entity.attack` 与 `world.scan` 实体 ID

**Files:**
- Create: `src/main/java/top/qwind/mykei/action/EntityActions.java`
- Create: `src/main/java/top/qwind/mykei/action/ServerEntityActions.java`
- Create: `src/main/java/top/qwind/mykei/tool/game/EntityInteractTool.java`
- Create: `src/main/java/top/qwind/mykei/tool/game/EntityAttackTool.java`
- Modify: `src/main/java/top/qwind/mykei/tool/game/MinecraftGameQueries.java`（`scanWorld` 实体 JSON 增加 `entityId`）
- Modify: `src/main/java/top/qwind/mykei/client/KeiService.java`
- Test: `src/test/java/top/qwind/mykei/tool/game/EntityToolsTest.java`

**Interfaces:**
- `EntityActions`：`JsonObject interact(int entityId, InteractionHand hand) throws Exception`；`JsonObject attack(int entityId, InteractionHand hand) throws Exception`。
- `ServerEntityActions implements EntityActions`（均 `IntegratedServerBridge.callServer(..., 30)`）：
  - 取 Context；`Entity target = ctx.level().getEntity(entityId)`，null 或 `target == ctx.player()` → 抛 `IllegalArgumentException("Entity not found")` / `"Cannot target self"`；
  - `ServerActionSupport.requireEntityReachAndSight(ctx, target)`；
  - `interact`：`InteractionResult result = ctx.player().interactOn(target, hand)`；若 `result.consumesAction()` 调 `ctx.player().swing(hand)`；返回 `{entityId, type:"<entity type id>", name:target.getName().getString(), result:<枚举名>, consumed:...}`。
  - `attack`：检查 `ctx.player().getAttackStrengthScale(0.5f) >= 0.9f`，否则抛 `IllegalStateException("Attack cooldown not ready")`；记录 target 血量/名称；`ctx.player().attack(target); ctx.player().swing(hand); ctx.player().resetAttackStrengthTicker();` 返回 `{entityId, type, name, healthBefore, healthAfter, result:"attacked"}`。
- `EntityInteractTool(EntityActions actions)`：name `entity.interact`，PLAY/mutating/confirm；schema `{entityId:int required, hand?}`；`preview` → `"Interact with entity #<id> (<main|offhand>)"`；execute 解析 `entityId`（必填整数）、hand；调用 actions。
- `EntityAttackTool(EntityActions actions)`：name `entity.attack`，PLAY/mutating/confirm；schema 同上；`preview` → `"Attack entity #<id>"`；execute 同上。
- `MinecraftGameQueries.scanWorld`：`entities` 数组每个对象增加 `"entityId": entity.getId()`；其余字段不变。
- `KeiService.create()` 注册两工具。

- [ ] **Step 1: 写失败测试**（fake `EntityActions`）：两工具元数据/预览含 entityId/schema 校验（缺/非数字/字符串 entityId 报错且 fake 不被调用）、hand 解析、正常透传/异常转 error/取消前置检查；检查 `KeiService` 注册不直接在单测（集成编译）。
- [ ] **Step 2: 运行 RED**。
- [ ] **Step 3: 实现**（`MinecraftGameQueries` 改动保持现有 entities 字段兼容，只追加 entityId）。
- [ ] **Step 4: 运行 GREEN**。
- [ ] **Step 5: Commit**：`git commit -am "feat: add direct entity interaction tools and scan entity ids"`

---

### Task 4: 背包/容器/聊天工具与槽位统一

**Files:**
- Create: `src/main/java/top/qwind/mykei/action/InventorySlotMap.java`
- Create: `src/main/java/top/qwind/mykei/action/InventoryActions.java`
- Create: `src/main/java/top/qwind/mykei/action/ServerInventoryActions.java`
- Create: `src/main/java/top/qwind/mykei/action/ContainerActions.java`
- Create: `src/main/java/top/qwind/mykei/action/ServerContainerActions.java`
- Create: `src/main/java/top/qwind/mykei/action/ChatActions.java`
- Create: `src/main/java/top/qwind/mykei/action/ClientChatActions.java`
- Create: `src/main/java/top/qwind/mykei/tool/game/InventorySelectTool.java`
- Create: `src/main/java/top/qwind/mykei/tool/game/InventoryMoveTool.java`
- Create: `src/main/java/top/qwind/mykei/tool/game/ContainerReadTool.java`
- Create: `src/main/java/top/qwind/mykei/tool/game/ContainerTakeTool.java`
- Create: `src/main/java/top/qwind/mykei/tool/game/ContainerPutTool.java`
- Create: `src/main/java/top/qwind/mykei/tool/game/ChatSendTool.java`
- Modify: `src/main/java/top/qwind/mykei/tool/game/MinecraftGameQueries.java`（`inventory()` 槽位统一：每个物品增加 `slot` 数字与 `region`，保留已有字段；0–8 快捷栏、9–35 主背包、36–39 护甲、40 副手）
- Modify: `src/main/java/top/qwind/mykei/client/KeiService.java`
- Test: `src/test/java/top/qwind/mykei/action/InventorySlotMapTest.java`
- Test: `src/test/java/top/qwind/mykei/tool/game/InventoryContainerChatToolsTest.java`

**Interfaces:**
- `InventorySlotMap`（纯 Java，无 MC import）：`record SlotRef(int index, String region)`；`static SlotRef resolve(int slot, int size)`（0–8 hotbar index=slot；9–35 main index=slot；36–39 armor 映射到 `Inventory.armor` 索引：36→3(helmet)、37→2(chest)、38→1(legs)、39→0(boots)；40→offhand；其余或 `size` 不匹配抛 `IllegalArgumentException("Invalid inventory slot")`）；`static boolean isArmorSlot(int slot)`、`static boolean isOffhandSlot(int slot)`；测试覆盖 0/8/9/35/36–40/41/-1 边界。
- `InventoryActions`：`JsonObject select(int slot) throws Exception`；`JsonObject move(int fromSlot, int toSlot, int count) throws Exception`。
- `ServerInventoryActions implements InventoryActions`：
  - `select`：slot 必须 0–8；在客户端线程设置 `mc.player.getInventory().selected = slot` 并通过正常连接发送 `ServerboundSetCarriedItemPacket(slot)`（`mc.player.connection.send(...)`），再用 `IntegratedServerBridge.callServer` 设置/验证服务端 `ServerPlayer.getInventory().selected == slot`；返回 `{selectedSlot:slot}`。单人/多人均可用（不要求私人单人门槛，不使用服务端内部直接对象）。
  - `move`：私人单人门槛；服务端线程取 Context；校验源/目标槽（不被 `InventorySlotMap` 接受则报错，同槽报错）；数量 `count` 缺省整组、≤源堆数量；合并/交换/拆分规则：目标为空/同物品未满则转移 min(count, 容量)，目标不同则仅在 count 等于源整组或 count 缺省时整组交换（否则报错 `"Cannot partial-swap different items"`）；护甲槽（36–39）只接受对应 `ArmorItem`/可装备物品（使用 `LivingEntity.getEquipmentSlotForItem` 与槽位匹配检查），副手接受任意物品；移动后调用 `player.inventoryMenu.broadcastChanges()` 同步；返回 `{fromSlot,toSlot,moved,fromItem?,toItem?}`。实现可使用 `net.minecraft.world.inventory.InventoryMenu` 的槽位规则（`Slot.mayPlace`/`mayPickup`）或多层校验，但不得复制/丢失物品（先完整计算再一次性写回）。
- `ContainerActions`：`JsonObject read(BlockPos pos) throws Exception`；`JsonObject take(BlockPos pos, int containerSlot, int playerSlot, int count) throws Exception`；`JsonObject put(BlockPos pos, int playerSlot, int containerSlot, int count) throws Exception`。
- `ServerContainerActions implements ContainerActions`（全部 `IntegratedServerBridge.callServer`）：
  - 取 Context；`ServerActionSupport.resolveHit` 或 required block reach+sight 对目标方块位置校验（交互点取方块中心，要求触及+视线）；`BlockEntity be = level.getBlockEntity(pos)`，必须 `be instanceof Container container`，否则抛 `"Block is not a directly accessible container"`（提示用 `block.use` 打开界面回退）；
  - `read`：遍历 `container.getContainerSize()`（上限返回最多 64 槽并标注 truncated），返回 `{pos, size, slots:[{slot,item:{id,name,count}}]}`（空槽省略或写空？固定只列非空 + `size`）；不需要打开界面。
  - `take`：校验 containerSlot 0..size-1、playerSlot 通过 `InventorySlotMap`、count 1..64；取容器物品→校验 `container.canTakeItem`（若可用）；把物品放入玩家槽（遵守堆叠与槽位可放置；先模拟计算，空间不足则只移动可容纳数量，0 则报 `"No room in player inventory"`）；更新容器与玩家背包；`container.setChanged()` + `player.inventoryMenu.broadcastChanges()`；返回 `{moved, item, containerSlot, playerSlot}`。
  - `put`：反向，校验 `container.canPlaceItem(containerSlot, stack)`、堆叠、玩家槽取出、容器槽空或同物品未满；同步同上；返回 `{moved, item, ...}`。
- `ChatActions`：`JsonObject send(String message) throws Exception`；`ClientChatActions`：在客户端线程 `Minecraft.getInstance().player.connection.sendChat(message)`（不要求单人门槛）；返回 `{sent:true,message}`（工具结果不回显超过截断上限；长度 1..256 校验在工具）。
- 工具（均薄封装 + fake 单测）：
  - `InventorySelectTool`：`inventory.select`，PLAY/mutating/confirm；schema `{slot:int 0..8 required}`；preview `"Select hotbar slot <slot>"`。
  - `InventoryMoveTool`：`inventory.move`，PLAY/mutating/confirm；schema `{fromSlot:int required, toSlot:int required, count?:int 1..64}`；preview `"Move <count|all> from slot X to slot Y"`。
  - `ContainerReadTool`：`container.read`，OBSERVE，无确认；schema `{pos:{x,y,z} required}`；preview 默认无需确认（仍实现 preview `"Read container at (x,y,z)"`）；execute 用 `ActionArgs.pos`。
  - `ContainerTakeTool`：`container.take`，PLAY/mutating/confirm；schema `{pos, slot:int(containerSlot) required, playerSlot?:int default 0..40? required?}` — 固定 `{pos, containerSlot:int, playerSlot:int, count?:int 1..64}`；preview `"Take from container (x,y,z) slot C to inventory slot P (count)"`。
  - `ContainerPutTool`：`container.put`，PLAY/mutating/confirm；schema `{pos, playerSlot:int, containerSlot:int, count?:int 1..64}`；preview 同理。
  - `ChatSendTool`：`chat.send`，PLAY/mutating/confirm；schema `{message:string required}`；preview `"Send chat: <message>"`（截断 100）；execute 校验 1..256 → `actions.send`。
- `MinecraftGameQueries.inventory()`：storage 0–35、armor 36–39（按 `SlotRef` 映射：36 helmet、37 chest、38 legs、39 boots）、offhand 40；物品对象含 `slot` 数字和 `region`（`"hotbar"/"main"/"armor"/"offhand"`），保留原有 `selectedSlot`/`selectedItem`/`items`。
- `KeiService.create()` 注册 6 个新工具与对应服务实现。

- [ ] **Step 1: 写失败测试**：
  - `InventorySlotMapTest`：全边界映射与 `region` 字符串；36–40 映射；非法抛错。
  - `InventoryContainerChatToolsTest`（fake `InventoryActions`/`ContainerActions`/`ChatActions`）：五个/六个工具 name/permission/mutating/requiresConfirmation/preview/schema；参数校验（缺槽位、越界、空 chat、超长 256、count 0/65）；正常透传/异常转 error/取消前置检查；`container.read` 为 OBSERVE 无确认。
- [ ] **Step 2: 运行 RED**。
- [ ] **Step 3: 实现**（特别注意 `ServerContainerActions` 的“先计算后写入”与 `canPlaceItem`/`canTakeItem`；容器/背包同步调用 `broadcastChanges()`；`ServerInventoryActions.move` 不改变视角）。
- [ ] **Step 4: 运行 GREEN** 全量单测。
- [ ] **Step 5: Commit**：`git commit -am "feat: add direct inventory, container and chat tools"`

---

### Task 5: 注册、系统提示、实机验证与文档

**Files:**
- Modify: `src/main/java/top/qwind/mykei/client/KeiService.java`（确认 Plan 2 所有工具已注册）
- Modify: `src/main/java/top/qwind/mykei/agent/KeiPrompt.java`
- Modify: `docs/DESIGN.md`、`docs/ROADMAP.md`、`docs/HANDOFF.md`

**Steps:**
- [ ] **Step 1: 更新 `KeiPrompt.systemPrompt()`** 增加规则：优先使用直接交互工具（`block.use`/`block.mine`/`item.use`/`entity.interact`/`entity.attack`/`inventory.select`/`inventory.move`/`container.read/take/put`）按坐标/`entityId`/槽位操作；不要转视角或尝试看向目标；直接交互不可用（多人/隔墙/超距/非 Container）时如实说明（后续 Plan 3 才接键鼠回退）；被取消/拒绝不要重试已取消动作，改为询问用户；`world.scan` 返回的 `entityId` 用于实体寻址；`chat.send` 只发聊天、不用于命令（命令用 `command.run`）。
- [ ] **Step 2: 全量测试与构建**：`JAVA_HOME=/usr/lib/jvm/zulu-17.0.20.1-jdk ./gradlew --no-daemon test`（全绿）→ `./gradlew --no-daemon build`（BUILD SUCCESSFUL）。
- [ ] **Step 3: 部署 `build/libs/mykei-1.0.0.jar` 到 `/home/qwind/.minecraft/versions/my-KEI-Test/mods/mykei-0.1.0.jar`**（保留测试实例 API Key，不复制到 Monifactory 原实例）。
- [ ] **Step 4: 实机验证（`DISPLAY=:1`，脚本 `/tmp/opencode/launch_mykei_test.sh`；可用真实模型或 `/tmp/opencode/mock_llm.py` 触发工具，截图存 `/tmp/opencode/omnipotence-direct-*.png`）**：
  1. 权限 `play`（或 operator）打开 KEI OS；记录 `player.state` 的 yaw/pitch/position；通过工具/对话触发 `block.use`（放置手持方块或按按钮/拉杆/打开容器）、`block.mine`（挖泥土/石头，先正确工具，验证耗时与耐久消耗/掉落；创造模式可立即破坏）、`entity.interact`/`entity.attack`（生成测试实体如牛/僵尸或测试实例现有实体，验证 `world.scan` 有新 `entityId`、冷却与伤害）。每个动作后再读 `player.state` 断言 yaw/pitch/position 完全不变；截图/日志留证。
  2. 边界：目标超出触及距离、隔墙目标、spectator 模式（`/gamemode spectator` 测试后切回）、物品栏空时 `item.use` 均返回可读错误且世界不变；非私人单人环境（LAN 有其他玩家/多人不可用时）返回明确错误（可单测 + 代码路径，如能 LAN 实测更好）。
  3. `inventory.select` 切快捷栏并验证客户端/服务端手持一致；`inventory.move` 移动/合并/拆分/交换槽位（含护甲槽限制、整组与部分规则），检查无复制/丢失；`container.read/take/put` 对测试箱子（以及熔炉/木桶之一）：不打开 GUI 即可读/放/取物品，槽位限制生效；非 Container 方块（如工作台）返回明确提示。
  4. `chat.send` 发送一条测试聊天并出现于聊天栏；`/kei stop` 取消正在进行的 `block.mine`（选较硬方块确保耗时足够或在确认等待中取消）：方块不被破坏、挖掘进度中止、HUD 清除；UI Stop、Esc 关闭 KEI OS、KEI OS 关闭时按真实移动/攻击键同样中断；挖掘时 KEI OS 关闭后被写工具请求自动重开；游戏暂停时动作报 `Game is paused`。
  5. 测试后恢复测试世界/配置（权限恢复 `observe`，`confirmWrites=true`，不打印 API Key），确认 `latest.log` 无 mykei 相关异常。
- [ ] **Step 5: 更新文档**：`docs/DESIGN.md` 记录直接交互实现与边界，`docs/ROADMAP.md` 追加 Plan 2 验证记录（单测数、截图路径），`docs/HANDOFF.md` 更新状态、已知限制（容器仅 Container、无移动/转视角、合成台等留待回退层）与测试数。
- [ ] **Step 6: Commit**：`git commit -am "docs: record omnipotence direct interaction implementation"`

---

## 后续计划

- Plan 3（`docs/archive/plans/2026-12-22-omnipotence-fallback-input.md`）：确认覆盖层、结构化读屏、界面截图、模拟键鼠与 KEI OS 恢复。
