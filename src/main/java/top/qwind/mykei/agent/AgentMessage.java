package top.qwind.mykei.agent;

import java.nio.file.Path;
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
    private final List<Path> imagePaths;

    private AgentMessage(Role role, String content, List<ToolCall> toolCalls, String toolCallId, String toolName,
                         List<Path> imagePaths) {
        this.role = role;
        this.content = content;
        this.toolCalls = toolCalls == null ? List.of() : List.copyOf(new ArrayList<>(toolCalls));
        this.toolCallId = toolCallId;
        this.toolName = toolName;
        this.imagePaths = imagePaths == null ? List.of() : List.copyOf(imagePaths);
    }

    public static AgentMessage system(String content) {
        return new AgentMessage(Role.SYSTEM, content, List.of(), null, null, List.of());
    }

    public static AgentMessage user(String content) {
        return new AgentMessage(Role.USER, content, List.of(), null, null, List.of());
    }

    public static AgentMessage userWithImages(String content, List<Path> imagePaths) {
        return new AgentMessage(Role.USER, content, List.of(), null, null, imagePaths);
    }

    public static AgentMessage assistant(String content) {
        return new AgentMessage(Role.ASSISTANT, content, List.of(), null, null, List.of());
    }

    public static AgentMessage assistantToolCalls(String content, List<ToolCall> toolCalls) {
        return new AgentMessage(Role.ASSISTANT, content, toolCalls, null, null, List.of());
    }

    public static AgentMessage tool(String toolCallId, String toolName, String content) {
        return new AgentMessage(Role.TOOL, content, List.of(), toolCallId, toolName, List.of());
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

    public List<Path> imagePaths() {
        return imagePaths;
    }
}
