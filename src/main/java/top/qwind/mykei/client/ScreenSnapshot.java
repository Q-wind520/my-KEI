package top.qwind.mykei.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

public final class ScreenSnapshot {
    public static final int MAX_SLOTS = 120;
    public static final int MAX_WIDGETS = 120;
    public static final int MAX_TEXT = 4000;
    private static final int MAX_MESSAGE = 120;

    private String screen = "none";
    private String title = "";
    private String kind = "screen";
    private final JsonArray slots = new JsonArray();
    private final JsonArray widgets = new JsonArray();
    private boolean truncated;

    public void setHeader(String screenClass, String title, String kind) {
        this.screen = screenClass == null ? "unknown" : screenClass;
        this.title = title == null ? "" : title;
        this.kind = kind == null ? "screen" : kind;
    }

    public void addSlot(int index, int x, int y, boolean containerSlot, boolean active,
                        String itemId, String itemName, int count) {
        if (slots.size() >= MAX_SLOTS) {
            truncated = true;
            return;
        }
        JsonObject slot = new JsonObject();
        slot.addProperty("slot", index);
        slot.addProperty("x", x);
        slot.addProperty("y", y);
        slot.addProperty("container", containerSlot);
        slot.addProperty("active", active);
        if (itemId != null && count > 0) {
            JsonObject item = new JsonObject();
            item.addProperty("id", itemId);
            item.addProperty("name", itemName == null ? itemId : itemName);
            item.addProperty("count", count);
            slot.add("item", item);
        }
        slots.add(slot);
    }

    public void addWidget(String type, int x, int y, int w, int h, String message, boolean active, boolean visible) {
        if (widgets.size() >= MAX_WIDGETS) {
            truncated = true;
            return;
        }
        JsonObject widget = new JsonObject();
        widget.addProperty("type", type == null ? "Widget" : type);
        widget.addProperty("x", x);
        widget.addProperty("y", y);
        widget.addProperty("width", w);
        widget.addProperty("height", h);
        String text = message == null ? "" : message;
        if (text.length() > MAX_MESSAGE) {
            text = text.substring(0, MAX_MESSAGE) + "...";
            truncated = true;
        }
        widget.addProperty("message", text);
        widget.addProperty("active", active);
        widget.addProperty("visible", visible);
        widgets.add(widget);
    }

    public JsonObject toJson() {
        JsonObject out = build();
        boolean trimmed = truncated;
        while (out.toString().length() > MAX_TEXT && (slots.size() > 0 || widgets.size() > 0)) {
            if (slots.size() >= widgets.size() && slots.size() > 0) {
                slots.remove(slots.size() - 1);
            } else {
                widgets.remove(widgets.size() - 1);
            }
            trimmed = true;
            out = build();
        }
        if (out.toString().length() > MAX_TEXT) {
            if (title.length() > 200) {
                title = title.substring(0, 200) + "...";
                trimmed = true;
            }
            out = build();
        }
        if (trimmed || truncated) {
            out.addProperty("truncated", true);
        }
        return out;
    }

    private JsonObject build() {
        JsonObject out = new JsonObject();
        out.addProperty("readable", true);
        out.addProperty("screen", screen);
        out.addProperty("title", title);
        out.addProperty("kind", kind);
        if (slots.size() > 0) {
            out.add("slots", slots);
        }
        if (widgets.size() > 0) {
            out.add("widgets", widgets);
        }
        return out;
    }
}
