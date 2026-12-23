package top.qwind.mykei.client;

import java.util.ArrayList;
import java.util.List;

/**
 * Small dependency-free Markdown parser for KEI OS chat rendering.
 * Supports headings, paragraphs, unordered/ordered lists, blockquotes, fenced
 * code blocks, horizontal rules, GFM pipe tables, bold, italic, strikethrough,
 * inline code and links.
 */
public final class MarkdownRenderer {
    public static final int COLOR_H1 = 0xFDA1A0;
    public static final int COLOR_H2 = 0xF5CE86;
    public static final int COLOR_H3 = 0xC9B6FF;
    public static final int COLOR_MUTED = 0xC9AEAF;
    public static final int COLOR_LINK = 0x8FB8FF;
    public static final int COLOR_CODE = 0x9ADCF0;

    public sealed interface Block permits Line, Table, CodeBlock {
    }

    public record StyleSpan(String text, boolean bold, boolean italic, boolean underline,
                            boolean strike, boolean code, int color) {
        public static StyleSpan plain(String text) {
            return new StyleSpan(text, false, false, false, false, false, -1);
        }
    }

    public record Line(List<StyleSpan> spans, boolean blank) implements Block {
        public static Line blankLine() {
            return new Line(List.of(), true);
        }
    }

    public enum Alignment {
        LEFT, CENTER, RIGHT
    }

    public record Table(List<Alignment> alignments, List<List<StyleSpan>> headers,
                        List<List<List<StyleSpan>>> rows) implements Block {
    }

    public record CodeBlock(String language, String code) implements Block {
        public CodeBlock {
            language = language == null ? "" : language;
            code = code == null ? "" : code;
        }
    }

    private record ParsedTable(Table table, int nextIndex) {
    }

    private MarkdownRenderer() {
    }

