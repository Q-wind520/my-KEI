package top.qwind.mykei.tool;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.nio.file.Path;
import java.time.Instant;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;
import top.qwind.mykei.agent.ToolSchema;

public final class ToolRegistry {
    private final AuditLogger audit;
    private volatile ConfirmationHandler confirmation;
    private final int maxResultChars;
    private final Map<String, KeiTool> tools = new LinkedHashMap<>();
    private final Set<String> sessionApproved = new HashSet<>();

    public ToolRegistry(Path auditDir, ConfirmationHandler confirmation, int maxResultChars, String... secrets) {
        this.audit = new AuditLogger(auditDir, secrets);
        this.confirmation = confirmation == null ? ConfirmationHandler.denyAll() : confirmation;
        this.maxResultChars = Math.max(1, maxResultChars);
    }

    public void setConfirmationHandler(ConfirmationHandler confirmation) {
        this.confirmation = confirmation == null ? ConfirmationHandler.denyAll() : confirmation;
    }

    public void register(KeiTool tool) {
        if (tool == null || tool.name() == null || tool.name().isBlank()) {
            throw new IllegalArgumentException("Tool name must not be blank");
        }
        tools.put(tool.name(), tool);
    }

    public List<ToolSchema> schemas() {
        return tools.values().stream()
                .map(tool -> new ToolSchema(tool.name(), tool.description(),
                        tool.inputSchema() == null ? new JsonObject() : tool.inputSchema()))
                .toList();
    }

    public void clearSessionApprovals() {
        sessionApproved.clear();
    }

    public ToolResult execute(String name, JsonObject args, PermissionLevel permission) {
        return execute(name, args, permission, () -> false);
    }

    public ToolResult execute(String name, JsonObject args, PermissionLevel permission, BooleanSupplier cancelled) {
        BooleanSupplier cancel = cancelled == null ? () -> false : cancelled;
        long startNanos = System.nanoTime();
        JsonObject safeArgs = args == null ? new JsonObject() : args;
        JsonObject auditEntry = new JsonObject();
        auditEntry.addProperty("time", Instant.now().toString());
        auditEntry.addProperty("tool", name == null ? "" : name);
        auditEntry.addProperty("permission", permission == null ? "none" : permission.id());
        JsonArray argKeys = new JsonArray();
        for (String key : safeArgs.keySet()) {
            argKeys.add(key);
        }
        auditEntry.add("argKeys", argKeys);

        boolean confirmed = false;
        ToolResult result;
        try {
            KeiTool tool = name == null ? null : tools.get(name);
            if (cancel.getAsBoolean()) {
                result = ToolResult.error("Cancelled");
            } else if (tool == null) {
                result = ToolResult.error("Unknown tool: " + name);
            } else if (permission == null || permission.ordinal() < tool.permission().ordinal()) {
                result = ToolResult.error("Permission denied: " + tool.name() + " requires "
                        + tool.permission().id() + ", current is " + (permission == null ? "none" : permission.id()));
            } else {
                ConfirmationResult decision = ConfirmationResult.ALLOW_ONCE;
                boolean needed = tool.requiresConfirmation() && !sessionApproved.contains(tool.name());
                if (needed) {
                    decision = askConfirmation(tool, safeArgs);
                    confirmed = decision != ConfirmationResult.DENY;
                    if (decision == ConfirmationResult.ALLOW_SESSION) {
                        sessionApproved.add(tool.name());
                    }
                }
                if (decision == ConfirmationResult.DENY) {
                    result = ToolResult.error("User denied tool execution: " + tool.name());
                } else if (cancel.getAsBoolean()) {
                    result = ToolResult.error("Cancelled");
                } else {
                    result = runTool(tool, safeArgs);
                }
            }
            if (!result.truncated() && result.toJson().length() > maxResultChars) {
                result = result.truncatedCopy(maxResultChars);
            }
        } catch (Throwable t) {
            result = ToolResult.error("Tool dispatcher failed: " + safeMessage(t));
        }

        auditEntry.addProperty("confirmed", confirmed);
        auditEntry.addProperty("ok", result.ok());
        auditEntry.addProperty("durationMs", (System.nanoTime() - startNanos) / 1_000_000L);
        if (result.error() != null) {
            auditEntry.addProperty("error", result.error());
        }
        audit.log(auditEntry);
        return result;
    }

    private ConfirmationResult askConfirmation(KeiTool tool, JsonObject args) {
        try {
            String argsText = args == null ? "{}" : args.toString();
            if (argsText.length() > 300) {
                argsText = argsText.substring(0, 300) + "...";
            }
            String summary = "Run " + tool.name() + " with " + argsText;
            CompletableFuture<ConfirmationResult> future = confirmation.confirm(
                    tool.name(), args == null ? new JsonObject() : args, summary);
            if (future == null) {
                return ConfirmationResult.DENY;
            }
            try {
                ConfirmationResult decision = future.get(60, TimeUnit.SECONDS);
                return decision == null ? ConfirmationResult.DENY : decision;
            } catch (TimeoutException e) {
                future.cancel(true);
                return ConfirmationResult.DENY;
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return ConfirmationResult.DENY;
        } catch (Exception e) {
            return ConfirmationResult.DENY;
        }
    }

    private ToolResult runTool(KeiTool tool, JsonObject args) {
        try {
            ToolResult result = tool.execute(args);
            return result == null ? ToolResult.error("Tool returned no result: " + tool.name()) : result;
        } catch (Throwable t) {
            return ToolResult.error("Tool failed: " + safeMessage(t));
        }
    }

    private static String safeMessage(Throwable t) {
        String message = t.getMessage();
        return message == null || message.isBlank() ? t.getClass().getSimpleName() : message;
    }
}
