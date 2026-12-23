package top.qwind.mykei.client;

import com.google.gson.JsonObject;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;
import top.qwind.mykei.agent.AgentListener;
import top.qwind.mykei.agent.AgentMessage;
import top.qwind.mykei.agent.AgentRuntime;
import top.qwind.mykei.agent.AgentTurnResult;
import top.qwind.mykei.agent.ChatModel;
import top.qwind.mykei.agent.KeiPrompt;
import top.qwind.mykei.agent.ToolCall;
import top.qwind.mykei.session.ChatSession;
import top.qwind.mykei.session.SessionMessage;
import top.qwind.mykei.session.SessionStore;
import top.qwind.mykei.tool.ConfirmationHandler;
import top.qwind.mykei.tool.ConfirmationResult;
import top.qwind.mykei.tool.PermissionLevel;
import top.qwind.mykei.tool.ToolRegistry;
import top.qwind.mykei.tool.ToolResult;

public final class KeiChatController implements ConfirmationHandler {
    public record ConfirmationPrompt(String toolName, String summary, boolean allowSession) {
    }

    private static final class PendingRequest {
        final String toolName;
        final String summary;
        final boolean allowSession;
        final CompletableFuture<ConfirmationResult> future;

        PendingRequest(String toolName, String summary, boolean allowSession,
                       CompletableFuture<ConfirmationResult> future) {
            this.toolName = toolName;
            this.summary = summary;
            this.allowSession = allowSession;
            this.future = future;
        }
    }

    private final SessionStore store;
    private final ToolRegistry registry;
    private final Executor executor;
    private final AgentRuntime runtime;
    private final Supplier<String> apiKeySupplier;
    private final Supplier<PermissionLevel> permissionSupplier;

    private final List<ChatSession> sessions = new ArrayList<>();
    private final Map<String, KeiMetricsTracker> metricsBySession = new HashMap<>();
    private ChatSession current;
    private final List<String> toolEvents = new ArrayList<>();
    private volatile boolean running;
    private volatile boolean stopping;
    private volatile String activity;
    private volatile String lastError;
    private volatile AtomicBoolean currentCancel;
    private volatile Thread workerThread;
    private volatile Runnable stopHook;
    private PendingRequest pending;

    public KeiChatController(ChatModel model, SessionStore store, ToolRegistry registry, Executor executor,
                             int maxToolRounds, String apiKey) {
        this(model, store, registry, executor, maxToolRounds, () -> apiKey, () -> PermissionLevel.OBSERVE);
    }

    public KeiChatController(ChatModel model, SessionStore store, ToolRegistry registry, Executor executor,
                             int maxToolRounds, Supplier<String> apiKeySupplier) {
        this(model, store, registry, executor, maxToolRounds, apiKeySupplier, () -> PermissionLevel.OBSERVE);
    }

    public KeiChatController(ChatModel model, SessionStore store, ToolRegistry registry, Executor executor,
                             int maxToolRounds, Supplier<String> apiKeySupplier,
                             Supplier<PermissionLevel> permissionSupplier) {
        this.store = store;
        this.registry = registry;
        this.executor = executor;
        this.apiKeySupplier = apiKeySupplier == null ? () -> "" : apiKeySupplier;
        this.permissionSupplier = permissionSupplier == null ? () -> PermissionLevel.OBSERVE : permissionSupplier;
        this.runtime = new AgentRuntime(model, registry, maxToolRounds, KeiPrompt.systemPrompt());
        this.sessions.addAll(store.list());
        if (this.sessions.isEmpty()) {
            try {
                ChatSession created = store.create();
                this.sessions.add(created);
            } catch (IOException e) {
                this.lastError = "无法创建会话存储: " + safeMessage(e);
            }
        }
        if (!this.sessions.isEmpty()) {
            this.current = this.sessions.get(0);
        }
    }

    public synchronized List<ChatSession> sessions() {
        return List.copyOf(sessions);
    }

    public synchronized ChatSession currentSession() {
        return current;
    }

    public synchronized List<SessionMessage> messages() {
        return current == null ? List.of() : current.messages();
    }

    public synchronized List<String> toolEvents() {
        return List.copyOf(toolEvents);
    }

    public synchronized KeiMetricsTracker.TurnStats metrics() {
        String systemPrompt = KeiPrompt.systemPrompt();
        if (current == null) {
            return new KeiMetricsTracker().stats(null, systemPrompt);
        }
        return trackerFor(current.id()).stats(current, systemPrompt);
    }

