package top.qwind.mykei.action;

import com.google.gson.JsonObject;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

public final class ServerEntityActions implements EntityActions {
    @Override
    public JsonObject interact(int entityId, InteractionHand hand) throws Exception {
        InteractionHand effectiveHand = hand == null ? InteractionHand.MAIN_HAND : hand;
        return IntegratedServerBridge.callServer(server -> {
            ServerActionSupport.Context ctx = ServerActionSupport.requireContext(server);
            Entity target = requireTarget(ctx, entityId);
            ServerActionSupport.requireEntityReachAndSight(ctx, target);
            InteractionResult result = ctx.player().interactOn(target, effectiveHand);
            if (ActionEventGuard.wasDeniedRecently("entity.interact", ActionEventGuard.entityKey(entityId),
                    java.util.concurrent.TimeUnit.SECONDS.toNanos(5))) {
                throw new IllegalStateException("Entity interaction was blocked");
            }
            if (result != null && result.consumesAction()) {
                ctx.player().swing(effectiveHand);
            }
            JsonObject out = new JsonObject();
            out.addProperty("entityId", entityId);
            out.addProperty("type", typeId(target));
            out.addProperty("name", target.getName().getString());
            out.addProperty("result", result == null ? "PASS" : result.name());
            out.addProperty("consumed", result != null && result.consumesAction());
            return out;
        }, 30);
    }

    @Override
    public JsonObject attack(int entityId, InteractionHand hand) throws Exception {
        InteractionHand effectiveHand = hand == null ? InteractionHand.MAIN_HAND : hand;
        return IntegratedServerBridge.callServer(server -> {
            ServerActionSupport.Context ctx = ServerActionSupport.requireContext(server);
            Entity target = requireTarget(ctx, entityId);
            ServerActionSupport.requireEntityReachAndSight(ctx, target);
            if (ctx.player().getAttackStrengthScale(0.5f) < 0.9f) {
                throw new IllegalStateException("Attack cooldown not ready");
            }
            float healthBefore = target instanceof LivingEntity living ? living.getHealth() : 0.0f;
            String name = target.getName().getString();
            String type = typeId(target);
            ctx.player().attack(target);
            if (ActionEventGuard.wasDeniedRecently("entity.attack", ActionEventGuard.entityKey(entityId),
                    java.util.concurrent.TimeUnit.SECONDS.toNanos(5))) {
                throw new IllegalStateException("Entity attack was blocked");
            }
            ctx.player().swing(effectiveHand);
            ctx.player().resetAttackStrengthTicker();
            JsonObject out = new JsonObject();
            out.addProperty("entityId", entityId);
            out.addProperty("type", type);
            out.addProperty("name", name);
            out.addProperty("healthBefore", healthBefore);
            out.addProperty("healthAfter", target instanceof LivingEntity living ? living.getHealth() : 0.0f);
            out.addProperty("result", "attacked");
            return out;
        }, 30);
    }

    private static Entity requireTarget(ServerActionSupport.Context ctx, int entityId) {
        Entity target = ctx.level().getEntity(entityId);
        if (target == null) {
            throw new IllegalArgumentException("Entity not found");
        }
        if (target == ctx.player()) {
            throw new IllegalArgumentException("Cannot target self");
        }
        return target;
    }

    private static String typeId(Entity entity) {
        ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
        return id == null ? "unknown" : id.toString();
    }
}
