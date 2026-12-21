package top.qwind.mykei.agent;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class OpenAiClientTest {
    private HttpServer server;

    @AfterEach
    void stopServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    private String startServer(int status, String responseBody, AtomicReference<String> bodyRef,
                               AtomicReference<String> authRef, AtomicInteger hits) throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            hits.incrementAndGet();
            bodyRef.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            authRef.set(exchange.getRequestHeaders().getFirst("Authorization"));
            byte[] bytes = responseBody.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(bytes);
            }
        });
        server.start();
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @Test
    void parsesToolCallAndSendsToolsInRequest() throws Exception {
        String reply = """
                {"choices":[{"message":{"role":"assistant","content":null,"tool_calls":[
                  {"id":"call_1","type":"function","function":{"name":"player.state","arguments":"{\\"a\\":1}"}}
                ]},"finish_reason":"tool_calls"}]}
                """;
        AtomicReference<String> body = new AtomicReference<>();
        AtomicReference<String> auth = new AtomicReference<>();
        AtomicInteger hits = new AtomicInteger();
        String base = startServer(200, reply, body, auth, hits);
        Gson gson = new Gson();
        OpenAiClient client = new OpenAiClient(base + "/", "sk-secret", "deepseek-flash", Duration.ofSeconds(5), gson);
        JsonObject schema = new JsonObject();
        schema.addProperty("type", "object");
        ModelResponse response = client.complete(
                List.of(AgentMessage.system("sys"), AgentMessage.user("hello")),
                List.of(new ToolSchema("player.state", "state", schema)),
                new AtomicBoolean(false));

        assertNull(response.content());
        assertEquals(1, response.toolCalls().size());
        ToolCall call = response.toolCalls().get(0);
        assertEquals("call_1", call.id());
        assertEquals("player.state", call.name());
        assertEquals("{\"a\":1}", call.argumentsJson());

        assertEquals(1, hits.get());
        assertEquals("Bearer sk-secret", auth.get());
        JsonObject request = JsonParser.parseString(body.get()).getAsJsonObject();
        assertEquals("deepseek-flash", request.get("model").getAsString());
        assertEquals("hello", request.getAsJsonArray("messages").get(1).getAsJsonObject().get("content").getAsString());
        JsonObject tool = request.getAsJsonArray("tools").get(0).getAsJsonObject();
        assertEquals("function", tool.get("type").getAsString());
        assertEquals("player_state", tool.getAsJsonObject("function").get("name").getAsString());
    }

    @Test
    void parsesPlainContentAndDoesNotDuplicatePath() throws Exception {
        AtomicReference<String> body = new AtomicReference<>();
        AtomicReference<String> auth = new AtomicReference<>();
        AtomicInteger hits = new AtomicInteger();
        String base = startServer(200, "{\"choices\":[{\"message\":{\"role\":\"assistant\",\"content\":\"hello\"}}]}",
                body, auth, hits);
        OpenAiClient client = new OpenAiClient(base + "/v1/chat/completions", "k", "m", Duration.ofSeconds(5), new Gson());
        ModelResponse response = client.complete(List.of(AgentMessage.user("hi")), List.of(), new AtomicBoolean(false));
        assertEquals("hello", response.content());
        assertTrue(response.toolCalls().isEmpty());
        assertEquals(1, hits.get());
    }

    @Test
    void sendsAttachedImagesAsOpenAiContentParts(@TempDir Path dir) throws Exception {
        byte[] imageBytes = new byte[]{(byte) 0x89, 'P', 'N', 'G', 1, 2, 3};
        Path image = dir.resolve("screen.png");
        Files.write(image, imageBytes);
        AtomicReference<String> body = new AtomicReference<>();
        String base = startServer(200, "{\"choices\":[{\"message\":{\"role\":\"assistant\",\"content\":\"seen\"}}]}",
                body, new AtomicReference<>(), new AtomicInteger());
        OpenAiClient client = new OpenAiClient(base, "key", "m", Duration.ofSeconds(5), new Gson());
        ModelResponse response = client.complete(
                List.of(AgentMessage.userWithImages("look at this", List.of(image))),
                List.of(), new AtomicBoolean(false));
        assertEquals("seen", response.content());
        JsonObject message = JsonParser.parseString(body.get()).getAsJsonObject()
                .getAsJsonArray("messages").get(0).getAsJsonObject();
        assertEquals("user", message.get("role").getAsString());
        JsonArray parts = message.getAsJsonArray("content");
        assertEquals(2, parts.size());
        assertEquals("look at this", parts.get(0).getAsJsonObject().get("text").getAsString());
        JsonObject imagePart = parts.get(1).getAsJsonObject();
        assertEquals("image_url", imagePart.get("type").getAsString());
        String url = imagePart.getAsJsonObject("image_url").get("url").getAsString();
        assertEquals("data:image/png;base64," + Base64.getEncoder().encodeToString(imageBytes), url);
    }

    @Test
    void rereadsEndpointKeyAndModelForEachRequest() throws Exception {
        AtomicReference<String> body = new AtomicReference<>();
        AtomicReference<String> auth = new AtomicReference<>();
        String base = startServer(200, "{\"choices\":[{\"message\":{\"role\":\"assistant\",\"content\":\"ok\"}}]}",
                body, auth, new AtomicInteger());
        AtomicReference<String> url = new AtomicReference<>(base);
        AtomicReference<String> key = new AtomicReference<>("key-one");
        AtomicReference<String> model = new AtomicReference<>("model-one");
        OpenAiClient client = new OpenAiClient(url::get, key::get, model::get, Duration.ofSeconds(5), new Gson());
        client.complete(List.of(AgentMessage.user("hi")), List.of(), new AtomicBoolean(false));
        assertEquals("Bearer key-one", auth.get());
        assertEquals("model-one", JsonParser.parseString(body.get()).getAsJsonObject().get("model").getAsString());

        key.set("key-two");
        model.set("model-two");
        client.complete(List.of(AgentMessage.user("hi")), List.of(), new AtomicBoolean(false));
        assertEquals("Bearer key-two", auth.get());
        assertEquals("model-two", JsonParser.parseString(body.get()).getAsJsonObject().get("model").getAsString());
    }

    @Test
    void redactsApiKeyFromHttpErrors() throws Exception {
        String base = startServer(401, "{\"error\":\"invalid key sk-secret-123\"}",
                new AtomicReference<>(), new AtomicReference<>(), new AtomicInteger());
        OpenAiClient client = new OpenAiClient(base, "sk-secret-123", "m", Duration.ofSeconds(5), new Gson());
        AgentException ex = assertThrows(AgentException.class,
                () -> client.complete(List.of(AgentMessage.user("hi")), List.of(), new AtomicBoolean(false)));
        assertTrue(ex.getMessage().contains("401"));
        assertFalse(ex.getMessage().contains("sk-secret-123"));
        assertTrue(ex.getMessage().contains("***"));
    }

    @Test
    void blankKeyFailsWithoutNetworkRequest() {
        AtomicInteger hits = new AtomicInteger();
        server = null;
        OpenAiClient client = new OpenAiClient("http://127.0.0.1:1", "", "m", Duration.ofSeconds(1), new Gson());
        AgentException ex = assertThrows(AgentException.class,
                () -> client.complete(List.of(AgentMessage.user("hi")), List.of(), new AtomicBoolean(false)));
        assertTrue(ex.getMessage().contains("API Key") || ex.getMessage().contains("apiKey"));
        assertEquals(0, hits.get());
    }

    @Test
    void malformedResponseFailsCleanly() throws Exception {
        String base = startServer(200, "not json", new AtomicReference<>(), new AtomicReference<>(), new AtomicInteger());
        OpenAiClient client = new OpenAiClient(base, "key", "m", Duration.ofSeconds(5), new Gson());
        AgentException ex = assertThrows(AgentException.class,
                () -> client.complete(List.of(AgentMessage.user("hi")), List.of(), new AtomicBoolean(false)));
        assertTrue(ex.getMessage().toLowerCase().contains("json") || ex.getMessage().contains("响应"));
    }

    @Test
    void parsesUsageTokensAndCacheHitTokens() throws Exception {
        String reply = """
                {"choices":[{"message":{"role":"assistant","content":"hi"}}],
                 "usage":{"prompt_tokens":120,"completion_tokens":30,"prompt_cache_hit_tokens":100,"prompt_cache_miss_tokens":20}}
                """;
        String base = startServer(200, reply, new AtomicReference<>(), new AtomicReference<>(), new AtomicInteger());
        OpenAiClient client = new OpenAiClient(base, "key", "m", Duration.ofSeconds(5), new Gson());
        ModelResponse response = client.complete(List.of(AgentMessage.user("hi")), List.of(), new AtomicBoolean(false));
        assertEquals(120, response.usage().promptTokens());
        assertEquals(30, response.usage().completionTokens());
        assertEquals(100, response.usage().cacheHitTokens());
        assertEquals(20, response.usage().cacheMissTokens());
    }

    @Test
    void parsesOpenAiCachedTokensDetailsAsFallback() throws Exception {
        String reply = """
                {"choices":[{"message":{"role":"assistant","content":"hi"}}],
                 "usage":{"prompt_tokens":80,"completion_tokens":10,"prompt_tokens_details":{"cached_tokens":60}}}
                """;
        String base = startServer(200, reply, new AtomicReference<>(), new AtomicReference<>(), new AtomicInteger());
        OpenAiClient client = new OpenAiClient(base, "key", "m", Duration.ofSeconds(5), new Gson());
        ModelResponse response = client.complete(List.of(AgentMessage.user("hi")), List.of(), new AtomicBoolean(false));
        assertEquals(80, response.usage().promptTokens());
        assertEquals(10, response.usage().completionTokens());
        assertEquals(60, response.usage().cacheHitTokens());
        assertEquals(20, response.usage().cacheMissTokens());
    }

    @Test
    void sanitizesDottedToolNamesForOpenAiCompatibility() throws Exception {
        String reply = """
                {"choices":[{"message":{"role":"assistant","content":null,"tool_calls":[
                  {"id":"call_1","type":"function","function":{"name":"player_state","arguments":"{}"}}
                ]}}]}
                """;
        AtomicReference<String> body = new AtomicReference<>();
        String base = startServer(200, reply, body, new AtomicReference<>(), new AtomicInteger());
        OpenAiClient client = new OpenAiClient(base, "key", "m", Duration.ofSeconds(5), new Gson());
        JsonObject schema = new JsonObject();
        schema.addProperty("type", "object");
        ModelResponse response = client.complete(List.of(AgentMessage.user("hi")),
                List.of(new ToolSchema("player.state", "state", schema)), new AtomicBoolean(false));
        JsonObject request = JsonParser.parseString(body.get()).getAsJsonObject();
        String sentName = request.getAsJsonArray("tools").get(0).getAsJsonObject().getAsJsonObject("function")
                .get("name").getAsString();
        assertTrue(sentName.matches("^[a-zA-Z0-9_-]+$"), sentName);
        assertEquals("player_state", sentName);
        assertEquals("player.state", response.toolCalls().get(0).name());
    }

    @Test
    void redactsKeyStraddlingErrorTruncationBoundary() throws Exception {
        String body = "{\"error\":\"" + "x".repeat(285) + "sk-secret-123\"}";
        String base = startServer(401, body, new AtomicReference<>(), new AtomicReference<>(), new AtomicInteger());
        OpenAiClient client = new OpenAiClient(base, "sk-secret-123", "m", Duration.ofSeconds(5), new Gson());
        AgentException ex = assertThrows(AgentException.class,
                () -> client.complete(List.of(AgentMessage.user("hi")), List.of(), new AtomicBoolean(false)));
        assertFalse(ex.getMessage().contains("sk-secret"));
        assertFalse(ex.getMessage().contains("sk-sec"));
        assertTrue(ex.getMessage().contains("***"));
    }

    @Test
    void sanitizesToolNamesInAssistantToolCallHistory() throws Exception {
        AtomicReference<String> body = new AtomicReference<>();
        String base = startServer(200, "{\"choices\":[{\"message\":{\"role\":\"assistant\",\"content\":\"ok\"}}]}",
                body, new AtomicReference<>(), new AtomicInteger());
        OpenAiClient client = new OpenAiClient(base, "key", "m", Duration.ofSeconds(5), new Gson());
        List<AgentMessage> history = List.of(
                AgentMessage.user("hi"),
                AgentMessage.assistantToolCalls("", List.of(new ToolCall("call_1", "player.state", "{}"))),
                AgentMessage.tool("call_1", "player.state", "{\"ok\":true}"));
        client.complete(history, List.of(), new AtomicBoolean(false));
        JsonObject request = JsonParser.parseString(body.get()).getAsJsonObject();
        JsonObject assistant = request.getAsJsonArray("messages").get(1).getAsJsonObject();
        String sentName = assistant.getAsJsonArray("tool_calls").get(0).getAsJsonObject()
                .getAsJsonObject("function").get("name").getAsString();
        assertEquals("player_state", sentName);
    }

    @Test
    void cancellationBeforeRequestThrowsWithoutNetwork() throws Exception {
        String base = startServer(200, "{\"choices\":[]}", new AtomicReference<>(), new AtomicReference<>(), new AtomicInteger());
        OpenAiClient client = new OpenAiClient(base, "key", "m", Duration.ofSeconds(5), new Gson());
        AtomicBoolean cancelled = new AtomicBoolean(true);
        AgentException ex = assertThrows(AgentException.class,
                () -> client.complete(List.of(AgentMessage.user("hi")), List.of(), cancelled));
        assertTrue(ex.getMessage().toLowerCase().contains("取消") || ex.getMessage().toLowerCase().contains("cancel"));
    }
}
