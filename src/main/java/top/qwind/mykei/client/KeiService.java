package top.qwind.mykei.client;

import com.google.gson.Gson;
import java.net.http.HttpClient;
import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.Executors;
import net.minecraftforge.fml.loading.FMLPaths;
import top.qwind.mykei.action.ActionController;
import top.qwind.mykei.action.BlockActions;
import top.qwind.mykei.action.ChatActions;
import top.qwind.mykei.action.ClientChatActions;
import top.qwind.mykei.action.ContainerActions;
import top.qwind.mykei.action.EntityActions;
import top.qwind.mykei.action.InputActions;
import top.qwind.mykei.action.InventoryActions;
import top.qwind.mykei.action.ServerBlockActions;
import top.qwind.mykei.action.ServerContainerActions;
import top.qwind.mykei.action.ServerEntityActions;
import top.qwind.mykei.action.ServerPlayerActions;
import top.qwind.mykei.action.ServerInventoryActions;
import top.qwind.mykei.action.ServerStorageActions;
import top.qwind.mykei.action.StorageActions;
import top.qwind.mykei.agent.ChatModel;
import top.qwind.mykei.agent.OpenAiClient;
import top.qwind.mykei.config.KeiConfig;
import top.qwind.mykei.knowledge.MinecraftKnowledgeBase;
import top.qwind.mykei.session.SessionStore;
import top.qwind.mykei.tool.ConfirmationHandler;
import top.qwind.mykei.tool.ToolRegistry;
import top.qwind.mykei.tool.game.BlockMineTool;
import top.qwind.mykei.tool.game.BlockUseManyTool;
import top.qwind.mykei.tool.game.BlockUseTool;
import top.qwind.mykei.tool.game.ChatSendTool;
import top.qwind.mykei.tool.game.CommandRunTool;
import top.qwind.mykei.tool.game.ContainerPutAllTool;
import top.qwind.mykei.tool.game.ContainerPutTool;
import top.qwind.mykei.tool.game.ContainerReadTool;
import top.qwind.mykei.tool.game.ContainerTakeAllTool;
import top.qwind.mykei.tool.game.ContainerTakeTool;
import top.qwind.mykei.tool.game.CommandService;
import top.qwind.mykei.tool.game.EntityAttackTool;
import top.qwind.mykei.tool.game.EntityInteractTool;
import top.qwind.mykei.tool.game.GameQueries;
import top.qwind.mykei.tool.game.InputClickTool;
import top.qwind.mykei.tool.game.InputKeyTool;
import top.qwind.mykei.tool.game.InputMouseMoveTool;
import top.qwind.mykei.tool.game.InputScrollTool;
import top.qwind.mykei.tool.game.InputTextTool;
import top.qwind.mykei.tool.game.InventoryCraftTool;
import top.qwind.mykei.tool.game.InventoryMoveTool;
import top.qwind.mykei.tool.game.InventorySelectTool;
import top.qwind.mykei.tool.game.ItemUseTool;
import top.qwind.mykei.tool.game.GameStateTool;
import top.qwind.mykei.tool.game.GuiScreenTool;
import top.qwind.mykei.tool.game.MinecraftGameQueries;
import top.qwind.mykei.tool.game.PlayerInventoryTool;
import top.qwind.mykei.tool.game.PlayerLookAtTool;
import top.qwind.mykei.tool.game.PlayerMoveToTool;
import top.qwind.mykei.tool.game.PlayerRotateTool;
import top.qwind.mykei.tool.game.PlayerStateTool;
import top.qwind.mykei.tool.game.ScreenScreenshotTool;
import top.qwind.mykei.tool.game.SettingsGetTool;
import top.qwind.mykei.tool.game.StorageListTool;
import top.qwind.mykei.tool.game.StoragePutAllTool;
import top.qwind.mykei.tool.game.StoragePutTool;
import top.qwind.mykei.tool.game.StorageReadTool;
import top.qwind.mykei.tool.game.StorageTakeAllTool;
import top.qwind.mykei.tool.game.StorageTakeTool;
import top.qwind.mykei.tool.game.WorldScanTool;
import top.qwind.mykei.tool.knowledge.ConfigReadTool;
import top.qwind.mykei.tool.knowledge.ItemsInfoTool;
import top.qwind.mykei.tool.knowledge.ItemsSearchTool;
import top.qwind.mykei.tool.knowledge.LogsSearchTool;
import top.qwind.mykei.tool.knowledge.LogsTailTool;
import top.qwind.mykei.tool.knowledge.ModsListTool;
import top.qwind.mykei.tool.knowledge.QuestChapterTool;
import top.qwind.mykei.tool.knowledge.QuestChaptersTool;
import top.qwind.mykei.tool.knowledge.QuestProgressTool;
import top.qwind.mykei.tool.knowledge.QuestsSearchTool;
import top.qwind.mykei.tool.knowledge.RecipesCraftableTool;
import top.qwind.mykei.tool.knowledge.RecipesLookupTool;
import top.qwind.mykei.tool.knowledge.RecipesUsageTool;
import top.qwind.mykei.tool.settings.BackupStore;
import top.qwind.mykei.tool.settings.ConfigListTool;
import top.qwind.mykei.tool.settings.ConfigWriteTool;
import top.qwind.mykei.tool.settings.MinecraftForgeConfigAccess;
import top.qwind.mykei.tool.settings.MinecraftOptionsAccess;
import top.qwind.mykei.tool.settings.RawConfigService;
import top.qwind.mykei.tool.settings.SettingsManager;
import top.qwind.mykei.tool.settings.SettingsRollbackTool;
import top.qwind.mykei.tool.settings.SettingsSetTool;
import top.qwind.mykei.tool.web.WebSearchTool;
import top.qwind.mykei.web.WebSearchClient;

