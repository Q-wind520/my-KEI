package top.qwind.mykei.action;

import java.util.Locale;
import net.minecraft.core.BlockPos;

public final class CraftingRules {
    private CraftingRules() {
    }

    public static int requiredCrafts(int desiredOutput, int outputPerCraft) {
        if (desiredOutput <= 0) {
            throw new IllegalArgumentException("Requested output count must be positive");
        }
        if (outputPerCraft <= 0) {
            throw new IllegalArgumentException("Recipe output count must be positive");
        }
        return (desiredOutput + outputPerCraft - 1) / outputPerCraft;
    }

    public static boolean withinRadius(BlockPos origin, BlockPos target, double radius) {
        if (origin == null || target == null || !Double.isFinite(radius) || radius <= 0.0) {
            return false;
        }
        double dx = origin.getX() - target.getX();
        double dy = origin.getY() - target.getY();
        double dz = origin.getZ() - target.getZ();
        return dx * dx + dy * dy + dz * dz <= radius * radius;
    }

    public static boolean matchesOutput(String query, String recipeId, String outputId, String outputName) {
        if (query == null || query.isBlank()) {
            return false;
        }
        String needle = query.trim().toLowerCase(Locale.ROOT);
        if (recipeId != null && recipeId.toLowerCase(Locale.ROOT).equals(needle)) {
            return true;
        }
        if (outputId != null) {
            String normalizedId = outputId.toLowerCase(Locale.ROOT);
            if (normalizedId.equals(needle)) {
                return true;
            }
            int colon = normalizedId.indexOf(':');
            if (colon >= 0 && colon + 1 < normalizedId.length()
                    && normalizedId.substring(colon + 1).equals(needle)) {
                return true;
            }
        }
        if (outputName != null && !outputName.isBlank()) {
            String normalizedName = outputName.toLowerCase(Locale.ROOT);
            if (normalizedName.equals(needle) || normalizedName.contains(needle)) {
                return true;
            }
        }
        return false;
    }
}
