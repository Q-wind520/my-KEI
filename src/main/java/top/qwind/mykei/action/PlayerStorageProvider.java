package top.qwind.mykei.action;

import java.util.List;
import net.minecraft.server.level.ServerPlayer;

public interface PlayerStorageProvider {
    String id();

    boolean available();

    void collect(ServerPlayer player, List<StorageContainerHandle> out);
}
