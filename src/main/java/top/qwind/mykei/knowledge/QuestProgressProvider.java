package top.qwind.mykei.knowledge;

import com.google.gson.JsonObject;
import java.time.Instant;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;

public interface QuestProgressProvider {
    String id();

    boolean available();

    Map<String, QuestProgress> progress(Collection<String> questIds) throws Exception;

    default Optional<JsonObject> currentScreen() throws Exception {
        return Optional.empty();
    }

    record QuestProgress(String provider, String questId, boolean started, boolean completed,
                         int progressPercent, long startedAt, long completedAt, boolean unclaimedRewards) {
        public QuestProgress {
            progressPercent = Math.max(0, Math.min(100, progressPercent));
        }

        public void writeTo(JsonObject target) {
            if (target == null) {
                return;
            }
            target.addProperty("progressProvider", provider);
            target.addProperty("completed", completed);
            target.addProperty("started", started);
            target.addProperty("progressPercent", progressPercent);
            if (startedAt > 0) {
                target.addProperty("startedAt", Instant.ofEpochMilli(startedAt).toString());
            }
            if (completedAt > 0) {
                target.addProperty("completedAt", Instant.ofEpochMilli(completedAt).toString());
            }
            target.addProperty("unclaimedRewards", unclaimedRewards);
        }
    }
}
