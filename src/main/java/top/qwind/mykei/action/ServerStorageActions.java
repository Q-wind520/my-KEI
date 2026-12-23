package top.qwind.mykei.action;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class ServerStorageActions implements StorageActions {
    private final PlayerStorageRegistry registry;

    public ServerStorageActions() {
        this(PlayerStorageRegistry.defaults());
    }

    public ServerStorageActions(PlayerStorageRegistry registry) {
        this.registry = registry == null ? PlayerStorageRegistry.defaults() : registry;
    }

    @Override
    public JsonObject list() throws Exception {
        return IntegratedServerBridge.callServer(server -> {
            ServerActionSupport.Context ctx = ServerActionSupport.requireContext(server);
            ServerPlayer player = ctx.player();
            List<StorageContainerHandle> handles = registry.collect(player);
            JsonObject out = new JsonObject();
            JsonArray storages = new JsonArray();
            JsonArray curios = new JsonArray();
            for (StorageContainerHandle handle : handles) {
                int usedSlots = 0;
                int itemCount = 0;
                boolean curio = "curios".equals(handle.provider());
                String slotType = curio && handle.id().startsWith("curios:")
                        ? handle.id().substring("curios:".length()) : "";
                for (int slot = 0; slot < handle.slots(); slot++) {
                    ItemStack stack = handle.stack(slot);
                    if (stack.isEmpty()) {
                        continue;
                    }
                    usedSlots++;
                    itemCount += stack.getCount();
                    if (curio) {
                        JsonObject entry = new JsonObject();
                        entry.addProperty("slot", slotType);
                        entry.addProperty("index", slot);
                        JsonObject item = PlayerInventoryAccess.summary(stack);
                        if (item != null) {
                            entry.add("item", item);
                        }
                        curios.add(entry);
                    }
                }
                JsonObject summary = baseSummary(handle);
                JsonObject represented = PlayerInventoryAccess.summary(handle.representedItem());
                if (represented != null) {
                    summary.add("item", represented);
                }
                summary.addProperty("slots", handle.slots());
                summary.addProperty("usedSlots", usedSlots);
                summary.addProperty("itemCount", itemCount);
                storages.add(summary);
            }
            out.add("storages", storages);
            out.add("curios", curios);
            JsonArray providers = new JsonArray();
            for (PlayerStorageProvider provider : registry.providers()) {
                JsonObject entry = new JsonObject();
                entry.addProperty("id", provider.id());
                boolean available = false;
                try {
                    available = provider.available();
                } catch (RuntimeException ignored) {
                }
                entry.addProperty("available", available);
                providers.add(entry);
            }
            out.add("providers", providers);
            return out;
        }, 30);
    }

    @Override
    public JsonObject read(String storage, int offset, int limit) throws Exception {
        return IntegratedServerBridge.callServer(server -> {
            ServerActionSupport.Context ctx = ServerActionSupport.requireContext(server);
            StorageContainerHandle handle = requireHandle(registry.collect(ctx.player()), storage);
            int safeOffset = Math.max(0, offset);
            int safeLimit = Math.max(1, Math.min(128, limit));
            List<JsonObject> entries = new ArrayList<>();
            for (int slot = 0; slot < handle.slots(); slot++) {
                ItemStack stack = handle.stack(slot);
                if (stack.isEmpty()) {
                    continue;
                }
                JsonObject entry = new JsonObject();
                entry.addProperty("slot", slot);
                JsonObject item = PlayerInventoryAccess.summary(stack);
                if (item != null) {
                    entry.add("item", item);
                }
                entries.add(entry);
            }
            int start = Math.min(safeOffset, entries.size());
            int end = Math.min(entries.size(), start + safeLimit);
            JsonArray page = new JsonArray();
            for (int i = start; i < end; i++) {
                page.add(entries.get(i));
            }
            JsonObject out = baseSummary(handle);
            JsonObject represented = PlayerInventoryAccess.summary(handle.representedItem());
            if (represented != null) {
                out.add("item", represented);
            }
            out.addProperty("size", handle.slots());
            out.addProperty("total", entries.size());
            out.addProperty("offset", safeOffset);
            out.addProperty("limit", safeLimit);
            out.addProperty("returned", page.size());
            out.add("slots", page);
            if (end < entries.size()) {
                out.addProperty("hasMore", true);
                out.addProperty("nextOffset", end);
            }
            return out;
        }, 30);
    }

    @Override
    public JsonObject take(String storage, int storageSlot, int playerSlot, int count) throws Exception {
        validateCount(count);
        return IntegratedServerBridge.callServer(server -> {
            ServerActionSupport.Context ctx = ServerActionSupport.requireContext(server);
            ServerPlayer player = ctx.player();
            StorageContainerHandle handle = requireHandle(registry.collect(player), storage);
            validateStorageSlot(handle, storageSlot);
            InventorySlotMap.resolve(playerSlot, 41);
            ItemStack stack = handle.stack(storageSlot).copy();
            if (stack.isEmpty()) {
                throw new IllegalStateException("Storage slot is empty");
            }
            Inventory inventory = player.getInventory();
            if (!PlayerInventoryAccess.canAccept(playerSlot, stack)) {
                throw new IllegalArgumentException("Player slot does not accept this item");
            }
            ItemStack target = PlayerInventoryAccess.get(inventory, playerSlot);
            if (!target.isEmpty() && !ItemStack.isSameItemSameTags(target, stack)) {
                throw new IllegalStateException("Target player slot is occupied by another item");
            }
            int max = Math.max(1, Math.min(stack.getMaxStackSize(), 64));
            int space = max - (target.isEmpty() ? 0 : target.getCount());
            int toMove = Math.min(count, Math.min(stack.getCount(), space));
            if (toMove <= 0) {
                throw new IllegalStateException("No room in player inventory");
            }
            ItemStack taken = handle.extract(storageSlot, toMove, false);
            if (taken == null || taken.isEmpty()) {
                throw new IllegalStateException("Storage refuses to give this item");
            }
            int moved = Math.min(taken.getCount(), toMove);
            ItemStack takenCopy = taken.copy();
            takenCopy.setCount(moved);
            if (target.isEmpty()) {
                PlayerInventoryAccess.set(inventory, playerSlot, takenCopy.copy());
            } else {
                target.grow(moved);
            }
            handle.markChanged();
            player.inventoryMenu.broadcastChanges();
            JsonObject out = new JsonObject();
            out.addProperty("storage", handle.id());
            out.addProperty("storageSlot", storageSlot);
            out.addProperty("playerSlot", playerSlot);
            out.addProperty("moved", moved);
            out.add("item", PlayerInventoryAccess.summary(takenCopy));
            return out;
        }, 30);
    }

    @Override
    public JsonObject put(String storage, int playerSlot, int storageSlot, int count) throws Exception {
        validateCount(count);
        return IntegratedServerBridge.callServer(server -> {
            ServerActionSupport.Context ctx = ServerActionSupport.requireContext(server);
            ServerPlayer player = ctx.player();
            StorageContainerHandle handle = requireHandle(registry.collect(player), storage);
            validateStorageSlot(handle, storageSlot);
            InventorySlotMap.resolve(playerSlot, 41);
            Inventory inventory = player.getInventory();
            ItemStack source = PlayerInventoryAccess.get(inventory, playerSlot);
            if (source.isEmpty()) {
                throw new IllegalStateException("Player slot is empty");
            }
            ItemStack existing = handle.stack(storageSlot);
            if (!existing.isEmpty() && !ItemStack.isSameItemSameTags(existing, source)) {
                throw new IllegalStateException("Storage slot is occupied by another item");
            }
            int limit = Math.max(1, Math.min(handle.slotLimit(storageSlot),
                    Math.max(1, source.getMaxStackSize())));
            int space = limit - (existing.isEmpty() ? 0 : existing.getCount());
            int toMove = Math.min(count, Math.min(source.getCount(), space));
            if (toMove <= 0) {
                throw new IllegalStateException("No room in storage");
            }
            ItemStack wanted = source.copy();
            wanted.setCount(toMove);
            ItemStack leftover = handle.insert(storageSlot, wanted, false);
            int leftoverCount = leftover == null ? toMove
                    : Math.max(0, Math.min(toMove, leftover.getCount()));
            int moved = toMove - leftoverCount;
            if (moved <= 0) {
                throw new IllegalStateException("Storage does not accept this item");
            }
            int remaining = source.getCount() - moved;
            PlayerInventoryAccess.set(inventory, playerSlot, remaining <= 0 ? ItemStack.EMPTY
                    : PlayerInventoryAccess.withCount(source, remaining));
            handle.markChanged();
            player.inventoryMenu.broadcastChanges();
            ItemStack movedStack = source.copy();
            movedStack.setCount(moved);
            JsonObject out = new JsonObject();
            out.addProperty("storage", handle.id());
            out.addProperty("storageSlot", storageSlot);
            out.addProperty("playerSlot", playerSlot);
            out.addProperty("moved", moved);
            out.add("item", PlayerInventoryAccess.summary(movedStack));
            return out;
        }, 30);
    }

    @Override
    public JsonObject takeAll(String storage) throws Exception {
        return IntegratedServerBridge.callServer(server -> {
            ServerActionSupport.Context ctx = ServerActionSupport.requireContext(server);
            ServerPlayer player = ctx.player();
            StorageContainerHandle handle = requireHandle(registry.collect(player), storage);
            Inventory inventory = player.getInventory();
            int totalMoved = 0;
            JsonArray entries = new JsonArray();
            for (int slot = 0; slot < handle.slots(); slot++) {
                ItemStack stack = handle.stack(slot);
                if (stack.isEmpty()) {
                    continue;
                }
                int max = Math.max(1, Math.min(stack.getMaxStackSize(), 64));
                int capacity = 0;
                for (int playerSlot = 0; playerSlot <= 35; playerSlot++) {
                    ItemStack target = PlayerInventoryAccess.get(inventory, playerSlot);
                    if (target.isEmpty()) {
                        capacity += max;
                    } else if (ItemStack.isSameItemSameTags(target, stack)) {
                        capacity += Math.max(0, max - target.getCount());
                    }
                    if (capacity >= stack.getCount()) {
                        capacity = stack.getCount();
                        break;
                    }
                }
                int toMove = Math.min(stack.getCount(), capacity);
                if (toMove <= 0) {
                    continue;
                }
                ItemStack taken = handle.extract(slot, toMove, false);
                if (taken == null || taken.isEmpty()) {
                    continue;
                }
                int remaining = Math.min(taken.getCount(), toMove);
                ItemStack template = taken.copy();
                template.setCount(1);
                for (int playerSlot = 0; playerSlot <= 35 && remaining > 0; playerSlot++) {
                    ItemStack target = PlayerInventoryAccess.get(inventory, playerSlot);
                    if (target.isEmpty() || !ItemStack.isSameItemSameTags(target, template)) {
                        continue;
                    }
                    int limit = Math.max(1, Math.min(max, target.getMaxStackSize()));
                    int add = Math.min(remaining, Math.max(0, limit - target.getCount()));
                    if (add <= 0) {
                        continue;
                    }
                    target.grow(add);
                    remaining -= add;
                    totalMoved += add;
                    entries.add(entry(slot, playerSlot, add, template));
                }
                for (int playerSlot = 0; playerSlot <= 35 && remaining > 0; playerSlot++) {
                    ItemStack target = PlayerInventoryAccess.get(inventory, playerSlot);
                    if (!target.isEmpty()) {
                        continue;
                    }
                    int add = Math.min(remaining, max);
                    ItemStack part = taken.copy();
                    part.setCount(add);
                    PlayerInventoryAccess.set(inventory, playerSlot, part);
                    remaining -= add;
                    totalMoved += add;
                    entries.add(entry(slot, playerSlot, add, template));
                }
            }
            if (totalMoved <= 0) {
                throw new IllegalStateException(
                        "No items were moved: storage is empty, player inventory is full, or storage refuses them");
            }
            handle.markChanged();
            player.inventoryMenu.broadcastChanges();
            JsonObject out = new JsonObject();
            out.addProperty("storage", handle.id());
            out.addProperty("moved", totalMoved);
            out.add("entries", entries);
            return out;
        }, 30);
    }

    @Override
    public JsonObject putAll(String storage, String itemId) throws Exception {
        return IntegratedServerBridge.callServer(server -> {
            ServerActionSupport.Context ctx = ServerActionSupport.requireContext(server);
            ServerPlayer player = ctx.player();
            StorageContainerHandle handle = requireHandle(registry.collect(player), storage);
            Inventory inventory = player.getInventory();
            Item item;
            if (itemId == null || itemId.isBlank()) {
                ItemStack held = player.getMainHandItem();
                if (held.isEmpty()) {
                    throw new IllegalStateException("Main hand is empty and no itemId was provided");
                }
                item = held.getItem();
            } else {
                ResourceLocation id = ResourceLocation.tryParse(itemId.trim());
                if (id == null || !BuiltInRegistries.ITEM.containsKey(id)) {
                    throw new IllegalArgumentException("Unknown item id: " + itemId);
                }
                item = BuiltInRegistries.ITEM.get(id);
                if (item == Items.AIR) {
                    throw new IllegalArgumentException("Unknown item id: " + itemId);
                }
            }
            int totalMoved = 0;
            JsonArray entries = new JsonArray();
            for (int playerSlot = 0; playerSlot <= 35; playerSlot++) {
                ItemStack source = PlayerInventoryAccess.get(inventory, playerSlot);
                if (source.isEmpty() || source.getItem() != item) {
                    continue;
                }
                ItemStack moving = source.copy();
                int initialCount = moving.getCount();
                int max = Math.max(1, Math.min(moving.getMaxStackSize(), 64));
                for (int slot = 0; slot < handle.slots() && !moving.isEmpty(); slot++) {
                    ItemStack target = handle.stack(slot);
                    if (!target.isEmpty() && !ItemStack.isSameItemSameTags(target, moving)) {
                        continue;
                    }
                    int limit = Math.max(1, Math.min(handle.slotLimit(slot), max));
                    int space = limit - (target.isEmpty() ? 0 : target.getCount());
                    if (space <= 0) {
                        continue;
                    }
                    int add = Math.min(moving.getCount(), space);
                    ItemStack wanted = moving.copy();
                    wanted.setCount(add);
                    ItemStack simulated = handle.insert(slot, wanted.copy(), true);
                    int simulatedLeft = simulated == null ? add
                            : Math.max(0, Math.min(add, simulated.getCount()));
                    int accepted = add - simulatedLeft;
                    if (accepted <= 0) {
                        continue;
                    }
                    wanted.setCount(accepted);
                    ItemStack leftover = handle.insert(slot, wanted.copy(), false);
                    int leftoverCount = leftover == null ? accepted
                            : Math.max(0, Math.min(accepted, leftover.getCount()));
                    int moved = accepted - leftoverCount;
                    if (moved <= 0) {
                        continue;
                    }
                    moving.shrink(moved);
                    totalMoved += moved;
                    ItemStack template = moving.copy();
                    template.setCount(moved);
                    entries.add(entry(slot, playerSlot, moved, template));
                }
                if (moving.getCount() != initialCount) {
                    PlayerInventoryAccess.set(inventory, playerSlot,
                            moving.isEmpty() ? ItemStack.EMPTY : moving);
                }
            }
            if (totalMoved <= 0) {
                throw new IllegalStateException(
                        "No items were moved: storage is full, missing the requested item, or refuses it");
            }
            handle.markChanged();
            player.inventoryMenu.broadcastChanges();
            JsonObject out = new JsonObject();
            out.addProperty("storage", handle.id());
            out.addProperty("moved", totalMoved);
            out.add("entries", entries);
            return out;
        }, 30);
    }

    private static StorageContainerHandle requireHandle(List<StorageContainerHandle> handles, String storage) {
        if (storage == null || storage.isBlank()) {
            throw new IllegalArgumentException("storage is required");
        }
        String wanted = storage.trim();
        for (StorageContainerHandle handle : handles) {
            if (handle.id().equalsIgnoreCase(wanted)) {
                return handle;
            }
        }
        StorageContainerHandle providerMatch = null;
        int providerMatches = 0;
        for (StorageContainerHandle handle : handles) {
            if (handle.provider().equalsIgnoreCase(wanted)) {
                providerMatch = handle;
                providerMatches++;
            }
        }
        if (providerMatches == 1) {
            return providerMatch;
        }
        if (providerMatches > 1) {
            throw new IllegalArgumentException("Storage id is ambiguous; use one of the full ids from storage.list");
        }
        throw new IllegalArgumentException("Unknown storage: " + storage + ". Call storage.list to discover storage ids.");
    }

    private static void validateCount(int count) {
        if (count < 1 || count > 64) {
            throw new IllegalArgumentException("Count must be between 1 and 64");
        }
    }

    private static void validateStorageSlot(StorageContainerHandle handle, int slot) {
        if (slot < 0 || slot >= handle.slots()) {
            throw new IllegalArgumentException("Invalid storage slot");
        }
    }

    private static JsonObject baseSummary(StorageContainerHandle handle) {
        JsonObject out = new JsonObject();
        out.addProperty("id", handle.id());
        out.addProperty("provider", handle.provider());
        out.addProperty("name", handle.name());
        out.addProperty("location", handle.location());
        return out;
    }

    private static JsonObject entry(int storageSlot, int playerSlot, int count, ItemStack stack) {
        JsonObject entry = new JsonObject();
        entry.addProperty("storageSlot", storageSlot);
        entry.addProperty("playerSlot", playerSlot);
        entry.addProperty("count", count);
        JsonObject item = PlayerInventoryAccess.summary(stack);
        if (item != null) {
            item.addProperty("count", count);
            entry.add("item", item);
        }
        return entry;
    }
}