    private KeiMetricsTracker trackerFor(String sessionId) {
        return metricsBySession.computeIfAbsent(sessionId, id -> new KeiMetricsTracker());
    }

    public boolean isRunning() {
        return running;
    }

    public boolean isStopping() {
        return stopping;
    }

    public String currentActivity() {
        return activity;
    }

    public String status() {
        if (!running) {
            return "idle";
        }
        if (stopping) {
            return "stopping";
        }
        if (pending != null) {
            return "waiting for confirmation";
        }
        String currentActivity = activity;
        return currentActivity == null || currentActivity.isBlank() ? "thinking" : "calling " + currentActivity;
    }

    public synchronized String lastError() {
        return lastError;
    }

    public synchronized ConfirmationPrompt pendingConfirmation() {
        if (pending != null && pending.future.isDone()) {
            pending = null;
            activity = null;
        }
        return pending == null ? null : new ConfirmationPrompt(pending.toolName, pending.summary, pending.allowSession);
    }

    public boolean isSessionAllowAll() {
        return registry.isSessionAllowAll();
    }

    public void clearSessionApprovals() {
        registry.clearSessionApprovals();
    }

    public void resolveConfirmation(ConfirmationResult decision) {
        CompletableFuture<ConfirmationResult> future;
        boolean allowSession;
        synchronized (this) {
            if (pending == null) {
                return;
            }
            future = pending.future;
            allowSession = pending.allowSession;
            pending = null;
            activity = null;
        }
        ConfirmationResult resolved = decision == null ? ConfirmationResult.DENY : decision;
        if (resolved == ConfirmationResult.ALLOW_SESSION && !allowSession) {
            resolved = ConfirmationResult.ALLOW_ONCE;
        }
        future.complete(resolved);
    }

    @Override
    public CompletableFuture<ConfirmationResult> confirm(String toolName, JsonObject args, String summary) {
        return confirm(toolName, args, summary, true);
    }

    @Override
    public CompletableFuture<ConfirmationResult> confirm(String toolName, JsonObject args, String summary,
                                                         boolean allowSession) {
        CompletableFuture<ConfirmationResult> future = new CompletableFuture<>();
        synchronized (this) {
            if (!running || stopping || (currentCancel != null && currentCancel.get())) {
                future.complete(ConfirmationResult.DENY);
                return future;
            }
            pending = new PendingRequest(toolName, summary == null ? "" : summary, allowSession, future);
            activity = toolName;
        }
        return future;
    }

    public void setStopHook(Runnable stopHook) {
        this.stopHook = stopHook;
    }

    public synchronized ChatSession newSession() {
        if (running) {
            return null;
        }
        try {
            ChatSession created = store.create();
            sessions.add(0, created);
            current = created;
            registry.clearSessionApprovals();
            toolEvents.clear();
            lastError = null;
            return created;
        } catch (IOException e) {
            lastError = "无法创建会话: " + safeMessage(e);
            return null;
        }
    }

    public synchronized boolean selectSession(String id) {
        if (running || id == null) {
            return false;
        }
        for (ChatSession session : sessions) {
            if (id.equals(session.id())) {
                current = session;
                registry.clearSessionApprovals();
                toolEvents.clear();
                lastError = null;
                return true;
            }
        }
        return false;
    }

    public synchronized boolean deleteCurrentSession() {
        if (running || current == null) {
            return false;
        }
        String id = current.id();
        try {
            store.delete(id);
        } catch (Exception e) {
            lastError = "无法删除会话: " + safeMessage(e);
            return false;
        }
        sessions.removeIf(session -> id.equals(session.id()));
        metricsBySession.remove(id);
        if (sessions.isEmpty()) {
            try {
                sessions.add(store.create());
            } catch (IOException e) {
                lastError = "无法创建新会话: " + safeMessage(e);
            }
        }
        current = sessions.isEmpty() ? null : sessions.get(0);
        registry.clearSessionApprovals();
        toolEvents.clear();
        return true;
    }

