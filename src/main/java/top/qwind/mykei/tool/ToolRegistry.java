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
import java.util.ArrayList;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.BooleanSupplier;
import top.qwind.mykei.action.ActionController;
import top.qwind.mykei.action.ActionGate;
import top.qwind.mykei.agent.ToolSchema;
import top.qwind.mykei.config.SecretRedactor;

public final class ToolRegistry {
    private enum ConfirmationMode {
        NONE, MUTATING, ALWAYS
    }

    private final AuditLogger audit;
    private volatile ConfirmationHandler confirmation;
    private final int maxResultChars;
    private final java.util.function.BooleanSupplier confirmWrites;
    private final List<String> secrets;
    private volatile java.util.function.Supplier<String> liveSecret = () -> "";
    private volatile ActionGate actionGate = ActionGate.noop();
    private final Map<String, KeiTool> tools = new LinkedHashMap<>();
    private final Set<String> sessionApproved = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private volatile boolean sessionAllowAll;

    public ToolRegistry(Path auditDir, ConfirmationHandler confirmation, int maxResultChars, String... secrets) {
        this(auditDir, confirmation, maxResultChars, () -> true, secrets);
    }

    public ToolRegistry(Path auditDir, ConfirmationHandler confirmation, int maxResultChars,
                        java.util.function.BooleanSupplier confirmWrites, String... secrets) {
        this.audit = new AuditLogger(auditDir, secrets);
        this.confirmation = confirmation == null ? ConfirmationHandler.denyAll() : confirmation;
        this.maxResultChars = Math.max(1, maxResultChars);
        this.confirmWrites = confirmWrites == null ? () -> true : confirmWrites;
        List<String> collected = new ArrayList<>();
        if (secrets != null) {
            for (String secret : secrets) {
                if (secret != null && !secret.isEmpty()) {
                    collected.add(secret);
                }
            }
        }
        this.secrets = List.copyOf(collected);
    }

    public void setLiveSecretSupplier(java.util.function.Supplier<String> supplier) {
        this.liveSecret = supplier == null ? () -> "" : supplier;
        this.audit.setDynamicSecret(this.liveSecret);
    }

    public void setConfirmationHandler(ConfirmationHandler confirmation) {
        this.confirmation = confirmation == null ? ConfirmationHandler.denyAll() : confirmation;
    }

    public void setActionGate(ActionGate actionGate) {
        this.actionGate = actionGate == null ? ActionGate.noop() : actionGate;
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
        sessionAllowAll = false;
    }

    public boolean isSessionAllowAll() {
        return sessionAllowAll;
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
        String approvalSource = "none";
        ToolResult result;
        String preview = "";
        try {
            KeiTool tool = name == null ? null : tools.get(name);
            if (tool != null) {
                preview = sanitizePreview(tool, safeArgs);
            }
            if (cancel.getAsBoolean()) {
                result = ToolResult.error("Cancelled");
            } else if (tool == null) {
                result = ToolResult.error("Unknown tool: " + name);
            } else if (permission == null || permission.ordinal() < tool.permission().ordinal()) {
                result = ToolResult.error("Permission denied: " + tool.name() + " requires "
                        + tool.permission().id() + ", current is " + (permission == null ? "none" : permission.id()));
            } else if (tool.mutating() && !actionGate.ensureWritableVisible()) {
                result = ToolResult.error("Write actions require KEI OS to be visible");
            } else {
                ConfirmationMode mode = modeOf(tool);
                ConfirmationResult decision = ConfirmationResult.ALLOW_ONCE;
                boolean operatorTool = tool.permission() == PermissionLevel.OPERATOR;
                boolean needed = needsConfirmation(mode, operatorTool, tool.name());
                if (needed) {
                    boolean allowSession = !operatorTool;
                    decision = askConfirmation(tool, safeArgs, preview, allowSession);
                    confirmed = decision != ConfirmationResult.DENY;
                    if (confirmed) {
                        approvalSource = "prompted";
                    }
                    if (decision == ConfirmationResult.ALLOW_ALL) {
                        sessionAllowAll = true;
                    } else if (decision == ConfirmationResult.ALLOW_SESSION && allowSession) {
                        sessionApproved.add(tool.name());
                    }
                } else if (mode != ConfirmationMode.NONE) {
                    if (sessionAllowAll) {
                        approvalSource = "allow_all";
                    } else if (sessionApproved.contains(tool.name())) {
                        approvalSource = "session";
                    } else {
                        approvalSource = "confirm_off";
                    }
                }
                if (decision == ConfirmationResult.DENY) {
                    result = ToolResult.error("User denied tool execution: " + tool.name());
                } else if (cancel.getAsBoolean()) {
                    result = ToolResult.error("Cancelled");
                } else {
                    result = runTool(tool, safeArgs, preview, cancel);
                }
            }
            if (result.error() != null) {
                String redactedError = redactText(result.error());
                if (!redactedError.equals(result.error())) {
                    result = ToolResult.error(redactedError);
                }
            }
            if (!result.truncated() && result.toJson().length() > maxResultChars) {
                result = result.truncatedCopy(maxResultChars);
            }
        } catch (Throwable t) {
            result = ToolResult.error("Tool dispatcher failed: " + safeMessage(t));
        }

        auditEntry.addProperty("preview", preview);
        auditEntry.addProperty("confirmed", confirmed);
        auditEntry.addProperty("approval", approvalSource);
        auditEntry.addProperty("ok", result.ok());
        auditEntry.addProperty("durationMs", (System.nanoTime() - startNanos) / 1_000_000L);
        if (result.error() != null) {
            auditEntry.addProperty("error", result.error());
        }
        audit.log(auditEntry);
        return result;
    }

