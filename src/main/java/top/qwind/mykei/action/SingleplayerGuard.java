package top.qwind.mykei.action;

public final class SingleplayerGuard {
    private SingleplayerGuard() {
    }

    public static boolean isPrivateSingleplayer(boolean hasIntegratedServer, int onlinePlayerCount) {
        return hasIntegratedServer && onlinePlayerCount == 1;
    }
}
