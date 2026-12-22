package top.qwind.mykei.action;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;

public final class ActionEventGuard {
    private static final Map<String, Long> DENIED = new ConcurrentHashMap<>();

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
            DENIED.put(action + "|" + target, System.nanoTime());
        }
    }

    public static boolean wasDeniedRecently(String action, String target, long windowNanos) {
        if (action == null || target == null || windowNanos < 0) {
            return false;
        }
        String key = action + "|" + target;
        Long when = DENIED.get(key);
        if (when == null) {
            return false;
        }
        if (System.nanoTime() - when <= windowNanos) {
            return true;
        }
        DENIED.remove(key, when);
        return false;
    }

    public static void clear() {
        DENIED.clear();
    }
}
