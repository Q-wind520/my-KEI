package top.qwind.mykei.action;

import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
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
}
