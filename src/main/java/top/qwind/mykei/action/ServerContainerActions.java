package top.qwind.mykei.action;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntity;

public final class ServerContainerActions implements ContainerActions {
    @Override
    public JsonObject read(BlockPos pos) throws Exception {
        return IntegratedServerBridge.callServer(server -> {
            ServerActionSupport.Context ctx = ServerActionSupport.requireContext(server);
            Container container = requireContainer(ctx, pos);
            int size = container.getContainerSize();
            int limit = Math.min(size, 64);
            JsonArray slots = new JsonArray();
            for (int i = 0; i < limit; i++) {
                ItemStack stack = container.getItem(i);
                if (stack == null || stack.isEmpty()) {
                    continue;
                }
                JsonObject entry = new JsonObject();
                entry.addProperty("slot", i);
                entry.add("item", PlayerInventoryAccess.summary(stack));
                slots.add(entry);
            }
            JsonObject out = new JsonObject();
            out.add("pos", posJson(pos));
            out.addProperty("size", size);
            out.add("slots", slots);
            if (size > limit) {
                out.addProperty("truncated", true);
            }
            return out;
        }, 30);
    }

    @Override
    public JsonObject take(BlockPos pos, int containerSlot, int playerSlot, int count) throws Exception {
        validateCount(count);
        InventorySlotMap.resolve(playerSlot, 41);
        return IntegratedServerBridge.callServer(server -> {
            ServerActionSupport.Context ctx = ServerActionSupport.requireContext(server);
            Container container = requireContainer(ctx, pos);
            validateContainerSlot(container, containerSlot);
            ServerPlayer player = ctx.player();
            Inventory inventory = player.getInventory();
            ItemStack stack = container.getItem(containerSlot);
            if (stack == null || stack.isEmpty()) {
                throw new IllegalStateException("Container slot is empty");
            }
            if (!container.canTakeItem(container, containerSlot, stack)) {
                throw new IllegalStateException("Container refuses to give this item");
            }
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
            ItemStack taken = container.removeItem(containerSlot, toMove);
            int moved = taken == null || taken.isEmpty() ? 0 : Math.min(taken.getCount(), toMove);
            if (moved <= 0) {
                throw new IllegalStateException("Container returned no items");
            }
            ItemStack takenCopy = taken.copy();
            takenCopy.setCount(moved);
            if (target.isEmpty()) {
                PlayerInventoryAccess.set(inventory, playerSlot, takenCopy.copy());
            } else {
                target.grow(moved);
            }
            container.setChanged();
            player.inventoryMenu.broadcastChanges();
            JsonObject out = new JsonObject();
            out.addProperty("moved", moved);
            out.add("item", PlayerInventoryAccess.summary(takenCopy));
            out.addProperty("containerSlot", containerSlot);
            out.addProperty("playerSlot", playerSlot);
            return out;
        }, 30);
    }

