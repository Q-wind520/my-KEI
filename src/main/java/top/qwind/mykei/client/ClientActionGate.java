package top.qwind.mykei.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import top.qwind.mykei.action.ActionController;
import top.qwind.mykei.action.ActionGate;
import top.qwind.mykei.util.KeiThreads;

public final class ClientActionGate implements ActionGate {
    private final ActionController controller = new ActionController();

    @Override
    public boolean ensureWritableVisible() {
        try {
            return KeiThreads.callClient(() -> {
                Minecraft minecraft = Minecraft.getInstance();
                if (minecraft == null || minecraft.isPaused()) {
                    return false;
                }
                Screen screen = minecraft.screen;
                if (KeiConfirmationOverlay.isShowingOverlay()) {
                    return true;
                }
                if (screen instanceof KeiScreen || screen instanceof KeiSettingsScreen) {
                    return true;
                }
                FallbackSession fallback = KeiService.fallbackSession();
                if (fallback != null && fallback.isActive() && screen != null) {
                    return true;
                }
                if (screen == null) {
                    minecraft.setScreen(new KeiScreen());
                    return true;
                }
                return false;
            });
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    public ActionController controller() {
        return controller;
    }

    @Override
    public void onMutatingToolStarted(String toolName) {
        KeiClientEvents.noteToolActivity();
    }

    public static boolean shouldCancelOnGameplayInput(boolean actionsActive, boolean screenOpen,
                                                      boolean keiScreen, boolean overlayShowing,
                                                      boolean fallbackActive) {
        if (!actionsActive || overlayShowing) {
            return false;
        }
        if (!screenOpen) {
            return true;
        }
        return fallbackActive && !keiScreen;
    }
}
