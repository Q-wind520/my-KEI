package top.qwind.mykei.client;

import com.google.gson.JsonObject;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public final class ScreenInspector {
    private ScreenInspector() {
    }

    public static JsonObject inspect(Screen screen) {
        if (screen == null) {
            JsonObject out = new JsonObject();
            out.addProperty("readable", true);
            out.addProperty("screen", "none");
            return out;
        }
        if (screen instanceof KeiScreen || screen instanceof KeiSettingsScreen) {
            JsonObject out = new JsonObject();
            out.addProperty("readable", false);
            out.addProperty("reason", "own_ui");
            out.addProperty("screen", "KEI OS");
            return out;
        }
        ScreenSnapshot snapshot = new ScreenSnapshot();
        String title = "";
        try {
            Component component = screen.getTitle();
            title = component == null ? "" : component.getString();
        } catch (RuntimeException ignored) {
        }
        if (screen instanceof AbstractContainerScreen<?> containerScreen) {
            snapshot.setHeader(screen.getClass().getSimpleName(), title, "container");
            int left = containerScreen.getGuiLeft();
            int top = containerScreen.getGuiTop();
            for (Slot slot : containerScreen.getMenu().slots) {
                if (slot == null) {
                    continue;
                }
                ItemStack stack = slot.getItem();
                String itemId = null;
                String itemName = null;
                int count = 0;
                if (stack != null && !stack.isEmpty()) {
                    ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
                    itemId = id == null ? "unknown" : id.toString();
                    itemName = stack.getHoverName().getString();
                    count = stack.getCount();
                }
                snapshot.addSlot(slot.index, left + slot.x, top + slot.y,
                        !(slot.container instanceof Inventory), slot.isActive(), itemId, itemName, count);
            }
        } else {
            snapshot.setHeader(screen.getClass().getSimpleName(), title, "screen");
        }
        try {
            for (var child : screen.children()) {
                if (child instanceof AbstractWidget widget) {
                    Component message = null;
                    try {
                        message = widget.getMessage();
                    } catch (RuntimeException ignored) {
                    }
                    snapshot.addWidget(widget.getClass().getSimpleName(), widget.getX(), widget.getY(),
                            widget.getWidth(), widget.getHeight(), message == null ? "" : message.getString(),
                            widget.isActive(), widget.visible);
                }
            }
        } catch (RuntimeException ignored) {
        }
        return snapshot.toJson();
    }
}
