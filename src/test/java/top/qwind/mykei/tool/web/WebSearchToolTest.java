package top.qwind.mykei.tool.web;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonObject;
import com.sun.net.httpserver.HttpServer;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import top.qwind.mykei.tool.ConfirmationHandler;
import top.qwind.mykei.tool.ConfirmationResult;
import top.qwind.mykei.tool.PermissionLevel;
import top.qwind.mykei.tool.ToolRegistry;
import top.qwind.mykei.tool.ToolResult;
import top.qwind.mykei.web.WebSearchClient;

class WebSearchToolTest {
    private HttpServer server;

    @AfterEach
    void stop() {
        if (server != null) {
            server.stop(0);
        }
    }

    private String start(int status, String body, AtomicReference<String> rawQuery, AtomicInteger hits) throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/search", exchange -> {
            hits.incrementAndGet();
            rawQuery.set(exchange.getRequestURI().getRawQuery());
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "text/html; charset=utf-8");
            exchange.sendResponseHeaders(status, bytes.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(bytes);
            }
        });
        server.start();
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    private static JsonObject args(String query, Integer limit) {
        JsonObject object = new JsonObject();
        if (query != null) {
            object.addProperty("query", query);
        }
        if (limit != null) {
            object.addProperty("limit", limit);
        }
        return object;
    }

    private static final String RESULTS = """
            <html><body><li class="b_algo"><h2><a href="https://a.example">Result A</a></h2><p>snippet A</p></li>
            <li class="b_algo"><h2><a href="https://b.example">Result B</a></h2><p>snippet B</p></li>
            <li class="b_algo"><h2><a href="https://c.example">Result C</a></h2><p>snippet C</p></li></body></html>
            """;

    @Test
    void toolRequiresConfirmationAndEncodesQuery(@TempDir Path audit) throws Exception {
        AtomicReference<String> rawQuery = new AtomicReference<>();
        AtomicInteger hits = new AtomicInteger();
        String base = start(200, RESULTS, rawQuery, hits);
        WebSearchTool tool = new WebSearchTool(new WebSearchClient(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build()),
                base + "/search?q=%s", 5);
        assertEquals("web.search", tool.name());
        assertEquals(PermissionLevel.OBSERVE, tool.permission());
        assertTrue(tool.requiresConfirmation());
        assertEquals("object", tool.inputSchema().get("type").getAsString());

        ToolRegistry registry = new ToolRegistry(audit, (n, a, s) -> CompletableFuture.completedFuture(ConfirmationResult.ALLOW_ONCE), 8000);
        registry.register(tool);
        ToolResult result = registry.execute("web.search", args("iron ingot", 2), PermissionLevel.OBSERVE);
        assertTrue(result.ok(), result.error());
        assertEquals(1, hits.get());
        String decoded = URLDecoder.decode(rawQuery.get(), StandardCharsets.UTF_8);
        assertTrue(decoded.contains("q=iron ingot"), decoded);
        JsonObject data = result.data().getAsJsonObject();
        assertEquals(2, data.getAsJsonArray("results").size());
        assertEquals("Result A", data.getAsJsonArray("results").get(0).getAsJsonObject().get("title").getAsString());
    }

    @Test
    void deniedConfirmationNeverSendsRequest(@TempDir Path audit) throws Exception {
        AtomicInteger hits = new AtomicInteger();
        String base = start(200, RESULTS, new AtomicReference<>(), hits);
        WebSearchTool tool = new WebSearchTool(new WebSearchClient(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build()),
                base + "/search?q=%s", 5);
        ToolRegistry registry = new ToolRegistry(audit, (n, a, s) -> CompletableFuture.completedFuture(ConfirmationResult.DENY), 8000);
        registry.register(tool);
        ToolResult result = registry.execute("web.search", args("minecraft", null), PermissionLevel.OBSERVE);
        assertFalse(result.ok());
        assertEquals(0, hits.get());
    }

    @Test
    void configuredMaxResultsCapsModelRequestedLimit() throws Exception {
        AtomicInteger hits = new AtomicInteger();
        String base = start(200, RESULTS, new AtomicReference<>(), hits);
        WebSearchTool tool = new WebSearchTool(new WebSearchClient(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build()),
                base + "/search?q=%s", 1);
        ToolResult result = tool.execute(args("iron", 5));
        assertTrue(result.ok(), result.error());
        assertEquals(1, result.data().getAsJsonObject().getAsJsonArray("results").size());
    }

    @Test
    void handlesBadInputsHttpErrorsAndBadTemplate(@TempDir Path audit) throws Exception {
        AtomicReference<String> rawQuery = new AtomicReference<>();
        AtomicInteger hits = new AtomicInteger();
        String base = start(500, "boom", rawQuery, hits);
        WebSearchClient client = new WebSearchClient(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());
        WebSearchTool tool = new WebSearchTool(client, base + "/search?q=%s", 5);
        assertFalse(tool.execute(args("  ", null)).ok());
        ToolResult error = tool.execute(args("iron", null));
        assertFalse(error.ok());
        assertTrue(error.error().contains("500"));
        assertFalse(new WebSearchTool(client, base + "/search", 5).execute(args("iron", null)).ok());
    }
}
