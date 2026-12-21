package top.qwind.mykei.agent;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import top.qwind.mykei.config.SecretRedactor;

public final class OpenAiClient implements ChatModel {
    private final java.util.function.Supplier<String> baseUrlSupplier;
    private final java.util.function.Supplier<String> apiKeySupplier;
    private final java.util.function.Supplier<String> modelSupplier;
    private final Duration timeout;
    private final Gson gson;
    private final HttpClient httpClient;

    public OpenAiClient(String baseUrl, String apiKey, String model, Duration timeout, Gson gson) {
        this(() -> baseUrl, () -> apiKey, () -> model, timeout, gson);
    }

    public OpenAiClient(java.util.function.Supplier<String> baseUrl, java.util.function.Supplier<String> apiKey,
                        java.util.function.Supplier<String> model, Duration timeout, Gson gson) {
        this.baseUrlSupplier = baseUrl == null ? () -> "" : baseUrl;
        this.apiKeySupplier = apiKey == null ? () -> "" : apiKey;
        this.modelSupplier = model == null ? () -> "" : model;
        this.timeout = timeout == null ? Duration.ofSeconds(60) : timeout;
        this.gson = gson == null ? new Gson() : gson;
        this.httpClient = HttpClient.newBuilder().connectTimeout(this.timeout).build();
    }

    private String currentApiKey() {
        String key = apiKeySupplier.get();
        return key == null ? "" : key.trim();
    }

    private String currentModel() {
        String value = modelSupplier.get();
        return value == null || value.isBlank() ? "deepseek-flash" : value.trim();
    }

    private String currentEndpoint() {
        String base = baseUrlSupplier.get();
        base = base == null ? "" : base.trim();
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        return base.endsWith("/chat/completions") ? base : base + "/chat/completions";
    }

