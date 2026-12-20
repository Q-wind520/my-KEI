package top.qwind.mykei.knowledge;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class RecipeIndex {
    private final List<RecipeEntry> entries;

    public RecipeIndex(List<RecipeEntry> entries) {
        this.entries = entries == null ? List.of() : List.copyOf(entries);
    }

    public List<RecipeEntry> all() {
        return entries;
    }

    public List<RecipeEntry> findByOutput(String query, int limit) {
        if (limit <= 0) {
            return List.of();
        }
        record Scored(RecipeEntry entry, int score) {
        }
        List<Scored> scored = new ArrayList<>();
        for (RecipeEntry entry : entries) {
            int score = SearchUtils.score(query, entry.outputId(), entry.outputName(), entry.id());
            if (score > 0) {
                scored.add(new Scored(entry, score));
            }
        }
        scored.sort(Comparator.comparingInt(Scored::score).reversed()
                .thenComparing(s -> s.entry().outputName(), String.CASE_INSENSITIVE_ORDER)
                .thenComparing(s -> s.entry().id()));
        return scored.stream().limit(limit).map(Scored::entry).toList();
    }

    public List<RecipeEntry> findByIngredient(String query, int limit) {
        if (limit <= 0) {
            return List.of();
        }
        record Scored(RecipeEntry entry, int score) {
        }
        List<Scored> scored = new ArrayList<>();
        for (RecipeEntry entry : entries) {
            int best = 0;
            for (List<RecipeIngredient> slot : entry.ingredients()) {
                for (RecipeIngredient ingredient : slot) {
                    best = Math.max(best, SearchUtils.score(query, ingredient.id(), ingredient.name()));
                }
            }
            if (best > 0) {
                scored.add(new Scored(entry, best));
            }
        }
        scored.sort(Comparator.comparingInt(Scored::score).reversed()
                .thenComparing(s -> s.entry().outputName(), String.CASE_INSENSITIVE_ORDER)
                .thenComparing(s -> s.entry().id()));
        return scored.stream().limit(limit).map(Scored::entry).toList();
    }

    public List<RecipeEntry> findCraftable(Map<String, Integer> inventoryCounts, int limit) {
        if (limit <= 0 || inventoryCounts == null || inventoryCounts.isEmpty()) {
            return List.of();
        }
        List<RecipeEntry> result = new ArrayList<>();
        for (RecipeEntry entry : entries) {
            if (result.size() >= limit) {
                break;
            }
            if (entry.ingredients().isEmpty()) {
                continue;
            }
            if (canCraft(entry.ingredients(), inventoryCounts)) {
                result.add(entry);
            }
        }
        return result;
    }

    private static boolean canCraft(List<List<RecipeIngredient>> ingredients, Map<String, Integer> inventoryCounts) {
        List<List<RecipeIngredient>> slots = new ArrayList<>(ingredients);
        slots.sort(Comparator.comparingInt(List::size));
        return trySlot(slots, 0, new HashMap<>(inventoryCounts), new int[]{100000});
    }

    private static boolean trySlot(List<List<RecipeIngredient>> slots, int index, Map<String, Integer> counts, int[] budget) {
        if (index >= slots.size()) {
            return true;
        }
        if (--budget[0] <= 0) {
            return false;
        }
        List<RecipeIngredient> slot = slots.get(index);
        if (slot == null || slot.isEmpty()) {
            return false;
        }
        for (RecipeIngredient ingredient : slot) {
            int need = Math.max(1, ingredient.count());
            int have = counts.getOrDefault(ingredient.id(), 0);
            if (have >= need) {
                counts.put(ingredient.id(), have - need);
                if (trySlot(slots, index + 1, counts, budget)) {
                    return true;
                }
                counts.put(ingredient.id(), have);
            }
        }
        return false;
    }
}
