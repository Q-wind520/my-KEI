package top.qwind.mykei.action;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import org.lwjgl.glfw.GLFW;

public final class KeyNames {
    private static final Map<String, Integer> NAMED = new HashMap<>();

    static {
        NAMED.put("escape", GLFW.GLFW_KEY_ESCAPE);
        NAMED.put("esc", GLFW.GLFW_KEY_ESCAPE);
        NAMED.put("enter", GLFW.GLFW_KEY_ENTER);
        NAMED.put("return", GLFW.GLFW_KEY_ENTER);
        NAMED.put("tab", GLFW.GLFW_KEY_TAB);
        NAMED.put("space", GLFW.GLFW_KEY_SPACE);
        NAMED.put("backspace", GLFW.GLFW_KEY_BACKSPACE);
        NAMED.put("delete", GLFW.GLFW_KEY_DELETE);
        NAMED.put("shift", GLFW.GLFW_KEY_LEFT_SHIFT);
        NAMED.put("ctrl", GLFW.GLFW_KEY_LEFT_CONTROL);
        NAMED.put("control", GLFW.GLFW_KEY_LEFT_CONTROL);
        NAMED.put("alt", GLFW.GLFW_KEY_LEFT_ALT);
        NAMED.put("up", GLFW.GLFW_KEY_UP);
        NAMED.put("down", GLFW.GLFW_KEY_DOWN);
        NAMED.put("left", GLFW.GLFW_KEY_LEFT);
        NAMED.put("right", GLFW.GLFW_KEY_RIGHT);
        NAMED.put("pageup", GLFW.GLFW_KEY_PAGE_UP);
        NAMED.put("pagedown", GLFW.GLFW_KEY_PAGE_DOWN);
        NAMED.put("home", GLFW.GLFW_KEY_HOME);
        NAMED.put("end", GLFW.GLFW_KEY_END);
        NAMED.put("insert", GLFW.GLFW_KEY_INSERT);
        NAMED.put("f1", GLFW.GLFW_KEY_F1);
        NAMED.put("f2", GLFW.GLFW_KEY_F2);
        NAMED.put("f3", GLFW.GLFW_KEY_F3);
        NAMED.put("f4", GLFW.GLFW_KEY_F4);
        NAMED.put("f5", GLFW.GLFW_KEY_F5);
        NAMED.put("f6", GLFW.GLFW_KEY_F6);
        NAMED.put("f7", GLFW.GLFW_KEY_F7);
        NAMED.put("f8", GLFW.GLFW_KEY_F8);
        NAMED.put("f9", GLFW.GLFW_KEY_F9);
        NAMED.put("f10", GLFW.GLFW_KEY_F10);
        NAMED.put("f11", GLFW.GLFW_KEY_F11);
        NAMED.put("f12", GLFW.GLFW_KEY_F12);
    }

    private KeyNames() {
    }

    public static int resolve(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Key name must not be empty");
        }
        String key = name.trim().toLowerCase(Locale.ROOT);
        if (key.startsWith("key.keyboard.")) {
            key = key.substring("key.keyboard.".length());
        }
        Integer named = NAMED.get(key);
        if (named != null) {
            return named;
        }
        if (key.matches("[a-z0-9]")) {
            return Character.toUpperCase(key.charAt(0));
        }
        if (key.matches("-?\\d+")) {
            try {
                return Integer.parseInt(key);
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("Invalid key code: " + name);
            }
        }
        throw new IllegalArgumentException("Unknown key name: " + name);
    }
}
