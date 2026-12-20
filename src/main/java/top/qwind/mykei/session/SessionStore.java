package top.qwind.mykei.session;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Append-only session store: each session is a JSONL log with a session header
 * followed by message events. Existing lines are never rewritten; new messages
 * are appended to the end of the log.
 */
public final class SessionStore {
    private static final Pattern SAFE_ID = Pattern.compile("[A-Za-z0-9._-]+");
    private static final String EXTENSION = ".jsonl";
    private static final Gson GSON = new Gson();

    private final Path directory;

    public SessionStore(Path directory) {
        this.directory = directory;
    }

    public List<ChatSession> list() {
        if (directory == null || !Files.isDirectory(directory)) {
            return List.of();
        }
        List<ChatSession> sessions = new ArrayList<>();
        try (Stream<Path> files = Files.list(directory)) {
            files.filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().endsWith(EXTENSION))
                    .forEach(path -> {
                        String fileName = path.getFileName().toString();
                        String id = fileName.substring(0, fileName.length() - EXTENSION.length());
                        read(id).ifPresent(sessions::add);
                    });
        } catch (IOException ignored) {
            return List.of();
        }
        sessions.sort(Comparator.comparingLong(ChatSession::updatedAt).reversed().thenComparing(ChatSession::id));
        return sessions;
    }

    public ChatSession create() throws IOException {
        String id = "chat-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        ChatSession session = ChatSession.create(id, System.currentTimeMillis());
        save(session);
        return session;
    }

    public synchronized void save(ChatSession session) throws IOException {
        if (session == null) {
            throw new IllegalArgumentException("Session must not be null");
        }
        validateId(session.id());
        Files.createDirectories(directory);
        Path target = directory.resolve(session.id() + EXTENSION);
        boolean exists = Files.exists(target) && Files.size(target) > 0;
        List<SessionMessage> messages = session.messages();
        int persisted = exists ? Math.min(session.persistedMessages(), messages.size()) : 0;

        StringBuilder append = new StringBuilder();
        if (!exists) {
            JsonObject header = new JsonObject();
            header.addProperty("type", "session");
            header.addProperty("id", session.id());
            header.addProperty("createdAt", session.createdAt());
            append.append(GSON.toJson(header)).append('\n');
        }
        boolean added = false;
        for (int i = persisted; i < messages.size(); i++) {
            SessionMessage message = messages.get(i);
            JsonObject event = new JsonObject();
            event.addProperty("type", "message");
            event.addProperty("id", session.id());
            event.addProperty("role", message.role());
            event.addProperty("content", message.content());
            event.addProperty("createdAt", message.createdAt());
            append.append(GSON.toJson(event)).append('\n');
            added = true;
        }
        if (!exists || added) {
            Files.writeString(target, append.toString(), StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        }
        session.markPersisted(messages.size());
    }

    public Optional<ChatSession> load(String id) {
        validateId(id);
        return read(id);
    }

    public void delete(String id) throws IOException {
        validateId(id);
        if (directory == null) {
            return;
        }
        Files.deleteIfExists(directory.resolve(id + EXTENSION));
    }

    private Optional<ChatSession> read(String id) {
        if (!isSafeId(id)) {
            return Optional.empty();
        }
        Path file = directory.resolve(id + EXTENSION);
        if (!Files.isRegularFile(file)) {
            return Optional.empty();
        }
        try {
            List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
            if (lines.isEmpty()) {
                return Optional.empty();
            }
            JsonObject header = parseObject(lines.get(0));
            if (header == null || !"session".equals(string(header, "type")) || !id.equals(string(header, "id"))) {
                return Optional.empty();
            }
            long createdAt = number(header, "createdAt", 0L);
            ChatSession session = ChatSession.create(id, createdAt);
            int count = 0;
            for (int i = 1; i < lines.size(); i++) {
                String line = lines.get(i);
                if (line == null || line.isBlank()) {
                    continue;
                }
                JsonObject event = parseObject(line);
                if (event == null || !"message".equals(string(event, "type"))) {
                    continue;
                }
                String role = string(event, "role");
                if (role == null || role.isBlank()) {
                    continue;
                }
                String content = event.has("content") && !event.get("content").isJsonNull()
                        ? event.get("content").getAsString() : "";
                long time = number(event, "createdAt", createdAt);
                session.replayMessage(new SessionMessage(role, content, time));
                count++;
            }
            session.markPersisted(count);
            return Optional.of(session);
        } catch (RuntimeException | IOException e) {
            return Optional.empty();
        }
    }

    private static JsonObject parseObject(String line) {
        try {
            JsonElement element = JsonParser.parseString(line);
            return element != null && element.isJsonObject() ? element.getAsJsonObject() : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static String string(JsonObject object, String key) {
        if (!object.has(key) || object.get(key).isJsonNull()) {
            return null;
        }
        JsonElement element = object.get(key);
        return element.isJsonPrimitive() ? element.getAsString() : null;
    }

    private static long number(JsonObject object, String key, long fallback) {
        if (!object.has(key) || object.get(key).isJsonNull()) {
            return fallback;
        }
        try {
            return object.get(key).getAsLong();
        } catch (RuntimeException e) {
            return fallback;
        }
    }

    private static void validateId(String id) {
        if (!isSafeId(id)) {
            throw new IllegalArgumentException("Unsafe session id");
        }
    }

    private static boolean isSafeId(String id) {
        return id != null && SAFE_ID.matcher(id).matches() && !".".equals(id) && !"..".equals(id);
    }
}