    @Override
    public JsonObject put(BlockPos pos, int playerSlot, int containerSlot, int count) throws Exception {
        validateCount(count);
        InventorySlotMap.resolve(playerSlot, 41);
        return IntegratedServerBridge.callServer(server -> {
            ServerActionSupport.Context ctx = ServerActionSupport.requireContext(server);
            Container container = requireContainer(ctx, pos);
            validateContainerSlot(container, containerSlot);
            ServerPlayer player = ctx.player();
            Inventory inventory = player.getInventory();
            ItemStack source = PlayerInventoryAccess.get(inventory, playerSlot);
            if (source.isEmpty()) {
                throw new IllegalStateException("Player slot is empty");
            }
            ItemStack target = container.getItem(containerSlot);
            if (target != null && !target.isEmpty() && !ItemStack.isSameItemSameTags(target, source)) {
                throw new IllegalStateException("Container slot is occupied by another item");
            }
            if (!container.canPlaceItem(containerSlot, PlayerInventoryAccess.withCount(source, Math.min(count, source.getCount())))) {
                throw new IllegalStateException("Container refuses this item in that slot");
            }
            int max = Math.max(1, Math.min(source.getMaxStackSize(), container.getMaxStackSize()));
            int space = max - (target == null || target.isEmpty() ? 0 : target.getCount());
            int toMove = Math.min(count, Math.min(source.getCount(), space));
            if (toMove <= 0) {
                throw new IllegalStateException("No room in container");
            }
            if (target == null || target.isEmpty()) {
                container.setItem(containerSlot, PlayerInventoryAccess.withCount(source, toMove));
            } else {
                target.grow(toMove);
                container.setItem(containerSlot, target);
            }
            PlayerInventoryAccess.set(inventory, playerSlot,
                    PlayerInventoryAccess.withCount(source, source.getCount() - toMove));
            container.setChanged();
            player.inventoryMenu.broadcastChanges();
            JsonObject out = new JsonObject();
            out.addProperty("moved", toMove);
            out.add("item", PlayerInventoryAccess.summary(source));
            out.addProperty("containerSlot", containerSlot);
            out.addProperty("playerSlot", playerSlot);
            return out;
        }, 30);
    }

    @Override
    public JsonObject takeAll(BlockPos pos) throws Exception {
        return IntegratedServerBridge.callServer(server -> {
            ServerActionSupport.Context ctx = ServerActionSupport.requireContext(server);
            Container container = requireContainer(ctx, pos);
            ServerPlayer player = ctx.player();
            Inventory inventory = player.getInventory();
            int size = container.getContainerSize();
            int totalMoved = 0;
            JsonArray entries = new JsonArray();
            for (int i = 0; i < size; i++) {
                ItemStack stack = container.getItem(i);
                if (stack == null || stack.isEmpty()) {
                    continue;
                }
                if (!container.canTakeItem(container, i, stack)) {
                    continue;
                }
                int maxStack = Math.max(1, Math.min(stack.getMaxStackSize(), 64));
                int capacity = 0;
                for (int slot = 0; slot <= 35; slot++) {
                    ItemStack target = PlayerInventoryAccess.get(inventory, slot);
                    if (target == null || target.isEmpty()) {
                        capacity += maxStack;
                    } else if (ItemStack.isSameItemSameTags(target, stack)) {
                        capacity += Math.max(0, Math.min(maxStack, target.getMaxStackSize()) - target.getCount());
                    }
                }
                int toMove = Math.min(stack.getCount(), capacity);
                if (toMove <= 0) {
                    continue;
                }
                ItemStack taken = container.removeItem(i, toMove);
                int moved = taken == null || taken.isEmpty() ? 0 : Math.min(taken.getCount(), toMove);
                if (moved <= 0) {
                    continue;
                }
                ItemStack template = taken.copy();
                template.setCount(moved);
                int remaining = moved;
                for (int slot = 0; slot <= 35 && remaining > 0; slot++) {
                    ItemStack target = PlayerInventoryAccess.get(inventory, slot);
                    if (target == null || target.isEmpty()
                            || !ItemStack.isSameItemSameTags(target, template)) {
                        continue;
                    }
                    int max = Math.max(1, Math.min(template.getMaxStackSize(), target.getMaxStackSize()));
                    int add = Math.min(remaining, max - target.getCount());
                    if (add <= 0) {
                        continue;
                    }
                    target.grow(add);
                    remaining -= add;
                    totalMoved += add;
                    entries.add(entry(i, slot, add, template));
                }
                for (int slot = 0; slot <= 35 && remaining > 0; slot++) {
                    ItemStack target = PlayerInventoryAccess.get(inventory, slot);
                    if (target != null && !target.isEmpty()) {
                        continue;
                    }
                    int add = Math.min(remaining, Math.max(1, template.getMaxStackSize()));
                    ItemStack part = template.copy();
                    part.setCount(add);
                    PlayerInventoryAccess.set(inventory, slot, part);
                    remaining -= add;
                    totalMoved += add;
                    entries.add(entry(i, slot, add, part));
                }
            }
            if (totalMoved > 0) {
                container.setChanged();
                player.inventoryMenu.broadcastChanges();
            }
            JsonObject out = new JsonObject();
            out.add("pos", posJson(pos));
            out.addProperty("moved", totalMoved);
            out.add("entries", entries);
            return out;
        }, 30);
    }

