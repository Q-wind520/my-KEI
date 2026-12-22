package top.qwind.mykei.action;

import com.google.gson.JsonObject;
import net.minecraft.core.BlockPos;

public interface ContainerActions {
    JsonObject read(BlockPos pos) throws Exception;

    JsonObject take(BlockPos pos, int containerSlot, int playerSlot, int count) throws Exception;

    JsonObject put(BlockPos pos, int playerSlot, int containerSlot, int count) throws Exception;

    default JsonObject takeAll(BlockPos pos) throws Exception {
        throw new UnsupportedOperationException("Bulk take is not supported by this action backend");
    }

    default JsonObject putAll(BlockPos pos, String itemId) throws Exception {
        throw new UnsupportedOperationException("Bulk put is not supported by this action backend");
    }
}
