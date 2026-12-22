package top.qwind.mykei.tool.settings;

import com.electronwill.nightconfig.toml.TomlParser;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import top.qwind.mykei.knowledge.FileTools;

public final class RawConfigService {
    public static final int MAX_BYTES = 128 * 1024;

    private final Path configDir;
    private final BackupStore backups;
    private final int maxChars;

    public RawConfigService(Path configDir, BackupStore backups, int maxChars) {
        this.configDir = configDir;
        this.backups = backups;
        this.maxChars = maxChars > 0 ? maxChars : 2000;
    }

    public String previewWrite(String file, String content) {
        try {
            Validated validated = validate(file, content);
            String diff = ConfigDiff.unified(validated.oldContent(), content, maxChars);
            return diff;
        } catch (Exception e) {
            return "Invalid config write: " + safeMessage(e);
        }
    }

    public JsonObject write(String file, String content) throws Exception {
        Validated validated = validate(file, content);
        Path target = validated.target();
        String oldContent = validated.oldContent();
        List<SettingChange> changes = List.of(new SettingChange("raw", file, new JsonPrimitive(oldContent),
                new JsonPrimitive(content), "restart"));
        Path toCopy = Files.isRegularFile(target) ? target : null;
        String relative = configDir.toAbsolutePath().normalize().relativize(target.toAbsolutePath().normalize())
                .toString().replace('\\', '/');
        BackupStore.BackupRef backup = backups.create("raw", Map.of("file", relative), changes,
                toCopy, "file");
        Path parent = target.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Path temp = target.resolveSibling(target.getFileName() + ".tmp");
        try {
            Files.writeString(temp, content, StandardCharsets.UTF_8);
            try {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
        JsonObject out = new JsonObject();
        out.addProperty("file", relative);
        out.addProperty("backupId", backup.id());
        out.addProperty("diff", ConfigDiff.unified(oldContent, content, maxChars));
        out.addProperty("restartHint", true);
        return out;
    }

    public JsonObject restore(BackupStore.BackupRef ref) throws Exception {
        if (ref == null) {
            throw new IllegalArgumentException("Backup is missing");
        }
        if (!"raw".equals(BackupStore.stringField(ref.manifest(), "kind"))) {
            throw new IllegalArgumentException("Backup is not a raw config backup");
        }
        JsonObject metadata = ref.manifest().has("metadata") && ref.manifest().get("metadata").isJsonObject()
                ? ref.manifest().getAsJsonObject("metadata") : new JsonObject();
        String relative = BackupStore.stringField(metadata, "file");
        if (relative == null || relative.isBlank()) {
            throw new IllegalArgumentException("Raw config backup is missing its target path");
        }
        Path target = ConfigWriteGuard.validateRawTarget(configDir, relative);
        if (ref.manifest().has("file")) {
            backups.restoreCopy(ref, target);
        } else {
            Files.deleteIfExists(target);
        }
        JsonObject out = new JsonObject();
        out.addProperty("file", relative);
        out.addProperty("backupId", ref.id());
        return out;
    }

    private Validated validate(String file, String content) throws IOException {
        Path target = ConfigWriteGuard.validateRawTarget(configDir, file);
        if (content == null) {
            throw new IllegalArgumentException("Config content must not be null");
        }
        if (content.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
            throw new IllegalArgumentException("Config content is too large (max " + MAX_BYTES + " bytes)");
        }
        String oldContent = Files.isRegularFile(target) ? Files.readString(target, StandardCharsets.UTF_8) : "";
        if (FileTools.containsSensitiveData(oldContent) || FileTools.containsSensitiveData(content)) {
            throw new IllegalArgumentException(
                    "Refusing to write a raw config file that contains sensitive data; edit it manually");
        }
        String lower = target.getFileName().toString().toLowerCase(Locale.ROOT);
        if (lower.endsWith(".json")) {
            try {
                JsonElement parsed = JsonParser.parseString(content);
                if (parsed == null || !(parsed.isJsonObject() || parsed.isJsonArray())) {
                    throw new IllegalArgumentException("JSON config must be an object or array");
                }
            } catch (IllegalArgumentException e) {
                throw e;
            } catch (RuntimeException e) {
                throw new IllegalArgumentException("Invalid JSON: " + safeMessage(e));
            }
        } else if (lower.endsWith(".toml")) {
            try {
                new TomlParser().parse(content);
            } catch (RuntimeException e) {
                throw new IllegalArgumentException("Invalid TOML: " + safeMessage(e));
            }
        }
        return new Validated(target, oldContent);
    }

    private record Validated(Path target, String oldContent) {
    }

    private static String safeMessage(Throwable t) {
        String message = t.getMessage();
        return message == null || message.isBlank() ? t.getClass().getSimpleName() : message;
    }
}