    @Override
    public JsonObject putAll(BlockPos pos, String itemId) throws Exception {
        return IntegratedServerBridge.callServer(server -> {
            ServerActionSupport.Context ctx = ServerActionSupport.requireContext(server);
            Container container = requireContainer(ctx, pos);
            ServerPlayer player = ctx.player();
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
            int size = container.getContainerSize();
            int totalMoved = 0;
            JsonArray entries = new JsonArray();
            for (int slot = 0; slot <= 35; slot++) {
                ItemStack source = PlayerInventoryAccess.get(inventory, slot);
                if (source == null || source.isEmpty() || source.getItem() != item) {
                    continue;
                }
                int remaining = source.getCount();
                int maxStack = Math.max(1, Math.min(source.getMaxStackSize(), container.getMaxStackSize()));
                for (int j = 0; j < size && remaining > 0; j++) {
                    ItemStack target = container.getItem(j);
                    boolean empty = target == null || target.isEmpty();
                    if (!empty && !ItemStack.isSameItemSameTags(target, source)) {
                        continue;
                    }
                    int space = maxStack - (empty ? 0 : target.getCount());
                    if (space <= 0) {
                        continue;
                    }
                    int add = Math.min(remaining, space);
                    ItemStack part = source.copy();
                    part.setCount(add);
                    if (!container.canPlaceItem(j, part)) {
                        continue;
                    }
                    if (empty) {
                        container.setItem(j, part);
                    } else {
                        target.grow(add);
                        container.setItem(j, target);
                    }
                    remaining -= add;
                    totalMoved += add;
                    entries.add(entry(j, slot, add, part));
                }
                PlayerInventoryAccess.set(inventory, slot,
                        remaining <= 0 ? ItemStack.EMPTY : PlayerInventoryAccess.withCount(source, remaining));
            }
            if (totalMoved > 0) {
                container.setChanged();
                player.inventoryMenu.broadcastChanges();
            }
            JsonObject out = new JsonObject();
            out.add("pos", posJson(pos));
            out.addProperty("moved", totalMoved);
            out.add("entries", entries);
            return out;
        }, 30);
    }

    private static JsonObject entry(int containerSlot, int playerSlot, int count, ItemStack stack) {
        JsonObject e = new JsonObject();
        e.addProperty("containerSlot", containerSlot);
        e.addProperty("playerSlot", playerSlot);
        e.addProperty("count", count);
        e.add("item", PlayerInventoryAccess.summary(stack));
        return e;
    }

    private static void validateCount(int count) {
        if (count < 1 || count > 64) {
            throw new IllegalArgumentException("Count must be between 1 and 64");
        }
    }

    private static void validateContainerSlot(Container container, int slot) {
        if (slot < 0 || slot >= container.getContainerSize()) {
            throw new IllegalArgumentException("Invalid container slot");
        }
    }

    private static Container requireContainer(ServerActionSupport.Context ctx, BlockPos pos) {
        ServerActionSupport.resolveHit(ctx, pos, null);
        BlockEntity blockEntity = ctx.level().getBlockEntity(pos);
        if (!(blockEntity instanceof Container container)) {
            throw new IllegalArgumentException(
                    "Block is not a directly accessible container; open its GUI with block.use and use the input fallback");
        }
        return container;
    }

    private static JsonObject posJson(BlockPos pos) {
        JsonObject out = new JsonObject();
        out.addProperty("x", pos.getX());
        out.addProperty("y", pos.getY());
        out.addProperty("z", pos.getZ());
        return out;
    }
}
