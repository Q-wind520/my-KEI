package top.qwind.mykei.client;

import com.sun.management.OperatingSystemMXBean;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.opengl.GL11;

/**
 * Collects live player and machine/game metrics for the KEI OS right sidebar.
 * Must be sampled on the Minecraft client thread.
 */
public final class KeiSidebarCollector {
    public record PlayerStatus(boolean inWorld, String name, float health, float maxHealth, float absorption,
                               int armor, int food, float saturation, int usedSlots, int totalSlots, int totalItems,
                               String selectedItem, double x, double y, double z, String dimension,
                               String facing, float yaw, float pitch) {
        public static PlayerStatus empty() {
            return new PlayerStatus(false, "", 0, 0, 0, 0, 0, 0, 0, 0, 0, "", 0, 0, 0, "",
                    "north", 0, 0);
        }
    }

    public record SystemStatus(int fps, double tps, int onlinePlayers, String cpuName, int cpuCores,
                               double cpuLoadPercent, String gpuName, long systemRamUsed, long systemRamTotal,
                               long javaUsed, long javaMax) {
        public static SystemStatus empty() {
            return new SystemStatus(0, -1, 0, "N/A", 0, -1, "N/A", 0, 0, 0, 0);
        }
    }

    public record Snapshot(PlayerStatus player, SystemStatus system) {
    }

    private static final long REFRESH_MS = 250L;

    private long lastRefreshMs;
    private Snapshot cached;
    private String cpuName;
    private String gpuName;
    private long totalRam = -1;
    private long freeRam = -1;
    private double cpuLoad = -1;

    public Snapshot sample() {
        long now = System.currentTimeMillis();
        if (cached == null || now - lastRefreshMs >= REFRESH_MS) {
            cached = new Snapshot(collectPlayer(), collectSystem());
            lastRefreshMs = now;
        }
        return cached;
    }

    private PlayerStatus collectPlayer() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null || minecraft.player == null || minecraft.level == null) {
            return PlayerStatus.empty();
        }
        LocalPlayer player = minecraft.player;
        ClientLevel level = minecraft.level;
        int usedSlots = 0;
        int totalItems = 0;
        List<ItemStack> items = player.getInventory().items;
        for (ItemStack stack : items) {
            if (!stack.isEmpty()) {
                usedSlots++;
                totalItems += stack.getCount();
            }
        }
        ItemStack selected = player.getInventory().getSelected();
        String selectedLabel = selected.isEmpty() ? ""
                : selected.getHoverName().getString() + " x" + selected.getCount();
        return new PlayerStatus(
                true,
                player.getScoreboardName(),
                player.getHealth(),
                player.getMaxHealth(),
                player.getAbsorptionAmount(),
                player.getArmorValue(),
                player.getFoodData().getFoodLevel(),
                player.getFoodData().getSaturationLevel(),
                usedSlots,
                items.size(),
                totalItems,
                selectedLabel,
                player.getX(),
                player.getY(),
                player.getZ(),
                level.dimension().location().toString(),
                player.getDirection().getName(),
                player.getYRot(),
                player.getXRot());
    }

    private SystemStatus collectSystem() {
        Minecraft minecraft = Minecraft.getInstance();
        int fps = 0;
        double tps = -1;
        int onlinePlayers = 0;
        if (minecraft != null) {
            fps = minecraft.getFps();
            MinecraftServer server = minecraft.getSingleplayerServer();
            if (server != null) {
                tps = tpsFromAverageTickMs(server.getAverageTickTime());
            }
            ClientPacketListener connection = minecraft.getConnection();
            if (connection != null) {
                onlinePlayers = connection.getOnlinePlayers().size();
            } else if (minecraft.level != null) {
                onlinePlayers = minecraft.level.players().size();
            }
        }
        ensureStaticInfo();
        try {
            OperatingSystemMXBean os = ManagementFactory.getPlatformMXBean(OperatingSystemMXBean.class);
            if (os != null) {
                cpuLoad = os.getCpuLoad();
                totalRam = os.getTotalMemorySize();
                freeRam = os.getFreeMemorySize();
            }
        } catch (RuntimeException ignored) {
        }
        long systemUsed = totalRam > 0 && freeRam >= 0 ? Math.max(0, totalRam - freeRam) : 0;
        long javaUsed = Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory();
        long javaMax = Runtime.getRuntime().maxMemory();
        double cpuPercent = cpuLoad >= 0 ? cpuLoad * 100.0 : -1;
        return new SystemStatus(
                fps,
                tps,
                onlinePlayers,
                cpuName == null ? "N/A" : cpuName,
                Runtime.getRuntime().availableProcessors(),
                cpuPercent,
                gpuName == null ? "N/A" : gpuName,
                systemUsed,
                Math.max(0, totalRam),
                javaUsed,
                javaMax);
    }

    private void ensureStaticInfo() {
        if (cpuName == null) {
            cpuName = readCpuName();
        }
        if (gpuName == null) {
            try {
                String renderer = GL11.glGetString(GL11.GL_RENDERER);
                gpuName = renderer == null || renderer.isBlank() ? "N/A" : renderer;
            } catch (Throwable t) {
                gpuName = "N/A";
            }
        }
    }

    private static String readCpuName() {
        String fallback = System.getProperty("os.arch", "N/A");
        try {
            Path cpuInfo = Path.of("/proc/cpuinfo");
            if (Files.isReadable(cpuInfo)) {
                try (var lines = Files.lines(cpuInfo, StandardCharsets.UTF_8)) {
                    return lines.filter(line -> line.toLowerCase(Locale.ROOT).startsWith("model name"))
                            .findFirst()
                            .map(line -> {
                                int idx = line.indexOf(':');
                                return idx >= 0 ? line.substring(idx + 1).trim() : line.trim();
                            })
                            .filter(name -> !name.isBlank())
                            .orElse(fallback);
                }
            }
        } catch (Exception ignored) {
        }
        return fallback;
    }

    public static double tpsFromAverageTickMs(float averageTickMs) {
        if (averageTickMs <= 0f) {
            return 20.0;
        }
        return Math.min(20.0, 1000.0 / averageTickMs);
    }

    public static String formatBytes(long bytes) {
        if (bytes < 1024) {
            return bytes + " B";
        }
        String[] units = {"KB", "MB", "GB", "TB"};
        double value = bytes;
        int unit = -1;
        do {
            value /= 1024.0;
            unit++;
        } while (value >= 1024.0 && unit < units.length - 1);
        return String.format(Locale.ROOT, "%.1f %s", value, units[unit]);
    }

    public static String formatDuration(long millis) {
        if (millis < 1000) {
            return millis + " ms";
        }
        return String.format(Locale.ROOT, "%.1f s", millis / 1000.0);
    }
}
