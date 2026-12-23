package top.qwind.mykei.action;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.StackedContentsCompatible;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.common.crafting.IShapedRecipe;
import top.qwind.mykei.util.KeiThreads;

public final class ServerInventoryActions implements InventoryActions {
    @Override
    public JsonObject select(int slot) throws Exception {
        if (slot < 0 || slot > 8) {
            throw new IllegalArgumentException("Hotbar slot must be between 0 and 8");
        }
        boolean singleplayer;
        singleplayer = KeiThreads.callClient(() -> {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft == null || minecraft.player == null) {
                throw new IllegalStateException("Player is not in a world");
            }
            minecraft.player.getInventory().selected = slot;
            if (minecraft.player.connection != null) {
                minecraft.player.connection.send(new ServerboundSetCarriedItemPacket(slot));
            }
            MinecraftServer server = minecraft.getSingleplayerServer();
            return server != null && SingleplayerGuard.isPrivateSingleplayer(true,
                    server.getPlayerList().getPlayerCount());
        });
        if (singleplayer) {
            try {
                IntegratedServerBridge.callServer(server -> {
                    ServerPlayer player = IntegratedServerBridge.requireLocalPlayer(server);
                    player.getInventory().selected = slot;
                    return null;
                }, 10);
            } catch (Exception ignored) {
            }
        }
        JsonObject out = new JsonObject();
        out.addProperty("selectedSlot", slot);
        return out;
    }

    @Override
    public JsonObject move(int fromSlot, int toSlot, int count) throws Exception {
        if (fromSlot == toSlot) {
            throw new IllegalArgumentException("Source and target slots must differ");
        }
        InventorySlotMap.resolve(fromSlot, 41);
        InventorySlotMap.resolve(toSlot, 41);
        if (count < 0) {
            throw new IllegalArgumentException("Count must not be negative");
        }
        return IntegratedServerBridge.callServer(server -> {
            ServerActionSupport.Context ctx = ServerActionSupport.requireContext(server);
            ServerPlayer player = ctx.player();
            Inventory inventory = player.getInventory();
            ItemStack source = PlayerInventoryAccess.get(inventory, fromSlot);
            if (source.isEmpty()) {
                throw new IllegalStateException("Source slot is empty");
            }
            int requested = count <= 0 ? source.getCount() : count;
            if (requested > source.getCount()) {
                throw new IllegalArgumentException("Not enough items in source slot");
            }
            ItemStack destination = PlayerInventoryAccess.get(inventory, toSlot);
            int moved;
            if (destination.isEmpty() || ItemStack.isSameItemSameTags(source, destination)) {
                if (!PlayerInventoryAccess.canAccept(toSlot, source)) {
                    throw new IllegalArgumentException("Target slot does not accept this item");
                }
                int max = Math.max(1, Math.min(source.getMaxStackSize(), 64));
                int space = max - (destination.isEmpty() ? 0 : destination.getCount());
                int toMove = Math.min(requested, space);
                if (toMove <= 0) {
                    throw new IllegalStateException("Target slot is full");
                }
                if (destination.isEmpty()) {
                    PlayerInventoryAccess.set(inventory, toSlot, PlayerInventoryAccess.withCount(source, toMove));
                } else {
                    destination.grow(toMove);
                }
                ItemStack remaining = PlayerInventoryAccess.withCount(source, source.getCount() - toMove);
                PlayerInventoryAccess.set(inventory, fromSlot, remaining);
                moved = toMove;
            } else {
                if (count > 0 && requested != source.getCount()) {
                    throw new IllegalArgumentException("Cannot partial-swap different items");
                }
                if (!PlayerInventoryAccess.canAccept(toSlot, source)
                        || !PlayerInventoryAccess.canAccept(fromSlot, destination)) {
                    throw new IllegalArgumentException("Slot does not accept the swapped item");
                }
                PlayerInventoryAccess.set(inventory, fromSlot, destination.copy());
                PlayerInventoryAccess.set(inventory, toSlot, source.copy());
                moved = source.getCount();
            }
            player.inventoryMenu.broadcastChanges();
            JsonObject out = new JsonObject();
            out.addProperty("fromSlot", fromSlot);
            out.addProperty("toSlot", toSlot);
            out.addProperty("moved", moved);
            JsonObject fromItem = PlayerInventoryAccess.summary(PlayerInventoryAccess.get(inventory, fromSlot));
            JsonObject toItem = PlayerInventoryAccess.summary(PlayerInventoryAccess.get(inventory, toSlot));
            if (fromItem != null) {
                out.add("fromItem", fromItem);
            }
            if (toItem != null) {
                out.add("toItem", toItem);
            }
            return out;
        }, 30);
    }

    private static final int CRAFTING_TABLE_RADIUS = 4;
    private static final int PLAYER_MAIN_END = 35;
    private static final int PLAYER_OFFHAND_SLOT = 40;

    @Override
    public JsonObject craft(String recipeId, String item, int count, BlockPos tablePos) throws Exception {
        if (count < 1 || count > 64) {
            throw new IllegalArgumentException("count must be between 1 and 64");
        }
        String normalizedRecipeId = recipeId == null ? "" : recipeId.trim();
        String normalizedItem = item == null ? "" : item.trim();
        if (normalizedRecipeId.isEmpty() && normalizedItem.isEmpty()) {
            throw new IllegalArgumentException("item or recipeId is required");
        }
        return IntegratedServerBridge.callServer(server -> {
            ServerActionSupport.Context ctx = ServerActionSupport.requireContext(server);
            ServerPlayer player = ctx.player();
            ServerLevel level = ctx.level();
            RecipeManager manager = level.getRecipeManager();
            List<CraftingCandidate> candidates = findCraftingCandidates(manager, normalizedRecipeId,
                    normalizedItem, level);
            if (candidates.isEmpty()) {
                throw new IllegalArgumentException("No crafting recipe found for "
                        + (normalizedRecipeId.isEmpty() ? normalizedItem : normalizedRecipeId));
            }
            List<ItemStack> original = new ArrayList<>(41);
            for (int slot = 0; slot <= 40; slot++) {
                original.add(PlayerInventoryAccess.get(player.getInventory(), slot).copy());
            }
            List<String> errors = new ArrayList<>();
            for (CraftingCandidate candidate : candidates) {
                CraftingRecipe recipe = candidate.recipe();
                ItemStack perCraft = recipe.getResultItem(level.registryAccess());
                if (perCraft == null || perCraft.isEmpty()) {
                    continue;
                }
                boolean requiresTable = !recipe.canCraftInDimensions(2, 2);
                BlockPos usedTable = null;
                try {
                    if (requiresTable) {
                        usedTable = resolveCraftingTable(player, level, tablePos);
                    }
                    int crafts = CraftingRules.requiredCrafts(count, perCraft.getCount());
                    List<ItemStack> trial = copyStacks(original);
                    int produced = 0;
                    for (int i = 0; i < crafts; i++) {
                        CraftOnceResult result = craftOnce(recipe, trial, level);
                        produced += result.output().getCount();
                    }
                    for (int slot = 0; slot <= 40; slot++) {
                        PlayerInventoryAccess.set(player.getInventory(), slot, trial.get(slot));
                    }
                    player.inventoryMenu.broadcastChanges();
                    return craftResult(recipe, perCraft, count, crafts, produced, requiresTable, usedTable);
                } catch (RuntimeException e) {
                    String message = e.getMessage() == null || e.getMessage().isBlank()
                            ? e.getClass().getSimpleName() : e.getMessage();
                    String recipeName = recipe.getId() == null ? "unknown" : recipe.getId().toString();
                    String combined = recipeName + ": " + message;
                    if (!errors.contains(combined)) {
                        errors.add(combined);
                    }
                }
            }
            String detail = errors.isEmpty() ? "No matching recipe could be crafted"
                    : String.join("; ", errors.subList(0, Math.min(3, errors.size())));
            throw new IllegalStateException("Could not craft "
                    + (normalizedRecipeId.isEmpty() ? normalizedItem : normalizedRecipeId) + ": " + detail);
        }, 30);
    }

    private record CraftingCandidate(CraftingRecipe recipe, String recipeId, String outputId,
                                      String outputName) {
        int rank(String requestedRecipeId, String requestedItem) {
            if (!requestedRecipeId.isEmpty()) {
                return recipeId.equalsIgnoreCase(requestedRecipeId) ? 2 : 0;
            }
            String needle = requestedItem.toLowerCase(Locale.ROOT);
            if (outputId.equalsIgnoreCase(needle) || recipeId.equalsIgnoreCase(needle)) {
                return 2;
            }
            String path = outputId.contains(":")
                    ? outputId.substring(outputId.indexOf(':') + 1) : outputId;
            if (path.equalsIgnoreCase(needle)) {
                return 2;
            }
            String name = outputName.toLowerCase(Locale.ROOT);
            return name.equals(needle) || name.contains(needle) ? 1 : 0;
        }
    }

    private static List<CraftingCandidate> findCraftingCandidates(RecipeManager manager, String recipeId,
                                                                  String item, ServerLevel level) {
        List<CraftingCandidate> candidates = new ArrayList<>();
        for (Recipe<?> raw : manager.getRecipes()) {
            if (!(raw instanceof CraftingRecipe recipe) || raw.isSpecial()) {
                continue;
            }
            try {
                ItemStack result = recipe.getResultItem(level.registryAccess());
                if (result == null || result.isEmpty()) {
                    continue;
                }
                ResourceLocation id = recipe.getId();
                String recipeName = id == null ? "unknown" : id.toString();
                ResourceLocation outputLocation = BuiltInRegistries.ITEM.getKey(result.getItem());
                String outputId = outputLocation == null ? "unknown" : outputLocation.toString();
                String outputName = result.getHoverName().getString();
                if (!recipeId.isEmpty()) {
                    if (!recipeName.equalsIgnoreCase(recipeId)) {
                        continue;
                    }
                } else if (!CraftingRules.matchesOutput(item, recipeName, outputId, outputName)) {
                    continue;
                }
                candidates.add(new CraftingCandidate(recipe, recipeName, outputId, outputName));
            } catch (RuntimeException ignored) {
            }
        }
        candidates.sort((a, b) -> {
            int rank = Integer.compare(b.rank(recipeId, item), a.rank(recipeId, item));
            return rank != 0 ? rank : a.recipeId().compareTo(b.recipeId());
        });
        return candidates;
    }

    private record CraftOnceResult(ItemStack output) {
    }

    private static CraftOnceResult craftOnce(CraftingRecipe recipe, List<ItemStack> simulated,
                                             ServerLevel level) {
        NonNullList<Ingredient> ingredients = recipe.getIngredients();
        int gridWidth;
        int gridHeight;
        Ingredient[] cells;
        if (recipe instanceof IShapedRecipe<?> shaped) {
            gridWidth = shaped.getRecipeWidth();
            gridHeight = shaped.getRecipeHeight();
            if (gridWidth <= 0 || gridHeight <= 0 || gridWidth > 3 || gridHeight > 3
                    || ingredients.size() < gridWidth * gridHeight) {
                throw new IllegalStateException("Unsupported shaped recipe dimensions");
            }
            cells = new Ingredient[gridWidth * gridHeight];
            for (int i = 0; i < cells.length; i++) {
                Ingredient ingredient = ingredients.get(i);
                cells[i] = ingredient == null ? Ingredient.EMPTY : ingredient;
            }
        } else {
            gridWidth = 3;
            gridHeight = 3;
            cells = new Ingredient[9];
            Arrays.fill(cells, Ingredient.EMPTY);
            int cursor = 0;
            for (Ingredient ingredient : ingredients) {
                if (ingredient == null || ingredient.isEmpty()) {
                    continue;
                }
                if (cursor >= cells.length) {
                    throw new IllegalStateException("Recipe has too many ingredients for a 3x3 grid");
                }
                cells[cursor++] = ingredient;
            }
            if (cursor == 0) {
                throw new IllegalStateException("Recipe has no ingredients to simulate");
            }
        }
        int[] sourceSlots = new int[cells.length];
        Arrays.fill(sourceSlots, -1);
        int[] availableCounts = new int[41];
        for (int slot = 0; slot <= 40; slot++) {
            availableCounts[slot] = simulated.get(slot).getCount();
        }
        for (int cell = 0; cell < cells.length; cell++) {
            Ingredient ingredient = cells[cell];
            if (ingredient == null || ingredient.isEmpty()) {
                continue;
            }
            int chosen = -1;
            for (int slot = 0; slot <= PLAYER_MAIN_END; slot++) {
                if (availableCounts[slot] > 0 && ingredient.test(simulated.get(slot))) {
                    chosen = slot;
                    break;
                }
            }
            if (chosen < 0 && availableCounts[PLAYER_OFFHAND_SLOT] > 0
                    && ingredient.test(simulated.get(PLAYER_OFFHAND_SLOT))) {
                chosen = PLAYER_OFFHAND_SLOT;
            }
            if (chosen < 0) {
                throw new IllegalStateException("Missing ingredient: " + ingredientLabel(ingredient));
            }
            sourceSlots[cell] = chosen;
            availableCounts[chosen]--;
        }
        CraftingGrid grid = new CraftingGrid(gridWidth, gridHeight);
        for (int cell = 0; cell < cells.length; cell++) {
            Ingredient ingredient = cells[cell];
            if (ingredient == null || ingredient.isEmpty() || sourceSlots[cell] < 0) {
                continue;
            }
            ItemStack part = simulated.get(sourceSlots[cell]).copy();
            part.setCount(1);
            grid.setItem(cell, part);
        }
        if (!recipe.matches(grid, level)) {
            throw new IllegalStateException("Recipe layout did not match the available items");
        }
        ItemStack output = recipe.assemble(grid, level.registryAccess());
        if (output == null || output.isEmpty()) {
            throw new IllegalStateException("Recipe produced no output");
        }
        NonNullList<ItemStack> remainders = recipe.getRemainingItems(grid);
        int[] uses = new int[41];
        for (int slot : sourceSlots) {
            if (slot >= 0) {
                uses[slot]++;
            }
        }
        for (int slot = 0; slot <= 40; slot++) {
            if (uses[slot] <= 0) {
                continue;
            }
            ItemStack stack = simulated.get(slot);
            int remainingCount = stack.getCount() - uses[slot];
            if (remainingCount <= 0) {
                simulated.set(slot, ItemStack.EMPTY);
            } else {
                stack.setCount(remainingCount);
            }
        }
        for (int cell = 0; cell < sourceSlots.length; cell++) {
            ItemStack remainder = cell < remainders.size() ? remainders.get(cell) : ItemStack.EMPTY;
            if (remainder == null || remainder.isEmpty()) {
                continue;
            }
            int preferred = sourceSlots[cell] >= 0 && sourceSlots[cell] <= PLAYER_MAIN_END
                    ? sourceSlots[cell] : -1;
            ItemStack leftover = addToSimulated(simulated, remainder.copy(), preferred);
            if (!leftover.isEmpty()) {
                throw new IllegalStateException("Not enough inventory space for crafting remainder");
            }
        }
        ItemStack outputCopy = output.copy();
        ItemStack remainingOutput = addToSimulated(simulated, outputCopy, -1);
        if (!remainingOutput.isEmpty()) {
            throw new IllegalStateException("Not enough inventory space for crafting output");
        }
        return new CraftOnceResult(output);
    }

    private static BlockPos resolveCraftingTable(ServerPlayer player, ServerLevel level, BlockPos requested) {
        BlockPos playerBlock = player.blockPosition();
        if (requested != null) {
            if (!CraftingRules.withinRadius(playerBlock, requested, CRAFTING_TABLE_RADIUS)) {
                throw new IllegalStateException("Crafting table at ("
                        + requested.getX() + "," + requested.getY() + "," + requested.getZ()
                        + ") is farther than 4 blocks");
            }
            if (!level.getBlockState(requested).is(Blocks.CRAFTING_TABLE)) {
                throw new IllegalStateException("Block at ("
                        + requested.getX() + "," + requested.getY() + "," + requested.getZ()
                        + ") is not a crafting table");
            }
            return requested;
        }
        BlockPos best = null;
        double bestDistance = Double.MAX_VALUE;
        for (BlockPos pos : BlockPos.betweenClosed(
                playerBlock.offset(-CRAFTING_TABLE_RADIUS, -CRAFTING_TABLE_RADIUS, -CRAFTING_TABLE_RADIUS),
                playerBlock.offset(CRAFTING_TABLE_RADIUS, CRAFTING_TABLE_RADIUS, CRAFTING_TABLE_RADIUS))) {
            if (!CraftingRules.withinRadius(playerBlock, pos, CRAFTING_TABLE_RADIUS)) {
                continue;
            }
            if (!level.getBlockState(pos).is(Blocks.CRAFTING_TABLE)) {
                continue;
            }
            double distance = pos.distSqr(playerBlock);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = pos.immutable();
            }
        }
        if (best == null) {
            throw new IllegalStateException("3x3 crafting requires a crafting table within 4 blocks");
        }
        return best;
    }

    private static List<ItemStack> copyStacks(List<ItemStack> source) {
        List<ItemStack> copies = new ArrayList<>(source.size());
        for (ItemStack stack : source) {
            copies.add(stack.copy());
        }
        return copies;
    }

    private static ItemStack addToSimulated(List<ItemStack> simulated, ItemStack stack, int preferredSlot) {
        if (stack == null || stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        ItemStack remaining = stack.copy();
        if (preferredSlot >= 0 && preferredSlot <= PLAYER_MAIN_END
                && simulated.get(preferredSlot).isEmpty()) {
            simulated.set(preferredSlot, remaining.copy());
            return ItemStack.EMPTY;
        }
        int maxStack = Math.max(1, Math.min(remaining.getMaxStackSize(), 64));
        for (int slot = 0; slot <= PLAYER_MAIN_END && !remaining.isEmpty(); slot++) {
            ItemStack target = simulated.get(slot);
            if (target.isEmpty() || !ItemStack.isSameItemSameTags(target, remaining)) {
                continue;
            }
            int limit = Math.max(1, Math.min(maxStack, target.getMaxStackSize()));
            int space = limit - target.getCount();
            if (space <= 0) {
                continue;
            }
            int moved = Math.min(space, remaining.getCount());
            target.grow(moved);
            remaining.shrink(moved);
        }
        for (int slot = 0; slot <= PLAYER_MAIN_END && !remaining.isEmpty(); slot++) {
            if (!simulated.get(slot).isEmpty()) {
                continue;
            }
            int moved = Math.min(maxStack, remaining.getCount());
            ItemStack part = remaining.copy();
            part.setCount(moved);
            simulated.set(slot, part);
            remaining.shrink(moved);
        }
        return remaining;
    }

    private static String ingredientLabel(Ingredient ingredient) {
        try {
            for (ItemStack stack : ingredient.getItems()) {
                if (stack != null && !stack.isEmpty()) {
                    ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
                    return (stack.getHoverName().getString() + " (" + (id == null ? "unknown" : id) + ")");
                }
            }
        } catch (RuntimeException ignored) {
        }
        return "unknown ingredient";
    }

    private static JsonObject craftResult(CraftingRecipe recipe, ItemStack perCraft, int requested,
                                          int crafts, int produced, boolean usedTable, BlockPos tablePos) {
        JsonObject out = new JsonObject();
        ResourceLocation recipeId = recipe.getId();
        out.addProperty("recipeId", recipeId == null ? "unknown" : recipeId.toString());
        JsonObject item = new JsonObject();
        ResourceLocation outputId = BuiltInRegistries.ITEM.getKey(perCraft.getItem());
        item.addProperty("id", outputId == null ? "unknown" : outputId.toString());
        item.addProperty("name", perCraft.getHoverName().getString());
        item.addProperty("count", produced);
        out.add("item", item);
        out.addProperty("requested", requested);
        out.addProperty("outputPerCraft", perCraft.getCount());
        out.addProperty("crafted", crafts);
        out.addProperty("produced", produced);
        out.addProperty("station", usedTable ? "crafting_table" : "inventory");
        if (tablePos != null) {
            JsonObject pos = new JsonObject();
            pos.addProperty("x", tablePos.getX());
            pos.addProperty("y", tablePos.getY());
            pos.addProperty("z", tablePos.getZ());
            out.add("tablePos", pos);
        }
        return out;
    }

    private static final class CraftingGrid implements CraftingContainer {
        private final NonNullList<ItemStack> items;
        private final int width;
        private final int height;

        CraftingGrid(int width, int height) {
            this.width = width;
            this.height = height;
            this.items = NonNullList.withSize(width * height, ItemStack.EMPTY);
        }

        @Override
        public int getWidth() {
            return width;
        }

        @Override
        public int getHeight() {
            return height;
        }

        @Override
        public List<ItemStack> getItems() {
            return List.copyOf(items);
        }

        @Override
        public int getContainerSize() {
            return items.size();
        }

        @Override
        public boolean isEmpty() {
            for (ItemStack stack : items) {
                if (stack != null && !stack.isEmpty()) {
                    return false;
                }
            }
            return true;
        }

        @Override
        public ItemStack getItem(int slot) {
            if (slot < 0 || slot >= items.size()) {
                return ItemStack.EMPTY;
            }
            return items.get(slot);
        }

        @Override
        public ItemStack removeItem(int slot, int count) {
            ItemStack removed = ContainerHelper.removeItem(items, slot, count);
            if (!removed.isEmpty()) {
                setChanged();
            }
            return removed;
        }

        @Override
        public ItemStack removeItemNoUpdate(int slot) {
            return ContainerHelper.takeItem(items, slot);
        }

        @Override
        public void setItem(int slot, ItemStack stack) {
            if (slot >= 0 && slot < items.size()) {
                items.set(slot, stack == null ? ItemStack.EMPTY : stack);
            }
        }

        @Override
        public void setChanged() {
        }

        @Override
        public boolean stillValid(Player player) {
            return true;
        }

        @Override
        public void clearContent() {
            for (int i = 0; i < items.size(); i++) {
                items.set(i, ItemStack.EMPTY);
            }
        }

        @Override
        public void fillStackedContents(net.minecraft.world.entity.player.StackedContents contents) {
            for (ItemStack stack : items) {
                if (stack != null && !stack.isEmpty()) {
                    contents.accountSimpleStack(stack);
                }
            }
        }
    }
}
