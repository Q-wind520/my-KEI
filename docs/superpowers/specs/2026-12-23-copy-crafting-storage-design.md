# 代码块复制、直连合成与扩展存储访问设计

- 日期：2026-12-23
- 状态：已由用户确认（按推荐方案执行）
- 关联计划：[`../plans/2026-12-23-copy-crafting-storage.md`](../plans/2026-12-23-copy-crafting-storage.md)

## 意图

解决 Monifactory 实测中的三个可用性问题：

1. KEI OS 聊天里的 Markdown 围栏代码块不能一键复制到系统剪贴板。
2. 没有直接合成工具，只能靠近并打开工作台后逐格模拟点击，受朝向/距离/轮数影响且不可靠。
3. 只能看到原版 41 格背包和实现原版 `Container` 的方块，看不到 Curios 饰品、精妙背包（内容存于世界 SavedData）和 ToolBelt，也无法与精妙存储等仅暴露 Forge `IItemHandler` 的方块交互。

## 目标与非目标

### 目标

- 每个围栏代码块在聊天中显示独立卡片、语言标签和「复制」按钮；点击后复制完整原文，并短暂显示「已复制」。
- 新增内置 `inventory.craft` 工具，直接在服务端模拟真实配方合成，不再打开工作台界面。
- 3×3 配方要求玩家 4 格内存在工作台（自动识别，不必对准/打开/站在方块旁）；2×2 配方直接使用随身物品栏合成。可以用 `tablePos` 显式指定目标工作台。
- 新增 provider 化存储访问：Curios 槽位、精妙背包（Sophisticated Backpacks）、ToolBelt、以及任何在物品上暴露 `ForgeCapabilities.ITEM_HANDLER` 的装备/随身物品；`container.*` 扩展支持方块实体上的 `ForgeCapabilities.ITEM_HANDLER`（覆盖精妙存储等模组容器）。
- `player.inventory` 结果附带已装备的 Curios 物品和可访问存储摘要，模型无需猜测即可发现这些空间。
- 不引入对 Curios / Sophisticated Backpacks / ToolBelt 的编译期依赖，继续使用可选反射桥接；缺失模组时自动跳过。

### 非目标

- 不实现外部 MCP/HTTP 服务；工具仍为模组内置 agent 工具。
- 不实现通过 GUI 逐格摆放的合成（保留现有 GUI fallback 作为其他场景兜底）。
- 不接入所有模组自定义存储；未暴露标准 `IItemHandler` 且无专用 provider 的模组只保留定义/截图能力。

## 设计

### 1. Markdown 围栏代码块与复制按钮

- `MarkdownRenderer.Block` 增加 `CodeBlock(String language, String code)`；解析器遇到围栏时收集直到闭合围栏（或文件结束）的原始行，用 `\n` 连接，不包含末尾换行；空的围栏语言允许，界面显示回退标题。
- `KeiScreen` 将 `CodeBlock` 转为代码块视觉行：头部行（语言 + 右侧复制按钮）和代码正文行（自动换行、卡片背景/边框）。宽高/按钮位置由纯函数 `CodeBlockLayout` 计算，便于单测。
- 每次渲染聊天时重建可见复制按钮命中矩形；点击后通过 `Minecraft.getInstance().keyboardHandler.setClipboard(code)` 写入剪贴板，并在约 1.5 秒内把按钮显示为「已复制」。不改变消息缓存签名逻辑之外的现有聊天渲染行为。

### 2. 直连合成 `inventory.craft`

- 新工具 `inventory.craft`（PLAY、mutating、requiresConfirmation）参数：
  - `item`：目标物品 ID（也接受配方输出显示名/配方 ID 的宽松匹配；优先精确 ID）。
  - `recipeId`：可选，优先精确配方 ID（来自 `recipes.lookup`）。
  - `count`：期望产出物品数量，1–64（默认 1），按整次合成向上取整。
  - `tablePos`：可选 `{x,y,z}`，显式指定用于 3×3 的合成台。
- `InventoryActions` 增加默认 `craft(recipeId, item, count, tablePos)`；`ServerInventoryActions` 在整合服务端线程实现：
  - 仅处理 `RecipeType.CRAFTING` 配方，按 ID/输出精确匹配；遍历候选配方直到找到当前材料足够且工作台满足的一条。
  - 通过真实 `CraftingRecipe` 对象在自实现的 `CraftingGrid` 中匹配、`assemble` 和 `getRemainingItems`，支持有序/无序、工具占位/耐久变化与返还物、多产出配方。
  - 3×3 判定基于 `recipe.canCraftInDimensions(2, 2)`；需要工作台时，若提供 `tablePos` 验证该位置为工作台且在 4 格内，否则在玩家周围欧氏距离 4 格内搜索最近的 `Blocks.CRAFTING_TABLE`（不要求视线）。找不到时返回明确错误，提示靠近或放置工作台。
  - 先在一份玩家物品栏副本（主背包 0–35 + 副手）上规划整个批量合成：每次从可用槽位选择匹配原料、扣除、放回返还物、把产出并入 0–35；全部成功后一次性写回服务端玩家背包并 `broadcastChanges`；任何步骤失败不改动真实背包。
  - 结果返回 `recipeId`、`output`、`crafted`（执行合成次数）、`produced`（实际产出物品数）、`producedItems`、`station`（`inventory`/`crafting_table`）、可选 `tablePos`、以及操作后的相关物品变化摘要。
