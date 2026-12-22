package top.qwind.mykei.action;

import com.google.gson.JsonObject;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;

public interface PlayerActions {
    JsonObject moveTo(BlockPos feetPos, int maxDistance, BooleanSupplier cancelled) throws Exception;

    JsonObject lookAt(Double x, Double y, Double z, BlockPos blockPos, Integer entityId) throws Exception;

    JsonObject rotate(Float yaw, Float pitch) throws Exception;
}
