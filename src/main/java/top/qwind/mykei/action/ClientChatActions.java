package top.qwind.mykei.action;

import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import top.qwind.mykei.util.KeiThreads;

public final class ClientChatActions implements ChatActions {
    @Override
    public JsonObject send(String message) throws Exception {
        return KeiThreads.callClient(() -> {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft == null || minecraft.player == null || minecraft.player.connection == null) {
                throw new IllegalStateException("Player is not connected");
            }
            minecraft.player.connection.sendChat(message);
            JsonObject out = new JsonObject();
            out.addProperty("sent", true);
            out.addProperty("message", message);
            return out;
        });
    }
}