- 在 `KeiService` 注册工具，并更新系统提示词与工具计数文档。

### 3. Provider 化存储访问

#### 通用接口

- `StorageActions`（action 层）：`list()`、`read(storage, offset, limit)`、`take(storage, storageSlot, playerSlot, count)`、`put(storage, playerSlot, storageSlot, count)`、`takeAll(storage)`、`putAll(storage, itemId)`。
- 每个可访问存储容器由 `StorageContainerHandle` 描述：`id`（如 `curios:back`、`backpack:inventory:35`、`backpack:curios:back:0`、`toolbelt:belt`、`item_handler:inventory:12`）、`provider`、`name`、`location`、`item`（所属装备摘要，可选）、底层 `IItemHandler` 与变更同步回调。
- `PlayerStorageProvider`：`id()`、`available()`、`collect(ServerPlayer, List<StorageContainerHandle>)`。`PlayerStorageRegistry.defaults()` 按顺序注册：
  1. `CuriosStorageProvider`：反射 `CuriosApi.getCuriosInventory(player)` → `getCurios()`；每个槽位组作为一个存储容器，将 `ICurioStacksHandler.getStacks()` 转为 Forge `IItemHandlerModifiable`（该接口已在 Forge API 中）。同时输出已装备物品列表用于 `player.inventory`/`list`。修改后调用 `player.inventoryMenu.broadcastChanges()`，由 Curios 的 tick 同步逻辑处理差异。
  2. `SophisticatedBackpacksStorageProvider`：检测 `sophisticatedbackpacks`；在玩家物品栏/副手/Curios 槽中查找背包物品，反射 `CapabilityBackpackWrapper.getCapabilityInstance()` 与 wrapper `getInventoryHandler()` 得到原始 `IItemHandler`（不依赖过滤器）；修改通过 handler 的插入/提取触发其内部保存到 SavedData。
  3. `ToolBeltStorageProvider`：检测 `toolbelt`；反射 `BeltFinder.findBelt(player)` 获取腰带物品，并用 `ToolBeltInventory(ItemStack)` 构造 `IItemHandler`；修改后反射 `BeltFinder.sendSync(player)` 同步客户端。
  4. `GenericItemHandlerStorageProvider`：对未被上述 provider 覆盖的随身物品/装备，查询 `stack.getCapability(ForgeCapabilities.ITEM_HANDLER)`，有槽位即作为 `item_handler:<location>` 暴露。
- 位置标识：原版物品栏 `inventory:<slot>`，Curios `curios:<slotType>:<index>`。所有 provider 在服务端线程执行（`IntegratedServerBridge.callServer`）。

#### 工具与既有工具扩展

- 新增工具（`KeiService` 注册、提示词说明）：
  - `storage.list`（OBSERVE）：返回 `storages`（摘要：id/provider/name/location/item/slots/usedSlots/itemCount）与 `curios`（已装备条目：slot/index/item）。
  - `storage.read`（OBSERVE）：按 storage id 读取非空槽位，支持 `offset`/`limit`（默认 64）。
  - `storage.take`（PLAY 写）：指定 `storage`/`storageSlot`/`playerSlot`/`count`，从存储取到玩家槽位。
  - `storage.put`（PLAY 写）：从 `playerSlot` 放入存储槽位，按实际接收量扣除。
  - `storage.take_all` 与 `storage.put_all`：与容器批量工具同语义，主背包 0–35 与存储间搬运。
- `player.inventory`：若 `StorageActions` 可用（单人整合服），附加 `curios` 已装备列表与 `storages` 摘要；查询失败时保持原版结果不报错。
- `ServerContainerActions`：抽象 `BlockInventory` 包装 `Container` 或 `LazyOptional<ForgeCapabilities.ITEM_HANDLER>`；`container.read/take/put/take_all/put_all` 在方块不是 `Container` 时自动尝试 Forge `IItemHandler`，覆盖精妙存储箱子/桶等。
- 权限/确认规则沿用现有：读取 OBSERVE 无需确认；`storage.take/put/take_all/put_all` 为 PLAY 写操作，走 `confirmWrites`/会话允许/全部接受逻辑；`inventory.craft` 同为 PLAY 写操作。

## 约束与验证

- Java 17、Forge 1.20.1、纯客户端模组结构不变；新增可选模组桥接全部反射并捕获失败。
- 单测覆盖：Markdown 代码块解析与复制按钮布局、合成工具参数/权限/预览/错误、合成规则纯函数、存储工具参数/权限/预览/错误、`player.inventory` 合并摘要、provider 在无模组环境下的可用性。Minecraft 运行时胶水通过编译和部署后实机验证。
- 完成后更新 `docs/DESIGN.md`、`docs/HANDOFF.md`，运行完整测试并部署到 Monifactory 实例。
