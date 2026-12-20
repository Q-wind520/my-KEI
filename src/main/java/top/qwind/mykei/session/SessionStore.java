package top.qwind.mykei.session;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Stream;

public final class SessionStore {
    private static final Pattern SAFE_ID = Pattern.compile("[A-Za-z0-9._-]+");
    private final Path directory;
    private final Gson gson;

    public SessionStore(Path directory) {
        this.directory = directory;
        this.gson = new GsonBuilder().setPrettyPrinting().create();
    }

    public List<ChatSession> list() {
        if (directory == null || !Files.isDirectory(directory)) {
            return List.of();
        }
        List<ChatSession> sessions = new ArrayList<>();
        try (Stream<Path> files = Files.list(directory)) {
            files.filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().endsWith(".json"))
                    .forEach(path -> {
                        String fileName = path.getFileName().toString();
                        String id = fileName.substring(0, fileName.length() - ".json".length());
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

    public void save(ChatSession session) throws IOException {
        if (session == null) {
            throw new IllegalArgumentException("Session must not be null");
        }
        validateId(session.id());
        Files.createDirectories(directory);
        Path target = directory.resolve(session.id() + ".json");
        Path temp = directory.resolve(session.id() + ".json.tmp");
        Files.writeString(temp, gson.toJson(session), StandardCharsets.UTF_8);
        try {
            Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
        }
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
        Files.deleteIfExists(directory.resolve(id + ".json"));
    }

    private Optional<ChatSession> read(String id) {
        if (!isSafeId(id)) {
            return Optional.empty();
        }
        Path file = directory.resolve(id + ".json");
        if (!Files.isRegularFile(file)) {
            return Optional.empty();
        }
        try {
            ChatSession session = gson.fromJson(Files.readString(file, StandardCharsets.UTF_8), ChatSession.class);
            if (session == null || session.id() == null || !id.equals(session.id())) {
                return Optional.empty();
            }
            return Optional.of(session);
        } catch (RuntimeException | IOException e) {
            return Optional.empty();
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
