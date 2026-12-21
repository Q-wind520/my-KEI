package top.qwind.mykei.client;

import java.util.ArrayList;
import java.util.List;

/**
 * Small dependency-free Markdown parser for KEI OS chat rendering.
 * Supports headings, paragraphs, unordered/ordered lists, blockquotes, fenced
 * code blocks, horizontal rules, bold, italic, strikethrough, inline code and links.
 */
public final class MarkdownRenderer {
    public static final int COLOR_H1 = 0xFDA1A0;
    public static final int COLOR_H2 = 0xF5CE86;
    public static final int COLOR_H3 = 0xC9B6FF;
    public static final int COLOR_MUTED = 0xC9AEAF;
    public static final int COLOR_LINK = 0x8FB8FF;
    public static final int COLOR_CODE = 0x9ADCF0;

    public record StyleSpan(String text, boolean bold, boolean italic, boolean underline,
                            boolean strike, boolean code, int color) {
        public static StyleSpan plain(String text) {
            return new StyleSpan(text, false, false, false, false, false, -1);
        }
    }

    public record Line(List<StyleSpan> spans, boolean blank) {
        public static Line blankLine() {
            return new Line(List.of(), true);
        }
    }

    private MarkdownRenderer() {
    }

    public static List<Line> parse(String markdown) {
        List<Line> result = new ArrayList<>();
        if (markdown == null || markdown.isEmpty()) {
            return result;
        }
        String[] rawLines = markdown.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1);
        boolean inCode = false;
        boolean lastBlank = false;
        for (String raw : rawLines) {
            String trimmed = raw.trim();
            if (trimmed.startsWith("```")) {
                inCode = !inCode;
                continue;
            }
            if (inCode) {
                if (!raw.isEmpty()) {
                    result.add(new Line(List.of(new StyleSpan(raw, false, false, false, false, true, -1)), false));
                } else {
                    result.add(Line.blankLine());
                }
                lastBlank = raw.isEmpty();
                continue;
            }
            if (trimmed.isEmpty()) {
                if (!lastBlank) {
                    result.add(Line.blankLine());
                    lastBlank = true;
                }
                continue;
            }
            lastBlank = false;
            if (trimmed.matches("^(-{3,}|\\*{3,}|_{3,})$")) {
                result.add(new Line(List.of(new StyleSpan("────────────────", false, false, false, false, false,
                        COLOR_MUTED)), false));
                continue;
            }
            if (trimmed.startsWith("#")) {
                int level = 0;
                while (level < trimmed.length() && trimmed.charAt(level) == '#') {
                    level++;
                }
                if (level >= 1 && level <= 6 && level < trimmed.length() && Character.isWhitespace(trimmed.charAt(level))) {
                    int color = level == 1 ? COLOR_H1 : level == 2 ? COLOR_H2 : COLOR_H3;
                    List<StyleSpan> spans = parseInline(trimmed.substring(level + 1).trim());
                    List<StyleSpan> styled = new ArrayList<>();
                    for (StyleSpan span : spans) {
                        styled.add(new StyleSpan(span.text(), true, span.italic(), span.underline(), span.strike(),
                                span.code(), span.color() == -1 ? color : span.color()));
                    }
                    result.add(new Line(styled, false));
                    continue;
                }
            }
            if (trimmed.startsWith(">")) {
                String content = trimmed.length() > 1 ? trimmed.substring(1).trim() : "";
                List<StyleSpan> spans = new ArrayList<>();
                spans.add(new StyleSpan("│ ", false, false, false, false, false, COLOR_MUTED));
                for (StyleSpan span : parseInline(content)) {
                    spans.add(new StyleSpan(span.text(), span.bold(), true, span.underline(), span.strike(),
                            span.code(), span.color() == -1 ? COLOR_MUTED : span.color()));
                }
                result.add(new Line(spans, false));
                continue;
            }
            if (raw.matches("^\\s*[-*+]\\s+.*$")) {
                int prefixEnd = raw.indexOf(' ');
                String content = raw.substring(prefixEnd + 1);
                List<StyleSpan> spans = new ArrayList<>();
                spans.add(new StyleSpan("• ", true, false, false, false, false, COLOR_H1));
                spans.addAll(parseInline(content));
                result.add(new Line(spans, false));
                continue;
            }
            if (raw.matches("^\\s*\\d+[.)]\\s+.*$")) {
                int start = 0;
                while (start < raw.length() && (Character.isWhitespace(raw.charAt(start)) || Character.isDigit(raw.charAt(start))
                        || raw.charAt(start) == '.' || raw.charAt(start) == ')')) {
                    start++;
                }
                String marker = raw.substring(0, Math.min(start, raw.length())).trim();
                String content = start < raw.length() ? raw.substring(start).trim() : "";
                List<StyleSpan> spans = new ArrayList<>();
                spans.add(new StyleSpan(marker + " ", true, false, false, false, false, COLOR_H1));
                spans.addAll(parseInline(content));
                result.add(new Line(spans, false));
                continue;
            }
            result.add(new Line(parseInline(raw), false));
        }
        // Remove trailing blank lines caused by the final newline.
        while (!result.isEmpty() && result.get(result.size() - 1).blank()) {
            result.remove(result.size() - 1);
        }
        return result;
    }

    private static List<StyleSpan> parseInline(String text) {
        return parseInline(text, false, false, false, false, -1);
    }

    private static List<StyleSpan> parseInline(String text, boolean bold, boolean italic, boolean underline,
                                               boolean strike, int color) {
        List<StyleSpan> spans = new ArrayList<>();
        StringBuilder plain = new StringBuilder();
        int i = 0;
        while (i < text.length()) {
            char c = text.charAt(i);
            if (c == '`') {
                int end = text.indexOf('`', i + 1);
                if (end > i + 1) {
                    flush(spans, plain, bold, italic, underline, strike, false, color);
                    spans.add(new StyleSpan(text.substring(i + 1, end), bold, italic, underline, strike, true, color));
                    i = end + 1;
                    continue;
                }
            }
            if (c == '[') {
                int closeLabel = text.indexOf(']', i + 1);
                if (closeLabel > i + 1 && closeLabel + 1 < text.length() && text.charAt(closeLabel + 1) == '(') {
                    int closeUrl = text.indexOf(')', closeLabel + 2);
                    if (closeUrl > closeLabel + 1) {
                        flush(spans, plain, bold, italic, underline, strike, false, color);
                        String label = text.substring(i + 1, closeLabel);
                        String url = text.substring(closeLabel + 2, closeUrl).trim();
                        spans.addAll(parseInline(label, bold, italic, true, strike, COLOR_LINK));
                        if (!url.isEmpty() && !url.equals(label)) {
                            spans.add(new StyleSpan(" (" + url + ")", bold, italic, false, strike, false, COLOR_MUTED));
                        }
                        i = closeUrl + 1;
                        continue;
                    }
                }
            }
            if (c == '~' && i + 1 < text.length() && text.charAt(i + 1) == '~') {
                int end = text.indexOf("~~", i + 2);
                if (end > i + 2) {
                    flush(spans, plain, bold, italic, underline, strike, false, color);
                    spans.addAll(parseInline(text.substring(i + 2, end), bold, italic, underline, true, color));
                    i = end + 2;
                    continue;
                }
            }
            if (c == '*') {
                if (i + 1 < text.length() && text.charAt(i + 1) == '*') {
                    int end = text.indexOf("**", i + 2);
                    if (end > i + 2) {
                        flush(spans, plain, bold, italic, underline, strike, false, color);
                        spans.addAll(parseInline(text.substring(i + 2, end), true, italic, underline, strike, color));
                        i = end + 2;
                        continue;
                    }
                } else if (i + 1 < text.length() && !Character.isWhitespace(text.charAt(i + 1))) {
                    int end = findItalicEnd(text, i + 1);
                    if (end > i + 1) {
                        flush(spans, plain, bold, italic, underline, strike, false, color);
                        spans.addAll(parseInline(text.substring(i + 1, end), bold, true, underline, strike, color));
                        i = end + 1;
                        continue;
                    }
                }
            }
            plain.append(c);
            i++;
        }
        flush(spans, plain, bold, italic, underline, strike, false, color);
        return spans;
    }

    private static int findItalicEnd(String text, int from) {
        for (int i = from; i < text.length(); i++) {
            if (text.charAt(i) == '*') {
                if (i + 1 < text.length() && text.charAt(i + 1) == '*') {
                    i++;
                    continue;
                }
                if (!Character.isWhitespace(text.charAt(i - 1))) {
                    return i;
                }
            }
        }
        return -1;
    }

    private static void flush(List<StyleSpan> spans, StringBuilder plain, boolean bold, boolean italic,
                              boolean underline, boolean strike, boolean code, int color) {
        if (plain.length() > 0) {
            spans.add(new StyleSpan(plain.toString(), bold, italic, underline, strike, code, color));
            plain.setLength(0);
        }
    }
}
