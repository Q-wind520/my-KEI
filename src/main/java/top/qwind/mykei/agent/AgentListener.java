package top.qwind.mykei.agent;

import top.qwind.mykei.tool.ToolResult;

public interface AgentListener {
    AgentListener NOOP = new AgentListener() {
    };

    default void onToolCall(ToolCall call) {
    }

    default void onToolResult(String toolName, ToolResult result) {
    }

    default void onAssistantMessage(String content) {
    }

    default void onError(String message) {
    }
}