public final class KeiService {
    private static KeiChatController controller;
    private static ClientActionGate actionGate;
    private static InputSimulator inputSimulator;
    private static FallbackSession fallbackSession;

    private KeiService() {
    }

    public static synchronized KeiChatController controller() {
        if (controller == null) {
            controller = create();
        }
        return controller;
    }

    public static synchronized void reset() {
        controller = null;
        actionGate = null;
        inputSimulator = null;
        fallbackSession = null;
    }

    public static synchronized KeiChatController controllerIfCreated() {
        return controller;
    }

    public static synchronized FallbackSession fallbackSession() {
        return fallbackSession;
    }

    public static synchronized ActionController actionController() {
        return actionGate == null ? null : actionGate.controller();
    }

    public static synchronized void releaseInputIfIdle() {
        if (inputSimulator == null) {
            return;
        }
        if (controller == null || !controller.isRunning()) {
            if (inputSimulator.hasHeldInput()) {
                inputSimulator.releaseAll();
            }
        }
    }

    public static synchronized boolean stopActive() {
        if (controller == null) {
            return false;
        }
        controller.stop();
        if (actionGate != null) {
            actionGate.controller().cancel();
        }
        InputSimulator.clearPendingRelease();
        if (inputSimulator != null) {
            inputSimulator.releaseAll();
        }
        if (fallbackSession != null) {
            fallbackSession.reset();
        }
        return true;
    }

