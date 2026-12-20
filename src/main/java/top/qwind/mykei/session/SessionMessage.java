package top.qwind.mykei.session;

public final class SessionMessage {
    public static final String ROLE_USER = "user";
    public static final String ROLE_ASSISTANT = "assistant";
    public static final String ROLE_TOOL = "tool";

    private String role;
    private String content;
    private long createdAt;

    public SessionMessage() {
    }

    public SessionMessage(String role, String content, long createdAt) {
        this.role = role;
        this.content = content;
        this.createdAt = createdAt;
    }

    public String role() {
        return role;
    }

    public String content() {
        return content;
    }

    public long createdAt() {
        return createdAt;
    }
}
