package top.qwind.mykei.knowledge;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Small lenient SNBT parser tailored for FTB Quests files. It accepts optional
 * commas and whitespace as compound/list separators, quoted or bare keys, and
 * typed numeric suffixes (1b, 1.5d, etc.).
 */
public final class SnbtParser {
    private final String input;
    private int pos;

    private SnbtParser(String input) {
        this.input = input;
    }

    public static Object parse(String input) {
        if (input == null || input.isBlank()) {
            throw new IllegalArgumentException("Empty SNBT input");
        }
        SnbtParser parser = new SnbtParser(input);
        parser.skipWhitespace();
        Object value = parser.readValue();
        parser.skipWhitespace();
        if (parser.pos < parser.input.length()) {
            throw parser.error("Unexpected trailing content");
        }
        return value;
    }

    private Object readValue() {
        skipWhitespace();
        if (pos >= input.length()) {
            throw error("Unexpected end of input");
        }
        char c = input.charAt(pos);
        if (c == '{') {
            return readCompound();
        }
        if (c == '[') {
            return readList();
        }
        if (c == '"' || c == '\'') {
            return readQuoted(c);
        }
        return readBareValue();
    }

    private Map<String, Object> readCompound() {
        expect('{');
        Map<String, Object> map = new LinkedHashMap<>();
        while (true) {
            skipWhitespaceAndCommas();
            if (pos >= input.length()) {
                throw error("Unterminated compound");
            }
            if (input.charAt(pos) == '}') {
                pos++;
                return map;
            }
            String key = readKey();
            skipWhitespace();
            expect(':');
            Object value = readValue();
            map.put(key, value);
            skipWhitespace();
            if (pos < input.length() && input.charAt(pos) == ',') {
                pos++;
            }
        }
    }

    private List<Object> readList() {
        expect('[');
        List<Object> list = new ArrayList<>();
        while (true) {
            skipWhitespaceAndCommas();
            if (pos >= input.length()) {
                throw error("Unterminated list");
            }
            if (input.charAt(pos) == ']') {
                pos++;
                return list;
            }
            list.add(readValue());
            skipWhitespace();
            if (pos < input.length() && input.charAt(pos) == ',') {
                pos++;
            }
        }
    }

    private String readKey() {
        skipWhitespace();
        if (pos >= input.length()) {
            throw error("Expected key");
        }
        char c = input.charAt(pos);
        if (c == '"' || c == '\'') {
            return readQuoted(c);
        }
        int start = pos;
        while (pos < input.length()) {
            char ch = input.charAt(pos);
            if (Character.isWhitespace(ch) || ch == ':' || ch == '{' || ch == '}' || ch == '[' || ch == ']' || ch == ',') {
                break;
            }
            pos++;
        }
        if (pos == start) {
            throw error("Expected key");
        }
        return input.substring(start, pos);
    }

    private String readQuoted(char quote) {
        expect(quote);
        StringBuilder sb = new StringBuilder();
        while (pos < input.length()) {
            char c = input.charAt(pos++);
            if (c == quote) {
                return sb.toString();
            }
            if (c == '\\') {
                if (pos >= input.length()) {
                    throw error("Unterminated escape");
                }
                char esc = input.charAt(pos++);
                switch (esc) {
                    case 'n' -> sb.append('\n');
                    case 'r' -> sb.append('\r');
                    case 't' -> sb.append('\t');
                    case 'b' -> sb.append('\b');
                    case 'f' -> sb.append('\f');
                    case '\\' -> sb.append('\\');
                    case '"' -> sb.append('"');
                    case '\'' -> sb.append('\'');
                    case 'u' -> {
                        if (pos + 4 > input.length()) {
                            throw error("Bad unicode escape");
                        }
                        try {
                            sb.append((char) Integer.parseInt(input.substring(pos, pos + 4), 16));
                        } catch (NumberFormatException e) {
                            throw error("Bad unicode escape");
                        }
                        pos += 4;
                    }
                    default -> sb.append(esc);
                }
            } else {
                sb.append(c);
            }
        }
        throw error("Unterminated string");
    }

    private Object readBareValue() {
        int start = pos;
        while (pos < input.length()) {
            char c = input.charAt(pos);
            if (Character.isWhitespace(c) || c == ',' || c == ']' || c == '}' || c == ':' || c == '[' || c == '{') {
                break;
            }
            pos++;
        }
        if (pos == start) {
            throw error("Expected value");
        }
        String token = input.substring(start, pos);
        if ("true".equals(token)) {
            return Boolean.TRUE;
        }
        if ("false".equals(token)) {
            return Boolean.FALSE;
        }
        try {
            if (token.matches("[-+]?\\d+[bBsSlL]")) {
                return Long.parseLong(token.substring(0, token.length() - 1));
            }
            if (token.matches("[-+]?\\d+[fFdD]")) {
                return Double.parseDouble(token.substring(0, token.length() - 1));
            }
            if (token.matches("[-+]?\\d+")) {
                return Long.parseLong(token);
            }
            if (token.matches("[-+]?\\d*\\.\\d+([eE][-+]?\\d+)?[fFdD]?")
                    || token.matches("[-+]?\\d+[eE][-+]?\\d+[fFdD]?")) {
                String number = token.endsWith("f") || token.endsWith("F") || token.endsWith("d") || token.endsWith("D")
                        ? token.substring(0, token.length() - 1) : token;
                return Double.parseDouble(number);
            }
        } catch (NumberFormatException ignored) {
        }
        return token;
    }

    private void skipWhitespace() {
        while (pos < input.length() && Character.isWhitespace(input.charAt(pos))) {
            pos++;
        }
    }

    private void skipWhitespaceAndCommas() {
        while (pos < input.length()) {
            char c = input.charAt(pos);
            if (Character.isWhitespace(c) || c == ',') {
                pos++;
            } else {
                break;
            }
        }
    }

    private void expect(char expected) {
        if (pos >= input.length() || input.charAt(pos) != expected) {
            throw error("Expected '" + expected + "'");
        }
        pos++;
    }

    private IllegalArgumentException error(String message) {
        return new IllegalArgumentException(message + " at position " + pos);
    }
}
