package top.qwind.mykei.action;

import com.google.gson.JsonObject;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;

public interface BlockActions {
    JsonObject use(BlockPos pos, Direction faceOrNull, InteractionHand hand) throws Exception;

    JsonObject mine(BlockPos pos, BooleanSupplier cancelled) throws Exception;

    JsonObject useItem(InteractionHand hand, int holdTicks, BooleanSupplier cancelled) throws Exception;
}
