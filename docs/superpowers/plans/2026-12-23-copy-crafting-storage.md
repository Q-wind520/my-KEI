# Copy, Crafting and Storage Access Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [x]`) syntax for tracking.

**Goal:** Add code-block copy buttons, direct `inventory.craft` crafting, and provider-based Curios/backpack/toolbelt/modded container storage access to my-KEI.

**Architecture:** Markdown parser emits a `CodeBlock` block rendered as a card with a clickable copy button; `KeiScreen` tracks visible button rectangles and uses Minecraft's clipboard. Crafting is a PLAY tool backed by `ServerInventoryActions.craft`, which simulates real `CraftingRecipe`s on a virtual 3×3 grid against a copy of the player's inventory and requires a nearby crafting table for recipes that do not fit 2×2. Storage is exposed through `StorageActions`/`ServerStorageActions` and a provider registry (`CuriosStorageProvider`, `SophisticatedBackpacksStorageProvider`, `ToolBeltStorageProvider`, `GenericItemHandlerStorageProvider`); `container.*` also falls back to block `ForgeCapabilities.ITEM_HANDLER`.

**Tech Stack:** Java 17, Minecraft 1.20.1 Forge 47.4.28, Gson, JUnit 5, optional reflection bridges.

**Spec:** `docs/superpowers/specs/2026-12-23-copy-crafting-storage-design.md`

## Global Constraints

- Optional mod bridges must be reflective and degrade silently when mods are absent; no compile-time Curios/Sophisticated/ToolBelt dependencies.
- Preserve permission/confirmation semantics: new write tools are PLAY + `requiresConfirmation=true` + `mutating`; read tools are OBSERVE.
- Keep `player.inventory` working when storage access is unavailable (multiplayer or no server bridge).
- Java 17, existing package layout, Chinese/English i18n keys must stay in parity.
- Use `JAVA_HOME=/usr/lib/jvm/zulu-17.0.20.1-jdk ./gradlew --no-daemon test` for verification.

## Review Focus

- Code block with no closing fence, empty code, very long lines, and scrolling: copy must contain exact raw code and button hitbox must match visible row.
- Crafting with tool-durability remainders, multi-output recipes, partial missing materials, full inventory, and 3×3 table boundary at exactly 4 blocks.
- Storage identifier stability when backpack is in Curios vs hotbar, backing out of nested storage errors, and non-`Container` block entities exposing `IItemHandler`.
- `player.inventory` output size stays bounded when many storages exist.
- Cancellation and confirmation behavior for new write tools matches existing container/inventory tools.

---

### Task 1: Markdown code blocks and copy button

**Files:**
- Modify: `src/main/java/top/qwind/mykei/client/MarkdownRenderer.java`
- Create: `src/main/java/top/qwind/mykei/client/CodeBlockLayout.java`
- Modify: `src/main/java/top/qwind/mykei/client/KeiScreen.java`
- Modify: `src/main/resources/assets/mykei/lang/en_us.json`, `zh_cn.json`
- Tests: `src/test/java/top/qwind/mykei/client/MarkdownRendererTest.java`, `src/test/java/top/qwind/mykei/client/CodeBlockLayoutTest.java`

**Interfaces:**
- `MarkdownRenderer.CodeBlock(String language, String code) implements Block`
- `CodeBlockLayout.copyButton(...) -> Rect`, `CodeBlockLayout.hit(...) -> boolean` (pure ints)
- `I18n` keys: `kei.code.copy`, `kei.code.copied`, `kei.code.untitled`

- [x] Write failing tests for fenced code parsing (language, multi-line raw text, empty/unclosed block) and copy button geometry/hit.
- [x] Run targeted tests, confirm failure.
- [x] Implement parser `CodeBlock`; render code card + button in `KeiScreen`; add clipboard click handling and feedback; add lang keys.
- [x] Run targeted tests and full test suite; commit.

### Task 2: Direct crafting tool and virtual crafting

