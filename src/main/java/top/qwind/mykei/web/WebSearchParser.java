package top.qwind.mykei.web;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class WebSearchParser {
    private static final Pattern BLOCK = Pattern.compile(
            "<li[^>]*class=\"[^\"]*b_algo[^\"]*\"[^>]*>(.*?)</li>",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern LINK = Pattern.compile(
            "<h2[^>]*>\\s*<a[^>]*href=\"([^\"]+)\"[^>]*>(.*?)</a>",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern SNIPPET = Pattern.compile(
            "<p[^>]*>(.*?)</p>",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern ENTITY = Pattern.compile("&(#x[0-9a-fA-F]+|#\\d+|[a-zA-Z]+);");

    private WebSearchParser() {
    }

    public static List<SearchResult> parse(String html, int limit) {
        if (html == null || html.isEmpty() || limit <= 0) {
            return List.of();
        }
        Matcher blocks = BLOCK.matcher(html);
        List<SearchResult> results = new ArrayList<>();
        while (blocks.find() && results.size() < limit) {
            String block = blocks.group(1);
            Matcher link = LINK.matcher(block);
            if (!link.find()) {
                continue;
            }
            String url = decode(link.group(1)).trim();
            String title = clean(link.group(2));
            if (title.isEmpty() || url.isEmpty()) {
                continue;
            }
            String snippet = "";
            Matcher snippetMatcher = SNIPPET.matcher(block);
            if (snippetMatcher.find()) {
                snippet = clean(snippetMatcher.group(1));
            }
            results.add(new SearchResult(title, url, snippet));
        }
        return results;
    }

    private static String clean(String html) {
        String noTags = html.replaceAll("(?is)<[^>]+>", " ");
        return decode(noTags).replaceAll("\\s+", " ").trim();
    }

    private static String decode(String text) {
        Matcher matcher = ENTITY.matcher(text);
        StringBuilder out = new StringBuilder();
        while (matcher.find()) {
            String entity = matcher.group(1);
            String replacement;
            if (entity.startsWith("#x") || entity.startsWith("#X")) {
                replacement = codePoint(entity.substring(2), 16, matcher.group());
            } else if (entity.startsWith("#")) {
                replacement = codePoint(entity.substring(1), 10, matcher.group());
            } else {
                replacement = switch (entity.toLowerCase()) {
                    case "amp" -> "&";
                    case "lt" -> "<";
                    case "gt" -> ">";
                    case "quot" -> "\"";
                    case "apos" -> "'";
                    case "nbsp" -> " ";
                    default -> matcher.group();
                };
            }
            matcher.appendReplacement(out, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(out);
        return out.toString();
    }

    private static String codePoint(String digits, int radix, String fallback) {
        try {
            int cp = Integer.parseInt(digits, radix);
            return new String(Character.toChars(cp));
        } catch (RuntimeException e) {
            return fallback;
        }
    }
}