    private static KeiChatController create() {
        Path gameDir = FMLPaths.GAMEDIR.get();
        Path configDir = FMLPaths.CONFIGDIR.get();
        String apiKey = KeiConfig.apiKey() == null ? "" : KeiConfig.apiKey().trim();

        ToolRegistry registry = new ToolRegistry(
                gameDir.resolve("mykei").resolve("audit"),
                ConfirmationHandler.denyAll(),
                KeiConfig.maxToolResultChars(),
                KeiConfig::confirmWrites,
                apiKey);

        ClientActionGate gate = new ClientActionGate();
        actionGate = gate;
        registry.setActionGate(gate);

        GameQueries queries = new MinecraftGameQueries(gameDir);
        StorageActions storageActions = new ServerStorageActions();
        registry.register(new GameStateTool(queries));
        registry.register(new PlayerStateTool(queries));
        registry.register(new PlayerInventoryTool(queries, storageActions));
        registry.register(new SettingsGetTool(queries));
        registry.register(new GuiScreenTool(queries));
        registry.register(new ScreenScreenshotTool(queries));
        registry.register(new WorldScanTool(queries));
        registry.register(new CommandRunTool(new CommandService()));
        BlockActions blockActions = new ServerBlockActions();
        registry.register(new BlockUseTool(blockActions));
        registry.register(new BlockUseManyTool(blockActions));
        registry.register(new BlockMineTool(blockActions));
        registry.register(new ItemUseTool(blockActions));
        top.qwind.mykei.action.PlayerActions playerActions = new ServerPlayerActions();
        registry.register(new PlayerMoveToTool(playerActions));
        registry.register(new PlayerLookAtTool(playerActions));
        registry.register(new PlayerRotateTool(playerActions));
        EntityActions entityActions = new ServerEntityActions();
        registry.register(new EntityInteractTool(entityActions));
        registry.register(new EntityAttackTool(entityActions));
        InventoryActions inventoryActions = new ServerInventoryActions();
        registry.register(new InventorySelectTool(inventoryActions));
        registry.register(new InventoryMoveTool(inventoryActions));
        registry.register(new InventoryCraftTool(inventoryActions));
        ContainerActions containerActions = new ServerContainerActions();
        registry.register(new ContainerReadTool(containerActions));
        registry.register(new ContainerTakeTool(containerActions));
        registry.register(new ContainerPutTool(containerActions));
        registry.register(new ContainerTakeAllTool(containerActions));
        registry.register(new ContainerPutAllTool(containerActions));
        registry.register(new StorageListTool(storageActions));
        registry.register(new StorageReadTool(storageActions));
        registry.register(new StorageTakeTool(storageActions));
        registry.register(new StoragePutTool(storageActions));
        registry.register(new StorageTakeAllTool(storageActions));
        registry.register(new StoragePutAllTool(storageActions));
        ChatActions chatActions = new ClientChatActions();
        registry.register(new ChatSendTool(chatActions));
        fallbackSession = new FallbackSession();
        InputSimulator simulator = new InputSimulator();
        inputSimulator = simulator;
        registry.register(new InputMouseMoveTool(simulator));
        registry.register(new InputClickTool(simulator));
        registry.register(new InputKeyTool(simulator));
        registry.register(new InputScrollTool(simulator));
        registry.register(new InputTextTool(simulator));

        MinecraftKnowledgeBase knowledge = new MinecraftKnowledgeBase(gameDir);
        registry.register(new ItemsSearchTool(knowledge));
        registry.register(new ItemsInfoTool(knowledge));
        registry.register(new RecipesLookupTool(knowledge));
        registry.register(new RecipesUsageTool(knowledge));
        registry.register(new RecipesCraftableTool(knowledge));
        registry.register(new ModsListTool(knowledge));
        registry.register(new QuestsSearchTool(knowledge));
        registry.register(new QuestChaptersTool(knowledge));
        registry.register(new QuestChapterTool(knowledge));
        registry.register(new QuestProgressTool(knowledge));

        Path logFile = gameDir.resolve("logs").resolve("latest.log");
        registry.setLiveSecretSupplier(KeiConfig::apiKey);
        registry.register(new LogsTailTool(logFile, KeiConfig::apiKey, apiKey));
        registry.register(new LogsSearchTool(logFile, KeiConfig::apiKey, apiKey));
        registry.register(new ConfigReadTool(configDir, KeiConfig::apiKey));

        HttpClient httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build();
        registry.register(new WebSearchTool(new WebSearchClient(httpClient),
                KeiConfig.webSearchUrl(), KeiConfig.webSearchMaxResults()));

        BackupStore backups = new BackupStore(gameDir.resolve("mykei").resolve("backups"));
        RawConfigService rawConfigs = new RawConfigService(configDir, backups, 2000);
        MinecraftForgeConfigAccess forgeConfigs = new MinecraftForgeConfigAccess();
        SettingsManager settingsManager = new SettingsManager(new MinecraftOptionsAccess(), forgeConfigs,
                rawConfigs, backups);
        registry.register(new SettingsSetTool(settingsManager));
        registry.register(new SettingsRollbackTool(settingsManager));
        registry.register(new ConfigListTool(forgeConfigs));
        registry.register(new ConfigWriteTool(settingsManager, rawConfigs));

        ChatModel model = new OpenAiClient(
                () -> KeiConfig.apiUrl(),
                () -> KeiConfig.apiKey(),
                () -> KeiConfig.model(),
                Duration.ofSeconds(KeiConfig.requestTimeoutSeconds()), new Gson());
        SessionStore store = new SessionStore(gameDir.resolve("mykei").resolve("chats"));
        KeiChatController created = new KeiChatController(
                model,
                store,
                registry,
                Executors.newSingleThreadExecutor(r -> {
                    Thread thread = new Thread(r, "mykei-agent");
                    thread.setDaemon(true);
                    return thread;
                }),
                KeiConfig.maxToolRounds(),
                () -> KeiConfig.apiKey(),
                KeiConfig::permissionLevel);
        created.setStopHook(() -> {
            if (actionGate != null) {
                actionGate.controller().cancel();
            }
        });
        registry.setConfirmationHandler(created);
        return created;
    }
}
