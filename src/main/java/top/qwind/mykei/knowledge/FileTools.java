package top.qwind.mykei.knowledge;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import top.qwind.mykei.config.SecretRedactor;

public final class FileTools {
    private static final Pattern SECRET_LINE = Pattern.compile(
            "(?im)(\"?[A-Za-z0-9_.-]*(?:api[_-]?key|apikey|authorization|private[_-]?key|access[_-]?key"
                    + "|token|secret|password|passwd|credential)[A-Za-z0-9_.-]*\"?\\s*[:=]\\s*"
                    + "|[\"']?key[\"']?\\s*[:=]\\s*)"
                    + "(\"(?:[^\"\\\\]|\\\\.)*\"|'[^']*'|[^\\r\\n#,\\}]*)"
                    + "|(?i)\\b(?:bearer|basic)\\s+[A-Za-z0-9._~+/=-]{8,}");

    private FileTools() {
    }

    public static Path safeResolve(Path root, String relative) {
        if (root == null) {
            throw new IllegalArgumentException("Root directory is missing");
        }
        if (relative == null || relative.isBlank()) {
            throw new IllegalArgumentException("Path must not be empty");
        }
        Path rel;
        try {
            rel = Path.of(relative);
        } catch (InvalidPathException e) {
            throw new IllegalArgumentException("Invalid path");
        }
        if (rel.isAbsolute()) {
            throw new IllegalArgumentException("Absolute paths are not allowed");
        }
        Path base = root.toAbsolutePath().normalize();
        Path candidate = base.resolve(rel).normalize();
        if (!candidate.startsWith(base) || candidate.equals(base)) {
            throw new IllegalArgumentException("Path escapes root");
        }
        try {
            if (Files.exists(candidate)) {
                Path realRoot = Files.exists(base) ? base.toRealPath() : base;
                Path realCandidate = candidate.toRealPath();
                if (!realCandidate.startsWith(realRoot)) {
                    throw new IllegalArgumentException("Path escapes root");
                }
            }
        } catch (IOException e) {
            throw new IllegalArgumentException("Cannot resolve path", e);
        }
        return candidate;
    }

    public static String tail(Path file, int lines, int maxChars) throws IOException {
        int limit = Math.max(1, lines);
        Deque<String> queue = new ArrayDeque<>();
        try (Stream<String> stream = Files.lines(file, StandardCharsets.UTF_8)) {
            stream.forEach(line -> {
                queue.addLast(line);
                if (queue.size() > limit) {
                    queue.removeFirst();
                }
            });
        }
        String joined = String.join("\n", queue);
        if (maxChars > 0 && joined.length() > maxChars) {
            joined = joined.substring(joined.length() - maxChars);
        }
        return joined;
    }

    public static List<String> search(Path file, String query, int limit) throws IOException {
        String needle = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        if (needle.isEmpty() || limit <= 0) {
            return List.of();
        }
        Deque<String> hits = new ArrayDeque<>();
        try (Stream<String> stream = Files.lines(file, StandardCharsets.UTF_8)) {
            stream.forEach(line -> {
                if (line.toLowerCase(Locale.ROOT).contains(needle)) {
                    hits.addLast(line);
                    if (hits.size() > limit) {
                        hits.removeFirst();
                    }
                }
            });
        }
        return new ArrayList<>(hits);
    }

    public static String readLimited(Path file, int maxChars) throws IOException {
        String content = Files.readString(file, StandardCharsets.UTF_8);
        if (maxChars >= 0 && content.length() > maxChars) {
            return content.substring(0, maxChars);
        }
        return content;
    }

    public static boolean containsSensitiveData(String text) {
        if (text == null || text.isEmpty()) {
            return false;
        }
        return SECRET_LINE.matcher(text).find();
    }

    public static String redactConfigText(String text, String apiKey) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        String result = SecretRedactor.redact(text, apiKey);
        Matcher matcher = SECRET_LINE.matcher(result);
        StringBuffer buffer = new StringBuffer();
        while (matcher.find()) {
            matcher.appendReplacement(buffer, Matcher.quoteReplacement(matcher.group(1) + "\"***\""));
        }
        matcher.appendTail(buffer);
        return buffer.toString();
    }
}