    public static List<Block> parse(String markdown) {
        List<Block> result = new ArrayList<>();
        if (markdown == null || markdown.isEmpty()) {
            return result;
        }
        String[] rawLines = markdown.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1);
        boolean lastBlank = false;
        int index = 0;
        while (index < rawLines.length) {
            String raw = rawLines[index];
            String trimmed = raw.trim();
            if (trimmed.startsWith("```")) {
                String language = trimmed.length() > 3 ? trimmed.substring(3).trim() : "";
                List<String> codeLines = new ArrayList<>();
                index++;
                while (index < rawLines.length) {
                    String candidate = rawLines[index];
                    if (candidate.trim().matches("^`{3,}\\s*$")) {
                        index++;
                        break;
                    }
                    codeLines.add(candidate);
                    index++;
                }
                result.add(new CodeBlock(language, String.join("\n", codeLines)));
                lastBlank = false;
                continue;
            }
            if (trimmed.isEmpty()) {
                if (!lastBlank) {
                    result.add(Line.blankLine());
                    lastBlank = true;
                }
                index++;
                continue;
            }
            lastBlank = false;
            if (isTableStart(rawLines, index)) {
                ParsedTable parsed = parseTable(rawLines, index);
                result.add(parsed.table());
                index = parsed.nextIndex();
                continue;
            }
            if (trimmed.matches("^(-{3,}|\\*{3,}|_{3,})$")) {
                result.add(new Line(List.of(new StyleSpan("────────────────", false, false, false, false, false,
                        COLOR_MUTED)), false));
                index++;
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
                    index++;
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
                index++;
                continue;
            }
            if (raw.matches("^\\s*[-*+]\\s+.*$")) {
                int prefixEnd = raw.indexOf(' ');
                String content = raw.substring(prefixEnd + 1);
                List<StyleSpan> spans = new ArrayList<>();
                spans.add(new StyleSpan("• ", true, false, false, false, false, COLOR_H1));
                spans.addAll(parseInline(content));
                result.add(new Line(spans, false));
                index++;
                continue;
            }
            if (raw.matches("^\\s*\\d+[.)]\\s+.*$")) {
                int contentStart = 0;
                while (contentStart < raw.length() && (Character.isWhitespace(raw.charAt(contentStart))
                        || Character.isDigit(raw.charAt(contentStart))
                        || raw.charAt(contentStart) == '.' || raw.charAt(contentStart) == ')')) {
                    contentStart++;
                }
                String marker = raw.substring(0, Math.min(contentStart, raw.length())).trim();
                String content = contentStart < raw.length() ? raw.substring(contentStart).trim() : "";
                List<StyleSpan> spans = new ArrayList<>();
                spans.add(new StyleSpan(marker + " ", true, false, false, false, false, COLOR_H1));
                spans.addAll(parseInline(content));
                result.add(new Line(spans, false));
                index++;
                continue;
            }
            result.add(new Line(parseInline(raw), false));
            index++;
        }
        while (!result.isEmpty() && result.get(result.size() - 1) instanceof Line line && line.blank()) {
            result.remove(result.size() - 1);
        }
        return result;
    }

    private static boolean isTableStart(String[] lines, int index) {
        if (index + 1 >= lines.length) {
            return false;
        }
        String header = lines[index];
        if (!header.contains("|")) {
            return false;
        }
        if (isBlockBoundary(header)) {
            return false;
        }
        String delimiter = lines[index + 1];
        if (!delimiter.contains("|")) {
            return false;
        }
        List<String> headerCells = splitTableRow(header);
        List<String> delimiterCells = splitTableRow(delimiter);
        if (headerCells.isEmpty() || headerCells.size() != delimiterCells.size()) {
            return false;
        }
        for (String cell : delimiterCells) {
            if (!cell.matches("^:?-+:?$")) {
                return false;
            }
        }
        return true;
    }

    private static boolean isBlockBoundary(String raw) {
        String trimmed = raw.trim();
        if (trimmed.startsWith("#") || trimmed.startsWith(">") || trimmed.startsWith("```")) {
            return true;
        }
        return raw.matches("^\\s*[-*+]\\s+.*$") || raw.matches("^\\s*\\d+[.)]\\s+.*$");
    }

    private static ParsedTable parseTable(String[] lines, int index) {
        List<String> headerCells = splitTableRow(lines[index]);
        List<String> delimiterCells = splitTableRow(lines[index + 1]);
        int columns = headerCells.size();
        List<Alignment> alignments = new ArrayList<>();
        for (String cell : delimiterCells) {
            boolean left = cell.startsWith(":");
            boolean right = cell.endsWith(":");
            alignments.add(left && right ? Alignment.CENTER : right ? Alignment.RIGHT : Alignment.LEFT);
        }
        List<List<StyleSpan>> headers = new ArrayList<>();
        for (String cell : headerCells) {
            headers.add(List.copyOf(parseInline(cell)));
        }
        List<List<List<StyleSpan>>> rows = new ArrayList<>();
        int cursor = index + 2;
        while (cursor < lines.length) {
            String raw = lines[cursor];
            String trimmed = raw.trim();
            if (trimmed.isEmpty() || !raw.contains("|")) {
                break;
            }
            if (isBlockBoundary(raw) || isTableStart(lines, cursor)) {
                break;
            }
            List<String> cells = splitTableRow(raw);
            List<List<StyleSpan>> row = new ArrayList<>();
            for (int column = 0; column < columns; column++) {
                String cell = column < cells.size() ? cells.get(column) : "";
                row.add(List.copyOf(parseInline(cell)));
            }
            rows.add(List.copyOf(row));
            cursor++;
        }
        Table table = new Table(List.copyOf(alignments), List.copyOf(headers), List.copyOf(rows));
        return new ParsedTable(table, cursor);
    }

    private static List<String> splitTableRow(String line) {
        String text = line.trim();
        if (text.startsWith("|")) {
            text = text.substring(1);
        }
        if (text.endsWith("|") && !isEscaped(text, text.length() - 1)) {
            text = text.substring(0, text.length() - 1);
        }
        List<String> cells = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        int i = 0;
        while (i < text.length()) {
            char c = text.charAt(i);
            if (c == '\\') {
                int backslashes = 0;
                while (i < text.length() && text.charAt(i) == '\\') {
                    backslashes++;
                    i++;
                }
                if (i < text.length() && text.charAt(i) == '|') {
                    for (int k = 0; k < backslashes / 2; k++) {
                        current.append('\\');
                    }
                    if ((backslashes & 1) == 1) {
                        current.append('|');
                    } else {
                        cells.add(current.toString().trim());
                        current.setLength(0);
                    }
                    i++;
                } else {
                    if (i >= text.length()) {
                        int literal = backslashes / 2 + backslashes % 2;
                        for (int k = 0; k < literal; k++) {
                            current.append('\\');
                        }
                    } else {
                        for (int k = 0; k < backslashes; k++) {
                            current.append('\\');
                        }
                    }
                }
                continue;
            }
            if (c == '|') {
                cells.add(current.toString().trim());
                current.setLength(0);
                i++;
                continue;
            }
            current.append(c);
            i++;
        }
        cells.add(current.toString().trim());
        return cells;
    }

    private static boolean isEscaped(String text, int index) {
        int backslashes = 0;
        for (int i = index - 1; i >= 0 && text.charAt(i) == '\\'; i--) {
            backslashes++;
        }
        return (backslashes & 1) == 1;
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
