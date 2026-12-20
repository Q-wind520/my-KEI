package top.qwind.mykei.config;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

class SecretRedactorTest {
    @Test
    void masksLiteralSecretEverywhere() {
        String key = "sk-a$b\\c+d";
        String input = "key=" + key + " again " + key;
        assertEquals("key=*** again ***", SecretRedactor.redact(input, key));
    }

    @Test
    void ignoresNullOrEmptySecretAndNullText() {
        assertNull(SecretRedactor.redact(null, "sk-secret"));
        assertEquals("plain text", SecretRedactor.redact("plain text", ""));
        assertEquals("plain text", SecretRedactor.redact("plain text", null));
    }

    @Test
    void masksLongestSecretFirstWithoutFragments() {
        String input = "sk-abcdef and sk-abc";
        assertEquals("*** and ***", SecretRedactor.redactAll(input, List.of("sk-abc", "sk-abcdef")));
    }
}