    @Override
    public ModelResponse complete(List<AgentMessage> messages, List<ToolSchema> tools, AtomicBoolean cancelled)
            throws AgentException {
        if (isCancelled(cancelled)) {
            throw new AgentException("请求已取消");
        }
        String apiKey = currentApiKey();
        String endpoint = currentEndpoint();
        String model = currentModel();
        if (apiKey.isEmpty()) {
            throw new AgentException("未配置 API Key：请在 KEI OS 设置页或 config/mykei-client.toml 中填写 API Key。");
        }

        JsonObject payload = new JsonObject();
        payload.addProperty("model", model);
        payload.add("messages", buildMessages(messages));
        java.util.Map<String, String> exposedToInternal = new java.util.HashMap<>();
        if (tools != null && !tools.isEmpty()) {
            payload.add("tools", buildTools(tools, exposedToInternal));
        }
        payload.addProperty("stream", false);

        HttpRequest request;
        try {
            request = HttpRequest.newBuilder(URI.create(endpoint))
                    .timeout(timeout)
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json")
                    .header("Authorization", "Bearer " + apiKey)
                    .POST(HttpRequest.BodyPublishers.ofString(gson.toJson(payload), StandardCharsets.UTF_8))
                    .build();
        } catch (IllegalArgumentException e) {
            throw new AgentException("无效的 API 地址: " + sanitize(endpoint));
        }

        HttpResponse<String> response;
        try {
            response = send(request, cancelled);
        } catch (IOException e) {
            throw new AgentException("请求失败: " + sanitize(e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AgentException("请求已取消");
        }

        int status = response.statusCode();
        String body = response.body() == null ? "" : response.body();
        if (status < 200 || status >= 300) {
            String sanitized = sanitize(body);
            String snippet = sanitized.length() > 300 ? sanitized.substring(0, 300) : sanitized;
            throw new AgentException("API 错误 " + status + ": " + snippet);
        }

        try {
            return parseResponse(body, exposedToInternal);
        } catch (AgentException e) {
            throw e;
        } catch (JsonParseException e) {
            throw new AgentException("模型响应不是有效 JSON: " + sanitize(e.getMessage()));
        } catch (RuntimeException e) {
            throw new AgentException("无法解析模型响应: " + sanitize(e.getMessage()));
        }
    }

    private HttpResponse<String> send(HttpRequest request, AtomicBoolean cancelled)
            throws IOException, InterruptedException, AgentException {
        if (cancelled == null) {
            return httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        }
        CompletableFuture<HttpResponse<String>> future =
                httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        while (true) {
            if (isCancelled(cancelled)) {
                future.cancel(true);
                throw new AgentException("请求已取消");
            }
            try {
                return future.get(100, TimeUnit.MILLISECONDS);
            } catch (TimeoutException ignored) {
                // Keep polling cancellation.
            } catch (ExecutionException e) {
                Throwable cause = e.getCause();
                if (cause instanceof IOException io) {
                    throw io;
                }
                throw new AgentException("请求失败: " + sanitize(cause == null ? "unknown" : cause.getMessage()));
            } catch (InterruptedException e) {
                future.cancel(true);
                throw e;
            }
        }
    }

    private JsonArray buildMessages(List<AgentMessage> messages) throws AgentException {
        JsonArray array = new JsonArray();
        if (messages == null) {
            return array;
        }
        for (AgentMessage message : messages) {
            if (message == null) {
                continue;
            }
            JsonObject object = new JsonObject();
            object.addProperty("role", message.role().wireName());
            if (message.role() == AgentMessage.Role.USER && !message.imagePaths().isEmpty()) {
                JsonArray parts = new JsonArray();
                if (message.content() != null && !message.content().isBlank()) {
                    JsonObject text = new JsonObject();
                    text.addProperty("type", "text");
                    text.addProperty("text", message.content());
                    parts.add(text);
                }
                for (Path imagePath : message.imagePaths()) {
                    JsonObject image = new JsonObject();
                    image.addProperty("type", "image_url");
                    JsonObject imageUrl = new JsonObject();
                    imageUrl.addProperty("url", imageDataUrl(imagePath));
                    image.add("image_url", imageUrl);
                    parts.add(image);
                }
                object.add("content", parts);
            } else if (message.role() == AgentMessage.Role.TOOL) {
                object.addProperty("tool_call_id", message.toolCallId() == null ? "" : message.toolCallId());
                object.addProperty("content", message.content() == null ? "" : message.content());
            } else if (message.role() == AgentMessage.Role.ASSISTANT && !message.toolCalls().isEmpty()) {
                if (message.content() == null) {
                    object.add("content", JsonNull.INSTANCE);
                } else {
                    object.addProperty("content", message.content());
                }
                JsonArray calls = new JsonArray();
                for (ToolCall call : message.toolCalls()) {
                    JsonObject callObject = new JsonObject();
                    callObject.addProperty("id", call.id());
                    callObject.addProperty("type", "function");
                    JsonObject function = new JsonObject();
                    function.addProperty("name", sanitizeToolName(call.name()));
                    function.addProperty("arguments", call.argumentsJson() == null ? "{}" : call.argumentsJson());
                    callObject.add("function", function);
                    calls.add(callObject);
                }
                object.add("tool_calls", calls);
            } else {
                object.addProperty("content", message.content() == null ? "" : message.content());
            }
            array.add(object);
        }
        return array;
    }

    private JsonArray buildTools(List<ToolSchema> tools, java.util.Map<String, String> exposedToInternal) {
        JsonArray array = new JsonArray();
        for (ToolSchema tool : tools) {
            if (tool == null) {
                continue;
            }
            String exposed = sanitizeToolName(tool.name());
            exposedToInternal.put(exposed, tool.name());
            JsonObject wrapper = new JsonObject();
            wrapper.addProperty("type", "function");
            JsonObject function = new JsonObject();
            function.addProperty("name", exposed);
            function.addProperty("description", tool.description() == null ? "" : tool.description());
            function.add("parameters", tool.parameters() == null ? new JsonObject() : tool.parameters());
            wrapper.add("function", function);
            array.add(wrapper);
        }
        return array;
    }

    private static String sanitizeToolName(String name) {
        String value = name == null ? "tool" : name.replaceAll("[^A-Za-z0-9_-]", "_");
        return value.isEmpty() ? "tool" : value;
    }

    private ModelResponse parseResponse(String body, java.util.Map<String, String> exposedToInternal) throws AgentException {
        JsonElement rootElement = JsonParser.parseString(body);
        if (rootElement == null || !rootElement.isJsonObject()) {
            throw new AgentException("模型响应不是 JSON 对象");
        }
        JsonObject root = rootElement.getAsJsonObject();
        if (!root.has("choices") || !root.get("choices").isJsonArray() || root.getAsJsonArray("choices").isEmpty()) {
            throw new AgentException("模型响应缺少 choices");
        }
        JsonElement choiceElement = root.getAsJsonArray("choices").get(0);
        if (!choiceElement.isJsonObject() || !choiceElement.getAsJsonObject().has("message")) {
            throw new AgentException("模型响应缺少 message");
        }
        JsonObject message = choiceElement.getAsJsonObject().getAsJsonObject("message");
        String content = null;
        if (message.has("content") && !message.get("content").isJsonNull()) {
            JsonElement contentElement = message.get("content");
            content = contentElement.isJsonPrimitive() ? contentElement.getAsString() : contentElement.toString();
        }
        List<ToolCall> calls = new ArrayList<>();
        if (message.has("tool_calls") && message.get("tool_calls").isJsonArray()) {
            for (JsonElement element : message.getAsJsonArray("tool_calls")) {
                if (!element.isJsonObject()) {
                    continue;
                }
                JsonObject callObject = element.getAsJsonObject();
                String id = callObject.has("id") ? callObject.get("id").getAsString() : "";
                String name = "";
                String arguments = "{}";
                if (callObject.has("function") && callObject.get("function").isJsonObject()) {
                    JsonObject function = callObject.getAsJsonObject("function");
                    if (function.has("name") && !function.get("name").isJsonNull()) {
                        name = function.get("name").getAsString();
                    }
                    if (function.has("arguments") && !function.get("arguments").isJsonNull()) {
                        JsonElement args = function.get("arguments");
                        arguments = args.isJsonPrimitive() ? args.getAsString() : args.toString();
                    }
                }
                String internalName = exposedToInternal.getOrDefault(name, name);
                calls.add(new ToolCall(id, internalName, arguments));
            }
        }
        return new ModelResponse(content, calls, parseUsage(root));
    }

    private static TokenUsage parseUsage(JsonObject root) {
        if (!root.has("usage") || !root.get("usage").isJsonObject()) {
            return TokenUsage.ZERO;
        }
        JsonObject usage = root.getAsJsonObject("usage");
        int prompt = intOr(usage, "prompt_tokens", 0);
        int completion = intOr(usage, "completion_tokens", 0);
        int hit = -1;
        if (usage.has("prompt_cache_hit_tokens")) {
            hit = intOr(usage, "prompt_cache_hit_tokens", 0);
        } else if (usage.has("prompt_tokens_details") && usage.get("prompt_tokens_details").isJsonObject()) {
            hit = intOr(usage.getAsJsonObject("prompt_tokens_details"), "cached_tokens", 0);
        }
        if (hit < 0) {
            hit = 0;
        }
        int miss = -1;
        if (usage.has("prompt_cache_miss_tokens")) {
            miss = intOr(usage, "prompt_cache_miss_tokens", -1);
        }
        if (miss < 0) {
            miss = Math.max(0, prompt - hit);
        }
        return new TokenUsage(prompt, completion, hit, miss);
    }

    private static int intOr(JsonObject object, String key, int fallback) {
        if (!object.has(key) || object.get(key).isJsonNull()) {
            return fallback;
        }
        try {
            return object.get(key).getAsInt();
        } catch (RuntimeException e) {
            return fallback;
        }
    }

    private String imageDataUrl(Path path) throws AgentException {
        byte[] bytes;
        try {
            bytes = Files.readAllBytes(path);
        } catch (IOException | RuntimeException e) {
            throw new AgentException("无法读取截图: " + sanitize(e.getMessage()));
        }
        String name = path.getFileName() == null ? "" : path.getFileName().toString().toLowerCase(Locale.ROOT);
        String mime = name.endsWith(".jpg") || name.endsWith(".jpeg") ? "image/jpeg"
                : name.endsWith(".webp") ? "image/webp"
                : name.endsWith(".gif") ? "image/gif" : "image/png";
        return "data:" + mime + ";base64," + Base64.getEncoder().encodeToString(bytes);
    }

    private String sanitize(String value) {
        if (value == null) {
            return "";
        }
        String redacted = SecretRedactor.redact(value, currentApiKey());
        return redacted.length() > 500 ? redacted.substring(0, 500) : redacted;
    }

    private static boolean isCancelled(AtomicBoolean cancelled) {
        return cancelled != null && cancelled.get();
    }
}
