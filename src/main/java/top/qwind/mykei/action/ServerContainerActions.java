package top.qwind.mykei.action;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.items.IItemHandler;

public final class ServerContainerActions implements ContainerActions {
    @Override
    public JsonObject read(BlockPos pos) throws Exception {
        return IntegratedServerBridge.callServer(server -> {
            ServerActionSupport.Context ctx = ServerActionSupport.requireContext(server);
            BlockInventory inventory = requireInventory(ctx, pos);
            int size = inventory.size();
            int scanLimit = Math.min(size, 4096);
            JsonArray slots = new JsonArray();
            boolean truncated = false;
            for (int i = 0; i < scanLimit; i++) {
                ItemStack stack = inventory.get(i);
                if (stack == null || stack.isEmpty()) {
                    continue;
                }
                if (slots.size() >= 64) {
                    truncated = true;
                    break;
                }
                JsonObject entry = new JsonObject();
                entry.addProperty("slot", i);
                entry.add("item", PlayerInventoryAccess.summary(stack));
                slots.add(entry);
            }
            if (size > scanLimit) {
                truncated = true;
            }
            JsonObject out = new JsonObject();
            out.add("pos", posJson(pos));
            out.addProperty("size", size);
            out.add("slots", slots);
            if (truncated) {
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
            BlockInventory container = requireInventory(ctx, pos);
            validateContainerSlot(container, containerSlot);
            ServerPlayer player = ctx.player();
            Inventory inventory = player.getInventory();
            ItemStack stack = container.get(containerSlot);
            if (stack == null || stack.isEmpty()) {
                throw new IllegalStateException("Container slot is empty");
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
            ItemStack simulated = container.extract(containerSlot, toMove, true);
            if (simulated == null || simulated.isEmpty()) {
                throw new IllegalStateException("Container refuses to give this item");
            }
            int move = Math.min(toMove, simulated.getCount());
            ItemStack taken = container.extract(containerSlot, move, false);
            if (taken == null || taken.isEmpty()) {
                throw new IllegalStateException("Container returned no items");
            }
            int moved = Math.min(taken.getCount(), move);
            ItemStack takenCopy = taken.copy();
            takenCopy.setCount(moved);
            if (target.isEmpty()) {
                PlayerInventoryAccess.set(inventory, playerSlot, takenCopy.copy());
            } else {
                target.grow(moved);
            }
            container.markChanged();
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
            BlockInventory container = requireInventory(ctx, pos);
            validateContainerSlot(container, containerSlot);
            ServerPlayer player = ctx.player();
            Inventory inventory = player.getInventory();
            ItemStack source = PlayerInventoryAccess.get(inventory, playerSlot);
            if (source.isEmpty()) {
                throw new IllegalStateException("Player slot is empty");
            }
            ItemStack existing = container.get(containerSlot);
            if (existing != null && !existing.isEmpty()
                    && !ItemStack.isSameItemSameTags(existing, source)) {
                throw new IllegalStateException("Container slot is occupied by another item");
            }
            ItemStack wanted = source.copy();
            wanted.setCount(Math.min(count, source.getCount()));
            ItemStack simulatedLeft = container.insert(containerSlot, wanted.copy(), true);
            int simulatedLeftCount = simulatedLeft == null ? wanted.getCount() : simulatedLeft.getCount();
            int accepted = wanted.getCount() - simulatedLeftCount;
            if (accepted <= 0) {
                throw new IllegalStateException("No room in container or container refuses this item");
            }
            ItemStack toInsert = source.copy();
            toInsert.setCount(accepted);
            ItemStack leftOver = container.insert(containerSlot, toInsert.copy(), false);
            int leftOverCount = leftOver == null ? accepted : leftOver.getCount();
            int moved = accepted - leftOverCount;
            if (moved <= 0) {
                throw new IllegalStateException("Container refuses this item in that slot");
            }
            int remaining = source.getCount() - moved;
            PlayerInventoryAccess.set(inventory, playerSlot, remaining <= 0 ? ItemStack.EMPTY
                    : PlayerInventoryAccess.withCount(source, remaining));
            container.markChanged();
            player.inventoryMenu.broadcastChanges();
            ItemStack movedStack = source.copy();
            movedStack.setCount(moved);
            JsonObject out = new JsonObject();
            out.addProperty("moved", moved);
            out.add("item", PlayerInventoryAccess.summary(movedStack));
            out.addProperty("containerSlot", containerSlot);
            out.addProperty("playerSlot", playerSlot);
            return out;
        }, 30);
    }

    @Override
    public JsonObject takeAll(BlockPos pos) throws Exception {
        return IntegratedServerBridge.callServer(server -> {
            ServerActionSupport.Context ctx = ServerActionSupport.requireContext(server);
            BlockInventory container = requireInventory(ctx, pos);
            ServerPlayer player = ctx.player();
            Inventory inventory = player.getInventory();
            int size = container.size();
            int scanLimit = Math.min(size, 4096);
            int totalMoved = 0;
            JsonArray entries = new JsonArray();
            for (int i = 0; i < scanLimit; i++) {
                ItemStack stack = container.get(i);
                if (stack == null || stack.isEmpty()) {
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
                    if (capacity >= stack.getCount()) {
                        capacity = stack.getCount();
                        break;
                    }
                }
                int toMove = Math.min(stack.getCount(), capacity);
                if (toMove <= 0) {
                    continue;
                }
                ItemStack extracted = container.extract(i, toMove, false);
                if (extracted == null || extracted.isEmpty()) {
                    continue;
                }
                int remaining = Math.min(extracted.getCount(), toMove);
                ItemStack template = extracted.copy();
                template.setCount(1);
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
                    ItemStack part = extracted.copy();
                    part.setCount(add);
                    PlayerInventoryAccess.set(inventory, slot, part);
                    remaining -= add;
                    totalMoved += add;
                    entries.add(entry(i, slot, add, part));
                }
            }
            if (totalMoved <= 0) {
                throw new IllegalStateException(
                        "No items were moved: container is empty, player inventory is full, or container refuses them");
            }
            container.markChanged();
            player.inventoryMenu.broadcastChanges();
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
            BlockInventory container = requireInventory(ctx, pos);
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
            int size = Math.min(container.size(), 4096);
            int totalMoved = 0;
            JsonArray entries = new JsonArray();
            for (int slot = 0; slot <= 35; slot++) {
                ItemStack source = PlayerInventoryAccess.get(inventory, slot);
                if (source == null || source.isEmpty() || source.getItem() != item) {
                    continue;
                }
                ItemStack moving = source.copy();
                int initialCount = moving.getCount();
                for (int j = 0; j < size && !moving.isEmpty(); j++) {
                    ItemStack target = container.get(j);
                    if (target != null && !target.isEmpty()
                            && !ItemStack.isSameItemSameTags(target, moving)) {
                        continue;
                    }
                    ItemStack wanted = moving.copy();
                    ItemStack simulated = container.insert(j, wanted.copy(), true);
                    int accepted = wanted.getCount() - (simulated == null ? wanted.getCount()
                            : simulated.getCount());
                    if (accepted <= 0) {
                        continue;
                    }
                    wanted.setCount(accepted);
                    ItemStack leftOver = container.insert(j, wanted.copy(), false);
                    int moved = accepted - (leftOver == null ? accepted : leftOver.getCount());
                    if (moved <= 0) {
                        continue;
                    }
                    moving.shrink(moved);
                    totalMoved += moved;
                    ItemStack part = moving.copy();
                    part.setCount(moved);
                    entries.add(entry(j, slot, moved, part));
                }
                if (moving.getCount() != initialCount) {
                    PlayerInventoryAccess.set(inventory, slot,
                            moving.isEmpty() ? ItemStack.EMPTY : moving);
                }
            }
            if (totalMoved <= 0) {
                throw new IllegalStateException(
                        "No items were moved: container is full, missing the requested item, or refuses it");
            }
            container.markChanged();
            player.inventoryMenu.broadcastChanges();
            JsonObject out = new JsonObject();
            out.add("pos", posJson(pos));
            out.addProperty("moved", totalMoved);
            out.add("entries", entries);
            return out;
        }, 30);
    }

    private interface BlockInventory {
        int size();

        ItemStack get(int slot);

        ItemStack extract(int slot, int count, boolean simulate);

        ItemStack insert(int slot, ItemStack stack, boolean simulate);

        void markChanged();
    }

    private static final class ContainerInventory implements BlockInventory {
        private final Container container;

        ContainerInventory(Container container) {
            this.container = container;
        }

        @Override
        public int size() {
            return container.getContainerSize();
        }

        @Override
        public ItemStack get(int slot) {
            ItemStack stack = container.getItem(slot);
            return stack == null ? ItemStack.EMPTY : stack;
        }

        @Override
        public ItemStack extract(int slot, int count, boolean simulate) {
            ItemStack stack = get(slot);
            if (stack.isEmpty() || !container.canTakeItem(container, slot, stack)) {
                return ItemStack.EMPTY;
            }
            int take = Math.min(count, stack.getCount());
            if (take <= 0) {
                return ItemStack.EMPTY;
            }
            if (simulate) {
                return PlayerInventoryAccess.withCount(stack, take);
            }
            ItemStack removed = container.removeItem(slot, take);
            return removed == null ? ItemStack.EMPTY : removed;
        }

        @Override
        public ItemStack insert(int slot, ItemStack stack, boolean simulate) {
            if (stack == null || stack.isEmpty()) {
                return ItemStack.EMPTY;
            }
            ItemStack existing = get(slot);
            if (!existing.isEmpty() && !ItemStack.isSameItemSameTags(existing, stack)) {
                return stack.copy();
            }
            int max = Math.max(1, Math.min(stack.getMaxStackSize(), container.getMaxStackSize()));
            int space = max - existing.getCount();
            int moved = Math.min(space, stack.getCount());
            if (moved <= 0) {
                return stack.copy();
            }
            ItemStack part = stack.copy();
            part.setCount(moved);
            if (!container.canPlaceItem(slot, part)) {
                return stack.copy();
            }
            if (!simulate) {
                if (existing.isEmpty()) {
                    container.setItem(slot, part.copy());
                } else {
                    existing.grow(moved);
                    container.setItem(slot, existing);
                }
            }
            ItemStack leftover = stack.copy();
            leftover.shrink(moved);
            return leftover.isEmpty() ? ItemStack.EMPTY : leftover;
        }

        @Override
        public void markChanged() {
            container.setChanged();
        }
    }

    private static final class ItemHandlerInventory implements BlockInventory {
        private final IItemHandler handler;

        ItemHandlerInventory(IItemHandler handler) {
            this.handler = handler;
        }

        @Override
        public int size() {
            return handler.getSlots();
        }

        @Override
        public ItemStack get(int slot) {
            ItemStack stack = handler.getStackInSlot(slot);
            return stack == null ? ItemStack.EMPTY : stack;
        }

        @Override
        public ItemStack extract(int slot, int count, boolean simulate) {
            ItemStack result = handler.extractItem(slot, count, simulate);
            return result == null ? ItemStack.EMPTY : result;
        }

        @Override
        public ItemStack insert(int slot, ItemStack stack, boolean simulate) {
            if (stack == null || stack.isEmpty()) {
                return ItemStack.EMPTY;
            }
            ItemStack result = handler.insertItem(slot, stack.copy(), simulate);
            return result == null ? stack.copy() : result;
        }

        @Override
        public void markChanged() {
        }
    }

    private static BlockInventory requireInventory(ServerActionSupport.Context ctx, BlockPos pos) {
        ServerActionSupport.resolveHit(ctx, pos, null);
        BlockEntity blockEntity = ctx.level().getBlockEntity(pos);
        if (blockEntity instanceof Container container) {
            return new ContainerInventory(container);
        }
        if (blockEntity != null) {
            LazyOptional<IItemHandler> capability = blockEntity.getCapability(ForgeCapabilities.ITEM_HANDLER, null);
            if (!capability.isPresent()) {
                for (Direction direction : Direction.values()) {
                    capability = blockEntity.getCapability(ForgeCapabilities.ITEM_HANDLER, direction);
                    if (capability.isPresent()) {
                        break;
                    }
                }
            }
            IItemHandler handler = capability.resolve().orElse(null);
            if (handler != null) {
                return new ItemHandlerInventory(handler);
            }
        }
        throw new IllegalArgumentException(
                "Block is not a directly accessible container or item handler; open its GUI with block.use and use the input fallback");
    }

    private static JsonObject entry(int containerSlot, int playerSlot, int count, ItemStack stack) {
        JsonObject e = new JsonObject();
        e.addProperty("containerSlot", containerSlot);
        e.addProperty("playerSlot", playerSlot);
        e.addProperty("count", count);
        JsonObject item = PlayerInventoryAccess.summary(stack);
        if (item != null) {
            item.addProperty("count", count);
            e.add("item", item);
        }
        return e;
    }

    private static void validateCount(int count) {
        if (count < 1 || count > 64) {
            throw new IllegalArgumentException("Count must be between 1 and 64");
        }
    }

    private static void validateContainerSlot(BlockInventory container, int slot) {
        if (slot < 0 || slot >= container.size()) {
            throw new IllegalArgumentException("Invalid container slot");
        }
    }

    private static JsonObject posJson(BlockPos pos) {
        JsonObject out = new JsonObject();
        out.addProperty("x", pos.getX());
        out.addProperty("y", pos.getY());
        out.addProperty("z", pos.getZ());
        return out;
    }
}
