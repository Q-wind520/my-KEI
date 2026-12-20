package top.qwind.mykei.knowledge;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class SearchUtils {
    private SearchUtils() {
    }

    public static String normalize(String value) {
        if (value == null) {
            return "";
        }
        String normalized = Normalizer.normalize(value, Normalizer.Form.NFKC)
                .toLowerCase(Locale.ROOT)
                .trim();
        return normalized.replaceAll("\\s+", " ");
    }

    public static List<String> tokens(String text) {
        String normalized = normalize(text);
        if (normalized.isEmpty()) {
            return List.of();
        }
        List<String> tokens = new ArrayList<>();
        StringBuilder cjk = new StringBuilder();
        StringBuilder latin = new StringBuilder();
        for (int i = 0; i < normalized.length(); ) {
            int cp = normalized.codePointAt(i);
            i += Character.charCount(cp);
            if (isCjk(cp)) {
                flushLatin(tokens, latin);
                cjk.appendCodePoint(cp);
            } else if (Character.isLetterOrDigit(cp)) {
                flushCjk(tokens, cjk);
                latin.appendCodePoint(cp);
            } else {
                flushLatin(tokens, latin);
                flushCjk(tokens, cjk);
            }
        }
        flushLatin(tokens, latin);
        flushCjk(tokens, cjk);
        return List.copyOf(tokens);
    }

    public static int score(String query, String... fields) {
        String q = normalize(query);
        if (q.isEmpty() || fields == null) {
            return 0;
        }
        List<String> queryTokens = tokens(q);
        int best = 0;
        for (String field : fields) {
            String f = normalize(field);
            if (f.isEmpty()) {
                continue;
            }
            int score = 0;
            if (f.equals(q)) {
                score += 1000;
            } else if (f.startsWith(q)) {
                score += 400;
            } else if (f.contains(q)) {
                score += 200;
            }
            for (String token : queryTokens) {
                if (!token.isEmpty() && f.contains(token)) {
                    score += 20;
                }
            }
            if (score > best) {
                best = score;
            }
        }
        return best;
    }

    private static boolean isCjk(int codePoint) {
        Character.UnicodeScript script = Character.UnicodeScript.of(codePoint);
        return script == Character.UnicodeScript.HAN
                || script == Character.UnicodeScript.HIRAGANA
                || script == Character.UnicodeScript.KATAKANA
                || script == Character.UnicodeScript.HANGUL;
    }

    private static void flushLatin(List<String> tokens, StringBuilder latin) {
        if (latin.length() > 0) {
            tokens.add(latin.toString());
            latin.setLength(0);
        }
    }

    private static void flushCjk(List<String> tokens, StringBuilder cjk) {
        if (cjk.length() == 0) {
            return;
        }
        String[] chars = cjk.codePoints().mapToObj(Character::toString).toArray(String[]::new);
        cjk.setLength(0);
        if (chars.length == 1) {
            tokens.add(chars[0]);
            return;
        }
        for (int i = 0; i + 1 < chars.length; i++) {
            tokens.add(chars[i] + chars[i + 1]);
        }
    }
}
