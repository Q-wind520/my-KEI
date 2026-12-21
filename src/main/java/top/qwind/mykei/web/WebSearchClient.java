package top.qwind.mykei.web;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import top.qwind.mykei.agent.AgentException;
import top.qwind.mykei.knowledge.SearchUtils;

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
        int limit = Math.max(1, Math.min(10, maxResults));
        String encoded = URLEncoder.encode(q, StandardCharsets.UTF_8);
        AgentException lastError = null;
        boolean sawIrrelevant = false;

        for (String template : candidateTemplates(urlTemplate)) {
            String url = template.replace("%s", encoded);
            URI uri;
            try {
                uri = URI.create(url);
            } catch (IllegalArgumentException e) {
                lastError = new AgentException("无效的网络搜索地址");
                continue;
            }
            try {
                String body = fetch(uri);
                List<SearchResult> parsed = WebSearchParser.parseAny(body, limit);
                if (parsed.isEmpty()) {
                    continue;
                }
                List<SearchResult> relevant = filterRelevant(parsed, q);
                if (!relevant.isEmpty()) {
                    return relevant;
                }
                sawIrrelevant = true;
            } catch (AgentException e) {
                lastError = e;
            }
        }

        if (sawIrrelevant) {
            throw new AgentException("网络搜索返回的结果与查询无关，请换用更具体的关键词重试");
        }
        if (lastError != null) {
            throw lastError;
        }
        throw new AgentException("网络搜索没有返回结果");
    }

    private String fetch(URI uri) throws AgentException {
        HttpRequest request;
        try {
            request = HttpRequest.newBuilder(uri)
                    .timeout(timeout)
                    .header("User-Agent", USER_AGENT)
                    .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,text/xml;q=0.8")
                    .header("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.8")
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
        return response.body() == null ? "" : response.body();
    }

    private static List<String> candidateTemplates(String template) {
        LinkedHashSet<String> candidates = new LinkedHashSet<>();
        candidates.add(template);
        if (!template.toLowerCase(Locale.ROOT).contains("bing.com/search")) {
            return new ArrayList<>(candidates);
        }
        addRssVariant(candidates, template);
        String alternateHost = template.contains("cn.bing.com")
                ? template.replace("cn.bing.com", "www.bing.com")
                : template.replace("www.bing.com", "cn.bing.com");
        addRssVariant(candidates, alternateHost);
        return new ArrayList<>(candidates);
    }

    private static void addRssVariant(LinkedHashSet<String> candidates, String template) {
        if (template.contains("format=rss")) {
            candidates.add(template);
            return;
        }
        String rss = template.contains("?")
                ? template.replaceFirst("\\?", "?format=rss&")
                : template + "?format=rss";
        candidates.add(rss);
    }

    static List<SearchResult> filterRelevant(List<SearchResult> results, String query) {
        List<String> tokens = new ArrayList<>();
        for (String token : SearchUtils.tokens(query)) {
            boolean ascii = token.codePoints().allMatch(cp -> cp < 128);
            if (!ascii || token.length() >= 3) {
                tokens.add(token);
            }
        }
        if (tokens.isEmpty()) {
            tokens.addAll(SearchUtils.tokens(query));
        }
        if (tokens.isEmpty()) {
            return results;
        }
        List<SearchResult> relevant = new ArrayList<>();
        for (SearchResult result : results) {
            String haystack = SearchUtils.normalize(
                    (result.title() == null ? "" : result.title()) + " "
                            + (result.snippet() == null ? "" : result.snippet()));
            for (String token : tokens) {
                if (!token.isEmpty() && haystack.contains(token)) {
                    relevant.add(result);
                    break;
                }
            }
        }
        return relevant;
    }
}
