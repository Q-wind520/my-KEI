package top.qwind.mykei.agent;

import java.util.ArrayList;
import java.util.List;

public final class AgentMessage {
    public enum Role {
        SYSTEM("system"),
        USER("user"),
        ASSISTANT("assistant"),
        TOOL("tool");

        private final String wireName;

        Role(String wireName) {
            this.wireName = wireName;
        }

        public String wireName() {
            return wireName;
        }
    }

    private final Role role;
    private final String content;
    private final List<ToolCall> toolCalls;
    private final String toolCallId;
    private final String toolName;

    private AgentMessage(Role role, String content, List<ToolCall> toolCalls, String toolCallId, String toolName) {
        this.role = role;
        this.content = content;
        this.toolCalls = toolCalls == null ? List.of() : List.copyOf(new ArrayList<>(toolCalls));
        this.toolCallId = toolCallId;
        this.toolName = toolName;
    }

    public static AgentMessage system(String content) {
        return new AgentMessage(Role.SYSTEM, content, List.of(), null, null);
    }

    public static AgentMessage user(String content) {
        return new AgentMessage(Role.USER, content, List.of(), null, null);
    }

    public static AgentMessage assistant(String content) {
        return new AgentMessage(Role.ASSISTANT, content, List.of(), null, null);
    }

    public static AgentMessage assistantToolCalls(String content, List<ToolCall> toolCalls) {
        return new AgentMessage(Role.ASSISTANT, content, toolCalls, null, null);
    }

    public static AgentMessage tool(String toolCallId, String toolName, String content) {
        return new AgentMessage(Role.TOOL, content, List.of(), toolCallId, toolName);
    }

    public Role role() {
        return role;
    }

    public String content() {
        return content;
    }

    public List<ToolCall> toolCalls() {
        return toolCalls;
    }

    public String toolCallId() {
        return toolCallId;
    }

    public String toolName() {
        return toolName;
    }
}
