package top.qwind.mykei.web;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import top.qwind.mykei.agent.AgentException;

public final class WebSearchClient {
    private static final String USER_AGENT =
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120 Safari/537.36";
    private final HttpClient client;
    private final Duration timeout;

    public WebSearchClient(HttpClient client) {
        this(client, Duration.ofSeconds(15));
    }

    public WebSearchClient(HttpClient client, Duration timeout) {
        this.client = client;
        this.timeout = timeout == null ? Duration.ofSeconds(15) : timeout;
    }

    public List<SearchResult> search(String urlTemplate, String query, int maxResults) throws AgentException {
        String q = query == null ? "" : query.trim();
        if (q.isEmpty()) {
            return List.of();
        }
        if (urlTemplate == null || !urlTemplate.contains("%s")) {
            throw new AgentException("webSearchUrl 必须包含 %s 占位符");
        }
        String encoded = URLEncoder.encode(q, StandardCharsets.UTF_8);
        URI uri;
        try {
            uri = URI.create(urlTemplate.replace("%s", encoded));
        } catch (IllegalArgumentException e) {
            throw new AgentException("无效的网络搜索地址");
        }
        HttpRequest request;
        try {
            request = HttpRequest.newBuilder(uri)
                    .timeout(timeout)
                    .header("User-Agent", USER_AGENT)
                    .header("Accept", "text/html,application/xhtml+xml")
                    .GET()
                    .build();
        } catch (IllegalArgumentException e) {
            throw new AgentException("无效的网络搜索地址");
        }
        HttpResponse<String> response;
        try {
            response = client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new AgentException("网络搜索失败: " + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AgentException("网络搜索已取消");
        }
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new AgentException("网络搜索失败 HTTP " + response.statusCode());
        }
        return WebSearchParser.parse(response.body(), Math.max(1, Math.min(10, maxResults)));
    }
}
