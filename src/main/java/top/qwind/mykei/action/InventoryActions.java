package top.qwind.mykei.action;

import com.google.gson.JsonObject;
import net.minecraft.core.BlockPos;

public interface InventoryActions {
    JsonObject select(int slot) throws Exception;

    JsonObject move(int fromSlot, int toSlot, int count) throws Exception;

    default JsonObject craft(String recipeId, String item, int count, BlockPos tablePos) throws Exception {
        throw new UnsupportedOperationException("Crafting is not supported by this action backend");
    }
}
