package top.qwind.mykei.tool;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.List;
import top.qwind.mykei.config.SecretRedactor;

public final class AuditLogger {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final Gson GSON = new Gson();

    private final Path directory;
    private final List<String> secrets;

    public AuditLogger(Path directory, String... secrets) {
        this.directory = directory;
        this.secrets = Arrays.stream(secrets)
                .filter(s -> s != null && !s.isEmpty())
                .toList();
    }

    public synchronized void log(JsonObject entry) {
        if (directory == null || entry == null) {
            return;
        }
        try {
            Files.createDirectories(directory);
            JsonElement copy = redact(entry.deepCopy());
            JsonObject out = copy.getAsJsonObject();
            if (!out.has("time")) {
                out.addProperty("time", Instant.now().toString());
            }
            Path file = directory.resolve(LocalDate.now().format(DATE) + ".jsonl");
            Files.writeString(file, GSON.toJson(out) + System.lineSeparator(), StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException ignored) {
            // Audit failures must not break gameplay.
        }
    }

    private JsonElement redact(JsonElement element) {
        if (element == null) {
            return null;
        }
        if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()) {
            String value = element.getAsString();
            return new JsonPrimitive(SecretRedactor.redactAll(value, secrets));
        }
        if (element.isJsonObject()) {
            JsonObject source = element.getAsJsonObject();
            JsonObject copy = new JsonObject();
            for (String key : source.keySet()) {
                copy.add(key, redact(source.get(key)));
            }
            return copy;
        }
        if (element.isJsonArray()) {
            JsonArray copy = new JsonArray();
            for (JsonElement child : element.getAsJsonArray()) {
                copy.add(redact(child));
            }
            return copy;
        }
        return element;
    }
}
