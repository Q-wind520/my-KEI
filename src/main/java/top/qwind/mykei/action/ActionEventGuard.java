package top.qwind.mykei.action;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;

public final class ActionEventGuard {
    private static final Map<String, Boolean> DENIED = new ConcurrentHashMap<>();

    private ActionEventGuard() {
    }

    public static String blockKey(BlockPos pos) {
        return pos == null ? "" : pos.getX() + "," + pos.getY() + "," + pos.getZ();
    }

    public static String entityKey(int entityId) {
        return Integer.toString(entityId);
    }

    public static void recordDenied(String action, String target) {
        if (action != null && target != null) {
            DENIED.put(action + "|" + target, Boolean.TRUE);
        }
    }

    public static void clear(String action, String target) {
        if (action != null && target != null) {
            DENIED.remove(action + "|" + target);
        }
    }

    /**
     * Returns and removes a denial recorded during the current synchronous server action.
     * Callers must clear the key immediately before invoking the action.
     */
    public static boolean consumeDenied(String action, String target) {
        if (action == null || target == null) {
            return false;
        }
        return DENIED.remove(action + "|" + target) != null;
    }

    public static boolean wasDeniedRecently(String action, String target, long windowNanos) {
        return consumeDenied(action, target);
    }

    public static void clear() {
        DENIED.clear();
    }
}