    public synchronized void send(String text) {
        String question = text == null ? "" : text.trim();
        if (question.isEmpty() || running) {
            return;
        }
        if (current == null) {
            lastError = "没有可用会话";
            return;
        }
        List<AgentMessage> history = buildHistory(current);
        long now = System.currentTimeMillis();
        current.addUser(question, now);
        toolEvents.clear();
        activity = null;
        lastError = null;
        saveQuietly();
        String apiKey = apiKeySupplier.get();
        if (apiKey == null || apiKey.trim().isEmpty()) {
            current.addAssistant("未配置 API Key：请在 KEI OS 设置页或 config/mykei-client.toml 中填写 API Key。", now);
            saveQuietly();
            return;
        }
        running = true;
        stopping = false;
        pending = null;
        AtomicBoolean cancel = new AtomicBoolean(false);
        currentCancel = cancel;
        final ChatSession sessionRef = current;
        final List<AgentMessage> historyRef = List.copyOf(history);
        CompletableFuture.runAsync(() -> executeTurn(sessionRef, historyRef, question, cancel), executor);
    }

    public void stop() {
        CompletableFuture<ConfirmationResult> pendingFuture = null;
        Thread worker;
        synchronized (this) {
            if (!running) {
                return;
            }
            stopping = true;
            if (currentCancel != null) {
                currentCancel.set(true);
            }
            if (pending != null) {
                pendingFuture = pending.future;
                pending = null;
            }
            worker = workerThread;
        }
        if (pendingFuture != null) {
            pendingFuture.complete(ConfirmationResult.DENY);
        }
        if (worker != null && worker != Thread.currentThread()) {
            worker.interrupt();
        }
        Runnable hook = stopHook;
        if (hook != null) {
            try {
                hook.run();
            } catch (RuntimeException ignored) {
            }
        }
    }

    private void executeTurn(ChatSession sessionRef, List<AgentMessage> historyRef, String question,
                             AtomicBoolean cancel) {
        Thread.interrupted();
        workerThread = Thread.currentThread();
        try {
            AgentListener listener = new AgentListener() {
                @Override
                public void onToolCall(ToolCall call) {
                    synchronized (KeiChatController.this) {
                        toolEvents.add("call:" + call.name());
                        activity = call.name();
                    }
                }

                @Override
                public void onToolResult(String toolName, ToolResult result) {
                    synchronized (KeiChatController.this) {
                        toolEvents.add("result:" + toolName + ":" + (result.ok() ? "ok" : "error"));
                        activity = null;
                        if (sessionRef == current) {
                            sessionRef.addTool(toolName, result.ok() ? "ok" : "error", System.currentTimeMillis());
                            saveQuietly();
                        }
                    }
                }
            };
            AgentTurnResult result = runtime.run(historyRef, question, permissionSupplier, cancel, listener);
            synchronized (this) {
                if (sessionRef == current) {
                    long now = System.currentTimeMillis();
                    if (result.cancelled()) {
                        sessionRef.addAssistant("（已停止）", now);
                    } else if (result.error() != null) {
                        lastError = result.error();
                        sessionRef.addAssistant("错误: " + result.error(), now);
                    } else {
                        sessionRef.addAssistant(result.content(), now);
                    }
                    trackerFor(sessionRef.id()).recordTurn(result, result.content() == null ? 0 : result.content().length());
                    saveQuietly();
                }
            }
        } catch (Throwable t) {
            synchronized (this) {
                lastError = safeMessage(t);
                if (sessionRef == current) {
                    sessionRef.addAssistant("错误: " + lastError, System.currentTimeMillis());
                    saveQuietly();
                }
            }
        } finally {
            synchronized (this) {
                running = false;
                stopping = false;
                activity = null;
                pending = null;
                currentCancel = null;
                if (workerThread == Thread.currentThread()) {
                    workerThread = null;
                }
            }
        }
    }

    private List<AgentMessage> buildHistory(ChatSession session) {
        // Append-only context: replay every stored user/assistant turn in order, never rewriting or dropping entries.
        List<AgentMessage> history = new ArrayList<>();
        for (SessionMessage message : session.messages()) {
            if (SessionMessage.ROLE_USER.equals(message.role())) {
                history.add(AgentMessage.user(message.content()));
            } else if (SessionMessage.ROLE_ASSISTANT.equals(message.role())) {
                history.add(AgentMessage.assistant(message.content()));
            }
        }
        return history;
    }

    private void saveQuietly() {
        if (current == null) {
            return;
        }
        try {
            store.save(current);
        } catch (Exception e) {
            lastError = "无法保存会话: " + safeMessage(e);
        }
    }

    private static String safeMessage(Throwable t) {
        String message = t.getMessage();
        return message == null || message.isBlank() ? t.getClass().getSimpleName() : message;
    }
}