    private static ConfirmationMode modeOf(KeiTool tool) {
        if (tool.alwaysConfirm()) {
            return ConfirmationMode.ALWAYS;
        }
        if (tool.requiresConfirmation()) {
            return ConfirmationMode.MUTATING;
        }
        return ConfirmationMode.NONE;
    }

    private boolean needsConfirmation(ConfirmationMode mode, boolean operatorTool, String toolName) {
        if (mode == ConfirmationMode.NONE) {
            return false;
        }
        if (sessionAllowAll) {
            return false;
        }
        if (mode == ConfirmationMode.ALWAYS) {
            return !sessionApproved.contains(toolName);
        }
        // Operator-level tools are always confirmed per call; play-level tools keep
        // the normal confirmWrites/session policy even when the player holds operator permission.
        if (operatorTool) {
            return true;
        }
        if (!confirmWrites.getAsBoolean()) {
            return false;
        }
        return !sessionApproved.contains(toolName);
    }

    private String sanitizePreview(KeiTool tool, JsonObject args) {
        String raw;
        try {
            raw = tool.preview(args);
        } catch (RuntimeException e) {
            raw = "Run " + tool.name() + " with " + (args == null ? "{}" : args.toString());
        }
        if (raw == null) {
            raw = "";
        }
        String redacted = redactText(raw);
        return redacted.length() > 500 ? redacted.substring(0, 500) : redacted;
    }

    private String redactText(String raw) {
        List<String> currentSecrets = new ArrayList<>(secrets);
        String live = liveSecret.get();
        if (live != null && !live.isEmpty() && !currentSecrets.contains(live)) {
            currentSecrets.add(live);
        }
        return SecretRedactor.redactAll(raw, currentSecrets);
    }

    private ConfirmationResult askConfirmation(KeiTool tool, JsonObject args, String summary, boolean allowSession) {
        try {
            CompletableFuture<ConfirmationResult> future = confirmation.confirm(
                    tool.name(), args == null ? new JsonObject() : args, summary, allowSession);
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

    private ToolResult runTool(KeiTool tool, JsonObject args, String preview, BooleanSupplier cancel) {
        try {
            ActionGate gate = actionGate;
            ActionController actions = gate.controller();
            ActionController.ActionToken token = null;
            BooleanSupplier effectiveCancel = cancel;
            if (tool.mutating()) {
                if (!gate.ensureWritableVisible()) {
                    return ToolResult.error("Write actions require KEI OS to be visible");
                }
                token = actions.begin(tool.name(), preview);
                gate.onMutatingToolStarted(tool.name());
                final ActionController.ActionToken activeToken = token;
                effectiveCancel = () -> cancel.getAsBoolean() || actions.isCancelled();
            }
            try {
                ToolResult result = tool.execute(args, new ToolContext(effectiveCancel, actions, maxResultChars));
                return result == null ? ToolResult.error("Tool returned no result: " + tool.name()) : result;
            } finally {
                if (token != null) {
                    actions.end(token);
                }
            }
        } catch (Throwable t) {
            return ToolResult.error("Tool failed: " + safeMessage(t));
        }
    }

    private static String safeMessage(Throwable t) {
        String message = t.getMessage();
        return message == null || message.isBlank() ? t.getClass().getSimpleName() : message;
    }
}
