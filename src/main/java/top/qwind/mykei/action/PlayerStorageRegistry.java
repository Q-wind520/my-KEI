package top.qwind.mykei.action;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;

public final class PlayerStorageRegistry {
    private final List<PlayerStorageProvider> providers;

    public PlayerStorageRegistry(List<PlayerStorageProvider> providers) {
        this.providers = providers == null ? List.of() : List.copyOf(providers);
    }

    public static PlayerStorageRegistry defaults() {
        return new PlayerStorageRegistry(List.of(
                new CuriosStorageProvider(),
                new SophisticatedBackpacksStorageProvider(),
                new ToolBeltStorageProvider(),
                new GenericItemHandlerStorageProvider()));
    }

    public List<PlayerStorageProvider> providers() {
        return providers;
    }

    public List<String> providerIds() {
        return providers.stream().map(PlayerStorageProvider::id).toList();
    }

    public List<StorageContainerHandle> collect(ServerPlayer player) {
        List<StorageContainerHandle> result = new ArrayList<>();
        if (player == null) {
            return result;
        }
        for (PlayerStorageProvider provider : providers) {
            try {
                if (provider.available()) {
                    provider.collect(player, result);
                }
            } catch (RuntimeException ignored) {
            }
        }
        return result;
    }
}
