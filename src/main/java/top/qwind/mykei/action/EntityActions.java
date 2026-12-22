package top.qwind.mykei.action;

import com.google.gson.JsonObject;
import net.minecraft.world.InteractionHand;

public interface EntityActions {
    JsonObject interact(int entityId, InteractionHand hand) throws Exception;

    JsonObject attack(int entityId, InteractionHand hand) throws Exception;
}
