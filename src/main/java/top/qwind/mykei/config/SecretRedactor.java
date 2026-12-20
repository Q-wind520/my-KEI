package top.qwind.mykei.config;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;

public final class SecretRedactor {
    public static final String MASK = "***";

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
        if (secrets == null || secrets.isEmpty()) {
            return text;
        }
        List<String> ordered = new ArrayList<>();
        for (String secret : secrets) {
            if (secret != null && !secret.isEmpty()) {
                ordered.add(secret);
            }
        }
        ordered.sort(Comparator.comparingInt(String::length).reversed());
        String result = text;
        for (String secret : ordered) {
            result = result.replace(secret, MASK);
        }
        return result;
    }
}
