package top.qwind.mykei.agent;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

public interface ChatModel {
    ModelResponse complete(List<AgentMessage> messages, List<ToolSchema> tools, AtomicBoolean cancelled)
            throws AgentException;
}
