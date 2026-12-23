package top.qwind.mykei.knowledge;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.lang.reflect.Method;
import java.util.Collection;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.fml.ModList;
import top.qwind.mykei.util.KeiThreads;

/**
 * Optional FTB Quests progress bridge. Uses client-synced TeamData so progress
 * is readable without opening the quest book screen and without a hard compile
 * dependency on FTB Quests.
 */
public final class FtbQuestsProgressProvider implements QuestProgressProvider {
    public static final String ID = "ftbquests";
    private static final String CLIENT_QUEST_FILE = "dev.ftb.mods.ftbquests.client.ClientQuestFile";
    private static final String QUEST_OBJECT = "dev.ftb.mods.ftbquests.quest.QuestObject";
    private static final String QUEST_SCREEN = "dev.ftb.mods.ftbquests.client.gui.quests.QuestScreen";

    @Override
    public String id() {
        return ID;
    }

    @Override
    public boolean available() {
        try {
            if (!ModList.get().isLoaded(ID)) {
                return false;
            }
            Class.forName(CLIENT_QUEST_FILE, false, FtbQuestsProgressProvider.class.getClassLoader());
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    @Override
    public Map<String, QuestProgress> progress(Collection<String> questIds) throws Exception {
        if (questIds == null || questIds.isEmpty()) {
            return Map.of();
        }
        return KeiThreads.callClient(() -> readProgressOnClient(questIds));
    }

    @Override
    public Optional<JsonObject> currentScreen() throws Exception {
        return KeiThreads.callClient(this::readScreenOnClient);
    }

    static long parseQuestId(String raw) {
        if (raw == null) {
            throw new IllegalArgumentException("Quest id is missing");
        }
        String value = raw.trim();
        if (value.startsWith("0x") || value.startsWith("0X")) {
            value = value.substring(2);
        }
        if (value.isEmpty()) {
            throw new IllegalArgumentException("Quest id is blank");
        }
        try {
            return Long.parseUnsignedLong(value, 16);
        } catch (NumberFormatException e) {
            return Long.parseLong(value);
        }
    }

    static String formatQuestId(long id) {
        return String.format(Locale.ROOT, "%016X", id);
    }

    private Map<String, QuestProgress> readProgressOnClient(Collection<String> questIds) throws Exception {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null || minecraft.player == null) {
            throw new IllegalStateException("Player is not in a world");
        }
        Class<?> clientQuestFileClass = Class.forName(CLIENT_QUEST_FILE);
        if (!(boolean) clientQuestFileClass.getMethod("exists").invoke(null)) {
            throw new IllegalStateException("FTB Quests progress is not synchronized yet");
        }
        Object clientQuestFile = clientQuestFileClass.getField("INSTANCE").get(null);
        if (clientQuestFile == null) {
            throw new IllegalStateException("FTB Quests client data is unavailable");
        }
        Object teamData = clientQuestFileClass.getField("selfTeamData").get(clientQuestFile);
        Class<?> teamDataType = Class.forName("dev.ftb.mods.ftbquests.quest.TeamData");
        if (teamData == null) {
            teamData = teamDataType.getMethod("get", Player.class).invoke(null, minecraft.player);
        }
        if (teamData == null) {
            throw new IllegalStateException("FTB Quests team data is unavailable");
        }
        Class<?> questObjectClass = Class.forName(QUEST_OBJECT);
        Method getQuest = clientQuestFileClass.getMethod("getQuest", long.class);
        Method isStarted = teamDataType.getMethod("isStarted", questObjectClass);
        Method isCompleted = teamDataType.getMethod("isCompleted", questObjectClass);
        Method relativeProgress = teamDataType.getMethod("getRelativeProgress", questObjectClass);
        Method getStartedTime = teamDataType.getMethod("getStartedTime", long.class);
        Method getCompletedTime = teamDataType.getMethod("getCompletedTime", long.class);
        Method hasUnclaimedRewards = teamDataType.getMethod("hasUnclaimedRewards", UUID.class, questObjectClass);
        UUID playerId = minecraft.player.getUUID();

        Map<String, QuestProgress> result = new LinkedHashMap<>();
        for (String rawId : questIds) {
            long id;
            try {
                id = parseQuestId(rawId);
            } catch (RuntimeException ignored) {
                continue;
            }
            Object quest = getQuest.invoke(clientQuestFile, id);
            if (quest == null) {
                continue;
            }
            boolean started = Boolean.TRUE.equals(isStarted.invoke(teamData, quest));
            boolean completed = Boolean.TRUE.equals(isCompleted.invoke(teamData, quest));
            int progressPercent = relativeProgress.invoke(teamData, quest) instanceof Number number
                    ? number.intValue() : 0;
            long startedAt = dateMillis(getStartedTime.invoke(teamData, id));
            long completedAt = dateMillis(getCompletedTime.invoke(teamData, id));
            boolean unclaimed = Boolean.TRUE.equals(hasUnclaimedRewards.invoke(teamData, playerId, quest));
            result.put(rawId, new QuestProgress(ID, rawId, started, completed, progressPercent,
                    startedAt, completedAt, unclaimed));
        }
        return result;
    }

    private Optional<JsonObject> readScreenOnClient() throws Exception {
        Class<?> clientQuestFileClass = Class.forName(CLIENT_QUEST_FILE);
        if (!(boolean) clientQuestFileClass.getMethod("exists").invoke(null)) {
            return Optional.empty();
        }
        Object clientQuestFile = clientQuestFileClass.getField("INSTANCE").get(null);
        if (clientQuestFile == null) {
            return Optional.empty();
        }
        Object optionalScreen = clientQuestFileClass.getMethod("getQuestScreen").invoke(clientQuestFile);
        if (!(optionalScreen instanceof Optional<?> optional) || optional.isEmpty()) {
            return Optional.empty();
        }
        Object screen = optional.get();
        JsonObject out = new JsonObject();
        out.addProperty("provider", ID);
        out.addProperty("screenClass", screen.getClass().getSimpleName());
        Class<?> questScreenClass = Class.forName(QUEST_SCREEN);
        Object viewed = questScreenClass.getMethod("getViewedQuest").invoke(screen);
        if (viewed != null) {
            out.addProperty("viewedQuestId", formatQuestId(questId(viewed)));
        }
        Object selected = questScreenClass.getMethod("getSelectedQuests").invoke(screen);
        if (selected instanceof Collection<?> collection && !collection.isEmpty()) {
            JsonArray ids = new JsonArray();
            for (Object entry : collection) {
                if (entry != null) {
                    ids.add(formatQuestId(questId(entry)));
                }
            }
            if (!ids.isEmpty()) {
                out.add("selectedQuestIds", ids);
            }
        }
        return Optional.of(out);
    }

    private static long questId(Object questObject) throws Exception {
        Object value = questObject.getClass().getMethod("getId").invoke(questObject);
        return value instanceof Number number ? number.longValue() : 0L;
    }

    private static long dateMillis(Object value) {
        if (value instanceof Optional<?> optional && optional.isPresent() && optional.get() instanceof Date date) {
            return date.getTime();
        }
        return 0L;
    }
}
