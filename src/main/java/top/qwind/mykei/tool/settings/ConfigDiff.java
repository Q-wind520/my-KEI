package top.qwind.mykei.tool.settings;

import java.util.ArrayList;
import java.util.List;

public final class ConfigDiff {
    private ConfigDiff() {
    }

    public static String unified(String oldText, String newText, int maxChars) {
        String oldValue = oldText == null ? "" : oldText;
        String newValue = newText == null ? "" : newText;
        if (oldValue.equals(newValue)) {
            return "(no changes)";
        }
        String[] oldLines = oldValue.split("\n", -1);
        String[] newLines = newValue.split("\n", -1);
        int prefix = 0;
        while (prefix < oldLines.length && prefix < newLines.length
                && oldLines[prefix].equals(newLines[prefix])) {
            prefix++;
        }
        int suffix = 0;
        while (suffix < oldLines.length - prefix && suffix < newLines.length - prefix
                && oldLines[oldLines.length - 1 - suffix].equals(newLines[newLines.length - 1 - suffix])) {
            suffix++;
        }
        List<String> out = new ArrayList<>();
        int contextStart = Math.max(0, prefix - 2);
        for (int i = contextStart; i < prefix; i++) {
            out.add("  " + oldLines[i]);
        }
        if (!oldValue.isEmpty()) {
            for (int i = prefix; i < oldLines.length - suffix; i++) {
                out.add("- " + oldLines[i]);
            }
        }
        if (!newValue.isEmpty()) {
            for (int i = prefix; i < newLines.length - suffix; i++) {
                out.add("+ " + newLines[i]);
            }
        }
        for (int i = oldLines.length - suffix; i < Math.min(oldLines.length, oldLines.length - suffix + 2); i++) {
            out.add("  " + oldLines[i]);
        }
        String joined = String.join("\n", out);
        int limit = Math.max(0, maxChars);
        if (joined.length() > limit) {
            joined = joined.substring(0, limit) + "\n...(truncated)";
        }
        return joined;
    }
}
