package top.qwind.mykei.tool;

import com.google.gson.JsonObject;
import java.util.concurrent.CompletableFuture;

@FunctionalInterface
public interface ConfirmationHandler {
    CompletableFuture<ConfirmationResult> confirm(String toolName, JsonObject args, String summary);

    default CompletableFuture<ConfirmationResult> confirm(String toolName, JsonObject args, String summary,
                                                          boolean allowSession) {
        return confirm(toolName, args, summary);
    }

    static ConfirmationHandler denyAll() {
        return (toolName, args, summary) -> CompletableFuture.completedFuture(ConfirmationResult.DENY);
    }
}
