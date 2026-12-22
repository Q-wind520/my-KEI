package top.qwind.mykei.tool.game;

import com.google.gson.JsonObject;
import com.mojang.brigadier.ParseResults;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import top.qwind.mykei.action.IntegratedServerBridge;

public final class CommandService implements CommandExecutor {
    private static final int MAX_OUTPUT = 4000;

    @Override
    public JsonObject run(String command) throws Exception {
        return IntegratedServerBridge.callServer(server -> execute(server, command), 30);
    }

    @Override
    public JsonObject runAll(java.util.List<String> commands) throws Exception {
        return IntegratedServerBridge.callServer(server -> {
            com.google.gson.JsonArray results = new com.google.gson.JsonArray();
            boolean allSuccess = true;
            for (String command : commands) {
                JsonObject result = execute(server, command);
                results.add(result);
                if (!result.get("success").getAsBoolean()) {
                    allSuccess = false;
                }
            }
            JsonObject out = new JsonObject();
            out.add("commands", results);
            out.addProperty("allSuccess", allSuccess);
            return out;
        }, 60);
    }

    private static JsonObject execute(MinecraftServer server, String command) {
        ServerPlayer player = IntegratedServerBridge.requireLocalPlayer(server);
        CollectorSource collector = new CollectorSource();
        CommandSourceStack stack = player.createCommandSourceStack().withSource(collector).withPermission(4);
        boolean parsed;
        try {
            ParseResults<?> parseResults = server.getCommands().getDispatcher().parse(command, stack);
            parsed = parseResults.getExceptions().isEmpty();
        } catch (RuntimeException e) {
            parsed = false;
        }
        int result = server.getCommands().performPrefixedCommand(stack, command);
        JsonObject out = new JsonObject();
        out.addProperty("command", command);
        out.addProperty("result", result);
        out.addProperty("output", collector.output());
        out.addProperty("truncated", collector.truncated());
        out.addProperty("success", parsed);
        return out;
    }

    static final class CollectorSource implements CommandSource {
        private final StringBuilder output = new StringBuilder();
        private boolean truncated;

        @Override
        public void sendSystemMessage(Component component) {
            if (component == null || truncated) {
                return;
            }
            String text = component.getString();
            if (output.length() > 0) {
                output.append('\n');
            }
            int remaining = MAX_OUTPUT - output.length();
            if (text.length() > remaining) {
                output.append(text, 0, Math.max(0, remaining));
                truncated = true;
            } else {
                output.append(text);
            }
        }

        @Override
        public boolean acceptsSuccess() {
            return true;
        }

        @Override
        public boolean acceptsFailure() {
            return true;
        }

        @Override
        public boolean shouldInformAdmins() {
            return false;
        }

        String output() {
            return output.toString();
        }

        boolean truncated() {
            return truncated;
        }
    }
}
