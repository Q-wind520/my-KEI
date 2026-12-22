package top.qwind.mykei.action;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;

public interface BlockActions {
    record BlockUseTarget(BlockPos pos, Direction face, InteractionHand hand) {
    }

    JsonObject use(BlockPos pos, Direction faceOrNull, InteractionHand hand) throws Exception;

    default JsonObject useMany(List<BlockUseTarget> targets, BooleanSupplier cancelled) throws Exception {
        JsonArray results = new JsonArray();
        int succeeded = 0;
        int failed = 0;
        for (BlockUseTarget target : targets) {
            if (cancelled != null && cancelled.getAsBoolean()) {
                break;
            }
            try {
                JsonObject result = use(target.pos(), target.face(), target.hand());
                JsonObject item = result == null ? new JsonObject() : result;
                item.addProperty("ok", true);
                results.add(item);
                succeeded++;
            } catch (Exception e) {
                JsonObject error = new JsonObject();
                error.add("pos", posJson(target.pos()));
                error.addProperty("ok", false);
                error.addProperty("error", e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
                results.add(error);
                failed++;
            }
        }
        JsonObject out = new JsonObject();
        out.addProperty("attempted", results.size());
        out.addProperty("succeeded", succeeded);
        out.addProperty("failed", failed);
        out.add("results", results);
        return out;
    }

    static JsonObject posJson(BlockPos pos) {
        JsonObject p = new JsonObject();
        p.addProperty("x", pos.getX());
        p.addProperty("y", pos.getY());
        p.addProperty("z", pos.getZ());
        return p;
    }

    JsonObject mine(BlockPos pos, BooleanSupplier cancelled) throws Exception;

    JsonObject useItem(InteractionHand hand, int holdTicks, BooleanSupplier cancelled) throws Exception;
}
