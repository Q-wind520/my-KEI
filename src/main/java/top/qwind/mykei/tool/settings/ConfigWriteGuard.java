package top.qwind.mykei.tool.settings;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.Locale;

public final class ConfigWriteGuard {
    private ConfigWriteGuard() {
    }

    public static Path validateRawTarget(Path configDir, String relative) {
        if (configDir == null) {
            throw new IllegalArgumentException("Config directory is missing");
        }
        if (relative == null || relative.isBlank()) {
            throw new IllegalArgumentException("Path must not be empty");
        }
        Path rel;
        try {
            rel = Path.of(relative);
        } catch (InvalidPathException e) {
            throw new IllegalArgumentException("Invalid path");
        }
        if (rel.isAbsolute()) {
            throw new IllegalArgumentException("Absolute paths are not allowed");
        }
        Path base = configDir.toAbsolutePath().normalize();
        Path candidate = base.resolve(rel).normalize();
        if (candidate.equals(base) || !candidate.startsWith(base)) {
            throw new IllegalArgumentException("Path escapes config directory");
        }
        Path fileName = candidate.getFileName();
        String name = fileName == null ? "" : fileName.toString();
        if ("mykei-client.toml".equalsIgnoreCase(name)) {
            throw new IllegalArgumentException("mykei-client.toml is protected; use KEI OS settings");
        }
        if (name.toLowerCase(Locale.ROOT).endsWith(".tmp")) {
            throw new IllegalArgumentException("Temporary files are not allowed");
        }
        Path realBase;
        try {
            realBase = Files.exists(base) ? base.toRealPath() : base;
        } catch (IOException e) {
            throw new IllegalArgumentException("Cannot resolve config directory", e);
        }
        Path current = base;
        for (Path part : base.relativize(candidate)) {
            current = current.resolve(part);
            if (Files.isSymbolicLink(current)) {
                throw new IllegalArgumentException("Symlinks are not allowed in config paths");
            }
            if (Files.exists(current)) {
                try {
                    Path real = current.toRealPath();
                    if (!real.startsWith(realBase)) {
                        throw new IllegalArgumentException("Path escapes config directory");
                    }
                } catch (IOException e) {
                    throw new IllegalArgumentException("Cannot resolve path", e);
                }
            }
        }
        return candidate;
    }

    public static boolean isSensitiveKey(String key) {
        if (key == null) {
            return false;
        }
        String lower = key.toLowerCase(Locale.ROOT);
        String compact = lower.replace("_", "").replace("-", "");
        if (compact.contains("apikey") || compact.contains("secret") || compact.contains("token")
                || compact.contains("password") || compact.contains("passwd")
                || compact.contains("credential") || compact.contains("privatekey")
                || compact.contains("accesskey") || compact.contains("authorization")) {
            return true;
        }
        String[] parts = lower.split("[./\\\\]");
        if (parts.length > 0) {
            String last = parts[parts.length - 1].replace("_", "").replace("-", "");
            return "key".equals(last);
        }
        return false;
    }
}
