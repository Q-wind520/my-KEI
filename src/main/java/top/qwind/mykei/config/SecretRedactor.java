package top.qwind.mykei.config;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class SecretRedactor {
    public static final String MASK = "***";

    private static final Pattern SENSITIVE_ASSIGNMENT = Pattern.compile(
            "(?im)([\"']?[A-Za-z0-9_.-]*(?:api[_-]?key|apikey|authorization|private[_-]?key|access[_-]?key"
                    + "|token|secret|password|passwd|credential)[A-Za-z0-9_.-]*[\"']?\\s*[:=]\\s*"
                    + "|(?<![A-Za-z0-9_-])[\"']?(?:[A-Za-z0-9_-]+\\.)*key[\"']?\\s*[:=]\\s*)"
                    + "(\"(?:[^\"\\\\]|\\\\.)*\"|'[^']*'|[^\\r\\n#,\\}]*)");
    private static final Pattern AUTH_TOKEN = Pattern.compile(
            "(?i)\\b(bearer|basic)\\s+([A-Za-z0-9._~+/=-]{8,})");

    private SecretRedactor() {
    }

    public static String redact(String text, String secret) {
        if (text == null) {
            return null;
        }
        if (secret == null || secret.isEmpty()) {
            return text;
        }
        return text.replace(secret, MASK);
    }

    public static String redactAll(String text, Collection<String> secrets) {
        if (text == null) {
            return null;
        }
        String result = text;
        if (secrets != null && !secrets.isEmpty()) {
            List<String> ordered = new ArrayList<>();
            for (String secret : secrets) {
                if (secret != null && !secret.isEmpty()) {
                    ordered.add(secret);
                }
            }
            ordered.sort(Comparator.comparingInt(String::length).reversed());
            for (String secret : ordered) {
                result = result.replace(secret, MASK);
            }
        }
        return redactSensitivePatterns(result);
    }

    public static boolean containsSensitiveData(String text) {
        if (text == null || text.isEmpty()) {
            return false;
        }
        return SENSITIVE_ASSIGNMENT.matcher(text).find() || hasAuthToken(text);
    }

    private static boolean hasAuthToken(String text) {
        Matcher matcher = AUTH_TOKEN.matcher(text);
        while (matcher.find()) {
            if (isLikelyToken(matcher.group(2))) {
                return true;
            }
        }
        return false;
    }

    private static boolean isLikelyToken(String token) {
        if (token == null || token.length() < 8) {
            return false;
        }
        boolean digitOrSymbol = false;
        boolean upper = false;
        boolean lower = false;
        for (int i = 0; i < token.length(); i++) {
            char c = token.charAt(i);
            if (Character.isDigit(c) || c == '+' || c == '/' || c == '=') {
                digitOrSymbol = true;
            } else if (Character.isUpperCase(c)) {
                upper = true;
            } else if (Character.isLowerCase(c)) {
                lower = true;
            }
        }
        return digitOrSymbol || (upper && lower) || token.length() >= 16;
    }

    public static String redactSensitivePatterns(String text) {
        if (text == null || text.isEmpty()) {
            return text;
        }
        Matcher matcher = SENSITIVE_ASSIGNMENT.matcher(text);
        StringBuffer buffer = new StringBuffer();
        while (matcher.find()) {
            String value = matcher.group(2) == null ? "" : matcher.group(2);
            String masked = value.startsWith("'") ? "'" + MASK + "'" : "\"" + MASK + "\"";
            matcher.appendReplacement(buffer, Matcher.quoteReplacement(matcher.group(1) + masked));
        }
        matcher.appendTail(buffer);
        Matcher tokenMatcher = AUTH_TOKEN.matcher(buffer.toString());
        StringBuffer tokenBuffer = new StringBuffer();
        while (tokenMatcher.find()) {
            if (isLikelyToken(tokenMatcher.group(2))) {
                tokenMatcher.appendReplacement(tokenBuffer,
                        Matcher.quoteReplacement(tokenMatcher.group(1) + " " + MASK));
            } else {
                tokenMatcher.appendReplacement(tokenBuffer, Matcher.quoteReplacement(tokenMatcher.group(0)));
            }
        }
        tokenMatcher.appendTail(tokenBuffer);
        return tokenBuffer.toString();
    }
}
