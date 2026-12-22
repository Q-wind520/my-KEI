package top.qwind.mykei.action;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;

public final class BlockBreakGuard {
    private static final Map<BlockPos, Long> DENIED = new ConcurrentHashMap<>();

    private BlockBreakGuard() {
    }

    public static void recordDenied(BlockPos pos) {
        if (pos != null) {
            DENIED.put(pos.immutable(), System.nanoTime());
        }
    }

    public static void clear(BlockPos pos) {
        if (pos != null) {
            DENIED.remove(pos);
        }
    }

    public static boolean consumeDenied(BlockPos pos) {
        return pos != null && DENIED.remove(pos) != null;
    }

    public static boolean wasDeniedRecently(BlockPos pos, long windowNanos) {
        if (pos == null || windowNanos < 0) {
            return false;
        }
        Long when = DENIED.get(pos);
        if (when == null) {
            return false;
        }
        if (System.nanoTime() - when <= windowNanos) {
            return true;
        }
        DENIED.remove(pos, when);
        return false;
    }

    public static void clear() {
        DENIED.clear();
    }
}
