package top.qwind.mykei.tool.settings;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

public final class BackupStore {
    public static final int DEFAULT_MAX_KEPT = 50;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public record BackupRef(String id, Path directory, JsonObject manifest) {
    }

    private final Path root;
    private long sequence;

    public BackupStore(Path root) {
        this.root = root;
    }

    public synchronized BackupRef create(String kind, Map<String, String> metadata, List<SettingChange> changes,
                                         Path fileToCopy, String copyName) throws IOException {
        Files.createDirectories(root);
        String id = nextId();
        Path dir = root.resolve(id);
        while (Files.exists(dir)) {
            id = nextId();
            dir = root.resolve(id);
        }
        Files.createDirectories(dir);
        JsonObject manifest = new JsonObject();
        manifest.addProperty("id", id);
        manifest.addProperty("time", Instant.now().toString());
        manifest.addProperty("kind", kind == null ? "" : kind);
        JsonObject meta = new JsonObject();
        if (metadata != null) {
            for (Map.Entry<String, String> entry : metadata.entrySet()) {
                if (entry.getKey() != null) {
                    meta.addProperty(entry.getKey(), entry.getValue() == null ? "" : entry.getValue());
                }
            }
        }
        manifest.add("metadata", meta);
        if (fileToCopy != null && copyName != null && !copyName.isBlank()) {
            String safeName = Path.of(copyName).getFileName().toString();
            Files.copy(fileToCopy, dir.resolve(safeName), StandardCopyOption.REPLACE_EXISTING);
            manifest.addProperty("file", safeName);
        }
        JsonArray changeArray = new JsonArray();
        if (changes != null) {
            for (SettingChange change : changes) {
                if (change == null) {
                    continue;
                }
                JsonObject item = new JsonObject();
                item.addProperty("target", change.target());
                item.addProperty("key", change.key());
                item.add("oldValue", change.oldValue() == null ? JsonNull.INSTANCE : change.oldValue());
                item.add("newValue", change.newValue() == null ? JsonNull.INSTANCE : change.newValue());
                item.addProperty("applyMode", change.applyMode());
                changeArray.add(item);
            }
        }
        manifest.add("changes", changeArray);
        Files.writeString(dir.resolve("manifest.json"), GSON.toJson(manifest), StandardCharsets.UTF_8);
        prune(DEFAULT_MAX_KEPT);
        return new BackupRef(id, dir, manifest);
    }

    public synchronized List<BackupRef> list() {
        if (!Files.isDirectory(root)) {
            return List.of();
        }
        List<BackupRef> result = new ArrayList<>();
        try (Stream<Path> stream = Files.list(root)) {
            List<Path> dirs = stream.filter(Files::isDirectory)
                    .sorted(Comparator.comparing((Path p) -> p.getFileName().toString()).reversed())
                    .toList();
            for (Path dir : dirs) {
                Path manifestFile = dir.resolve("manifest.json");
                if (!Files.isRegularFile(manifestFile)) {
                    continue;
                }
                try {
                    JsonElement parsed = JsonParser.parseString(Files.readString(manifestFile, StandardCharsets.UTF_8));
                    if (parsed != null && parsed.isJsonObject()) {
                        JsonObject manifest = parsed.getAsJsonObject();
                        String id = manifest.has("id") ? manifest.get("id").getAsString() : dir.getFileName().toString();
                        result.add(new BackupRef(id, dir, manifest));
                    }
                } catch (RuntimeException | IOException ignored) {
                }
            }
        } catch (IOException e) {
            return List.of();
        }
        return List.copyOf(result);
    }

    public synchronized Optional<BackupRef> latest(String kind) {
        for (BackupRef ref : list()) {
            if (kind == null || kind.equals(stringField(ref.manifest(), "kind"))) {
                return Optional.of(ref);
            }
        }
        return Optional.empty();
    }

    public synchronized Optional<BackupRef> find(String id) {
        if (id == null || id.isBlank()) {
            return Optional.empty();
        }
        for (BackupRef ref : list()) {
            if (id.equals(ref.id())) {
                return Optional.of(ref);
            }
        }
        return Optional.empty();
    }

    public void restoreCopy(BackupRef ref, Path target) throws IOException {
        if (ref == null || target == null) {
            throw new IOException("Backup or target is missing");
        }
        String copyName = stringField(ref.manifest(), "file");
        if (copyName == null || copyName.isBlank()) {
            throw new IOException("Backup " + ref.id() + " has no file copy");
        }
        Path source = ref.directory().resolve(copyName).normalize();
        if (!source.startsWith(ref.directory().normalize()) || !Files.isRegularFile(source)) {
            throw new IOException("Backup file copy is missing: " + copyName);
        }
        Path normalizedTarget = target.toAbsolutePath().normalize();
        Path parent = normalizedTarget.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Path temp = (parent == null ? Path.of(".") : parent).resolve(normalizedTarget.getFileName() + ".restore.tmp");
        try {
            Files.copy(source, temp, StandardCopyOption.REPLACE_EXISTING);
            try {
                Files.move(temp, normalizedTarget, StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, normalizedTarget, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    public synchronized void prune(int maxKept) {
        List<BackupRef> all = list();
        int limit = Math.max(0, maxKept);
        for (int i = limit; i < all.size(); i++) {
            deleteDirectory(all.get(i).directory());
        }
    }

    private String nextId() {
        sequence++;
        return String.format(Locale.ROOT, "%013d-%04d", System.currentTimeMillis(), sequence);
    }

    static String stringField(JsonObject object, String field) {
        if (object == null || !object.has(field) || object.get(field).isJsonNull()) {
            return null;
        }
        JsonElement element = object.get(field);
        return element.isJsonPrimitive() ? element.getAsString() : null;
    }

    private static void deleteDirectory(Path directory) {
        if (directory == null || !Files.exists(directory)) {
            return;
        }
        try (Stream<Path> walk = Files.walk(directory)) {
            walk.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException ignored) {
                }
            });
        } catch (IOException ignored) {
        }
    }
}
