package top.qwind.mykei.knowledge;

import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class QuestProgressRegistry {
    public record Snapshot(String provider, boolean available, Map<String, QuestProgressProvider.QuestProgress> progress,
                           String error) {
        public Snapshot {
            progress = progress == null ? Map.of() : Map.copyOf(progress);
            error = error == null ? "" : error;
        }
    }

    private final List<QuestProgressProvider> providers;

    public QuestProgressRegistry(List<QuestProgressProvider> providers) {
        this.providers = providers == null ? List.of() : List.copyOf(providers);
    }

    public static QuestProgressRegistry empty() {
        return new QuestProgressRegistry(List.of());
    }

    public static QuestProgressRegistry defaults() {
        return new QuestProgressRegistry(List.of(new FtbQuestsProgressProvider()));
    }

    public List<String> providerIds() {
        List<String> ids = new ArrayList<>();
        for (QuestProgressProvider provider : providers) {
            if (isAvailable(provider)) {
                ids.add(provider.id());
            }
        }
        return List.copyOf(ids);
    }

    public Optional<QuestProgressProvider> activeProvider() {
        for (QuestProgressProvider provider : providers) {
            if (isAvailable(provider)) {
                return Optional.of(provider);
            }
        }
        return Optional.empty();
    }

    public Snapshot read(Collection<String> questIds) {
        Optional<QuestProgressProvider> active = activeProvider();
        if (active.isEmpty()) {
            return new Snapshot("", false, Map.of(), "");
        }
        QuestProgressProvider provider = active.get();
        try {
            Map<String, QuestProgressProvider.QuestProgress> result = provider.progress(questIds);
            return new Snapshot(provider.id(), true, result == null ? Map.of() : result, "");
        } catch (Throwable t) {
            return new Snapshot(provider.id(), false, Map.of(), message(t));
        }
    }

    public Optional<JsonObject> currentScreen() {
        Optional<QuestProgressProvider> active = activeProvider();
        if (active.isEmpty()) {
            return Optional.empty();
        }
        try {
            Optional<JsonObject> screen = active.get().currentScreen();
            return screen == null ? Optional.empty() : screen;
        } catch (Throwable t) {
            return Optional.empty();
        }
    }

    private static boolean isAvailable(QuestProgressProvider provider) {
        if (provider == null) {
            return false;
        }
        try {
            return provider.available();
        } catch (Throwable t) {
            return false;
        }
    }

    private static String message(Throwable t) {
        String message = t.getMessage();
        return message == null || message.isBlank() ? t.getClass().getSimpleName() : message;
    }
}