**Files:**
- Modify: `src/main/java/top/qwind/mykei/action/InventoryActions.java`
- Create: `src/main/java/top/qwind/mykei/action/CraftingRules.java`
- Modify: `src/main/java/top/qwind/mykei/action/ServerInventoryActions.java`
- Create: `src/main/java/top/qwind/mykei/tool/game/InventoryCraftTool.java`
- Modify: `src/main/java/top/qwind/mykei/client/KeiService.java`, `src/main/java/top/qwind/mykei/agent/KeiPrompt.java`
- Tests: `src/test/java/top/qwind/mykei/action/CraftingRulesTest.java`, `src/test/java/top/qwind/mykei/tool/game/InventoryCraftToolTest.java`

**Interfaces:**
- `InventoryActions.craft(String recipeId, String item, int count, BlockPos tablePos)` default throws
- `CraftingRules`: `requiredCrafts(int desiredOutput, int outputPerCraft)`, `withinRadius(BlockPos player, BlockPos target, double radius)`, `matchesOutput(...)`
- Tool `inventory.craft` schema: `item`, `recipeId`, `count` (1–64), `tablePos`

- [x] Write failing tests for rules + tool delegation/validation/preview/cancel/error.
- [x] Run targeted tests, confirm failure.
- [x] Implement virtual `CraftingGrid`, recipe selection, 4-block crafting-table check, inventory-copy simulation with remainder/output handling, and whole-batch write-back; register tool and update prompt.
- [x] Run targeted tests and full suite; commit.

### Task 3: Storage providers, storage tools, inventory summary, IItemHandler containers

**Files:**
- Create: `src/main/java/top/qwind/mykei/action/StorageActions.java`
- Create: `src/main/java/top/qwind/mykei/action/StorageContainerHandle.java`
- Create: `src/main/java/top/qwind/mykei/action/PlayerStorageProvider.java`
- Create: `src/main/java/top/qwind/mykei/action/PlayerStorageRegistry.java`
- Create: `src/main/java/top/qwind/mykei/action/CuriosStorageProvider.java`
- Create: `src/main/java/top/qwind/mykei/action/SophisticatedBackpacksStorageProvider.java`
- Create: `src/main/java/top/qwind/mykei/action/ToolBeltStorageProvider.java`
- Create: `src/main/java/top/qwind/mykei/action/GenericItemHandlerStorageProvider.java`
- Create: `src/main/java/top/qwind/mykei/action/ServerStorageActions.java`
- Create tools: `StorageListTool`, `StorageReadTool`, `StorageTakeTool`, `StoragePutTool`, `StorageTakeAllTool`, `StoragePutAllTool` under `tool/game`
- Modify: `ServerContainerActions.java`, `PlayerInventoryTool.java`, `KeiService.java`, `KeiPrompt.java`
- Tests: `StorageToolsTest.java`, `StorageProvidersTest.java`, extend `BasicGameToolsTest.java` / `InventoryContainerChatToolsTest.java`

**Interfaces:**
- `StorageActions` methods matching plan spec.
- `PlayerStorageProvider`: `String id(); boolean available(); void collect(ServerPlayer player, List<StorageContainerHandle> out);`
- Tools: `storage.list`, `storage.read`, `storage.take`, `storage.put`, `storage.take_all`, `storage.put_all`
- `PlayerInventoryTool(GameQueries, StorageActions)` merges `curios`/`storages` summaries; existing one-arg constructor retained.
- `ServerContainerActions` handles both `Container` and Forge `IItemHandler`.

- [x] Write failing tests for storage tool schemas/permissions/preview/delegation/errors and provider availability/registry defaults; `player.inventory` merge behavior.
- [x] Run targeted tests, confirm failure.
- [x] Implement actions/providers/tools, merge summary into `player.inventory`, add `IItemHandler` block fallback, register tools, update prompt.
- [x] Run targeted tests and full suite; commit.

### Task 4: Documentation, build and deployment

**Files:**
- Modify: `docs/DESIGN.md`, `docs/HANDOFF.md`
- Build jar; backup and deploy to Monifactory.

- [x] Update docs: tool count (55), tests, storage/crafting/copy behavior, known limits.
- [x] Run full test suite and build; confirm all tests pass.
- [x] Commit, deploy jar to `/home/qwind/.minecraft/versions/Monifactory/mods/`, verify hash; keep backup of prior jar.
