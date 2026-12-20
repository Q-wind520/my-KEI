package top.qwind.mykei.session;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class ChatSession {
    public static final String DEFAULT_TITLE = "New Chat";
    private static final int TITLE_LIMIT = 24;

    private String id;
    private String title;
    private long createdAt;
    private long updatedAt;
    private List<SessionMessage> messages = new ArrayList<>();
    private transient int persistedMessages;

    public ChatSession() {
    }

    public static ChatSession create(String id, long now) {
        ChatSession session = new ChatSession();
        session.id = id;
        session.title = DEFAULT_TITLE;
        session.createdAt = now;
        session.updatedAt = now;
        session.messages = new ArrayList<>();
        session.persistedMessages = 0;
        return session;
    }

    public String id() {
        return id;
    }

    public String title() {
        return title;
    }

    public long createdAt() {
        return createdAt;
    }

    public long updatedAt() {
        return updatedAt;
    }

    public List<SessionMessage> messages() {
        if (messages == null) {
            return List.of();
        }
        return Collections.unmodifiableList(new ArrayList<>(messages));
    }

    public void addUser(String content, long now) {
        ensureMessages();
        String safe = content == null ? "" : content;
        messages.add(new SessionMessage(SessionMessage.ROLE_USER, safe, now));
        if (title == null || title.isBlank() || DEFAULT_TITLE.equals(title)) {
            title = titleFrom(safe);
        }
        updatedAt = now;
    }

    public void addAssistant(String content, long now) {
        ensureMessages();
        messages.add(new SessionMessage(SessionMessage.ROLE_ASSISTANT, content == null ? "" : content, now));
        updatedAt = now;
    }

    public void addTool(String name, String content, long now) {
        ensureMessages();
        String toolName = name == null ? "tool" : name;
        String detail = content == null ? "" : content;
        messages.add(new SessionMessage(SessionMessage.ROLE_TOOL, toolName + ": " + detail, now));
        updatedAt = now;
    }

    int persistedMessages() {
        return persistedMessages;
    }

    void markPersisted(int count) {
        this.persistedMessages = Math.max(0, Math.min(count, messages == null ? 0 : messages.size()));
    }

    void replayMessage(SessionMessage message) {
        ensureMessages();
        messages.add(message);
        if (message.createdAt() > 0) {
            updatedAt = message.createdAt();
        }
        if (SessionMessage.ROLE_USER.equals(message.role())
                && (title == null || title.isBlank() || DEFAULT_TITLE.equals(title))) {
            title = titleFrom(message.content());
        }
    }

    private void ensureMessages() {
        if (messages == null) {
            messages = new ArrayList<>();
        }
    }

    private static String titleFrom(String text) {
        String normalized = text == null ? "" : text.trim().replaceAll("\\s+", " ");
        if (normalized.isEmpty()) {
            return DEFAULT_TITLE;
        }
        return normalized.length() <= TITLE_LIMIT ? normalized : normalized.substring(0, TITLE_LIMIT);
    }
}
