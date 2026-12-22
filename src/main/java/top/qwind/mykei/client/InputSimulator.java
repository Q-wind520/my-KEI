package top.qwind.mykei.client;

import com.google.gson.JsonObject;
import java.lang.reflect.Field;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;
import top.qwind.mykei.action.InputActions;
import top.qwind.mykei.action.InputSimulationState;
import top.qwind.mykei.action.KeyNames;
import top.qwind.mykei.util.KeiThreads;

public final class InputSimulator implements InputActions {
    private record PendingRelease(double x, double y, int button, Screen screen,
                                  CompletableFuture<JsonObject> future, InputSimulationState state) {
    }

    private static final AtomicReference<PendingRelease> PENDING_RELEASE = new AtomicReference<>();
    private final InputSimulationState state = new InputSimulationState();
    private final Map<Integer, double[]> buttonPositions = new ConcurrentHashMap<>();
    private volatile Screen lastExternalScreen;
    private volatile double lastMouseX;
    private volatile double lastMouseY;

    private void rememberScreen(Screen screen) {
        if (screen != null && !(screen instanceof KeiScreen) && !(screen instanceof KeiSettingsScreen)) {
            lastExternalScreen = screen;
        }
    }

    @Override
    public JsonObject mouseMove(int x, int y) throws Exception {
        return KeiThreads.callClient(() -> {
            Screen screen = requireExternalScreen();
            rememberScreen(screen);
            lastMouseX = x;
            lastMouseY = y;
            screen.mouseMoved(x, y);
            return result(screen, "move", x, y);
        });
    }

    @Override
    public JsonObject click(int x, int y, String button) throws Exception {
        int buttonId = buttonId(button);
        CompletableFuture<JsonObject> future = new CompletableFuture<>();
        AtomicReference<PendingRelease> created = new AtomicReference<>();
        boolean down = KeiThreads.callClient(() -> {
            Screen screen = requireExternalScreen();
            rememberScreen(screen);
            lastMouseX = x;
            lastMouseY = y;
            screen.mouseMoved(x, y);
            updateHoveredSlot(screen, x, y);
            if (screen instanceof AbstractContainerScreen<?> containerScreen && buttonId >= 0 && buttonId <= 2) {
                Slot slot = findSlotAt(containerScreen, x, y);
                if (slot != null) {
                    Minecraft minecraft = Minecraft.getInstance();
                    if (minecraft.gameMode != null && minecraft.player != null) {
                        minecraft.gameMode.handleInventoryMouseClick(containerScreen.getMenu().containerId,
                                slot.index, buttonId, ClickType.PICKUP, minecraft.player);
                        JsonObject out = result(containerScreen, "click", x, y);
                        out.addProperty("button", buttonId == 0 ? "left" : buttonId == 1 ? "right" : "middle");
                        out.addProperty("handled", true);
                        out.addProperty("slot", slot.index);
                        state.releaseButton(buttonId);
                        future.complete(out);
                        return true;
                    }
                }
            }
            boolean pressed = screen.mouseClicked(x, y, buttonId);
            state.pressButton(buttonId);
            buttonPositions.put(buttonId, new double[]{x, y});
            PendingRelease pending = new PendingRelease(x, y, buttonId, screen, future, state);
            created.set(pending);
            PENDING_RELEASE.set(pending);
            future.whenComplete((value, error) -> {
                if (future.isCancelled()) {
                    PENDING_RELEASE.compareAndSet(pending, null);
                    state.releaseButton(buttonId);
                }
            });
            return pressed;
        });
        try {
            return future.get(2, TimeUnit.SECONDS);
        } catch (Exception e) {
            PendingRelease pending = created.get();
            boolean owned = pending != null && PENDING_RELEASE.compareAndSet(pending, null);
            state.releaseButton(buttonId);
            if (owned) {
                try {
                    KeiThreads.callClient(() -> {
                        Screen target = pending.screen();
                        if (target != null && !(target instanceof KeiScreen)
                                && !(target instanceof KeiSettingsScreen)) {
                            target.mouseReleased(x, y, buttonId);
                        }
                        return null;
                    });
                } catch (Exception ignored) {
                }
            }
            if (!owned && pending != null) {
                throw new IllegalStateException("Cancelled", e);
            }
            throw new IllegalStateException("Click release timed out or failed", e);
        }
    }

    public static void tickPendingRelease() {
        PendingRelease pending = PENDING_RELEASE.getAndSet(null);
        if (pending == null || pending.future().isDone()) {
            return;
        }
        try {
            Screen target = pending.screen();
            boolean up = target != null && target.mouseReleased(pending.x(), pending.y(), pending.button());
            JsonObject out = result(target, "click", (int) pending.x(), (int) pending.y());
            String buttonName = pending.button() == 0 ? "left" : pending.button() == 1 ? "right" : "middle";
            out.addProperty("button", buttonName);
            out.addProperty("handled", up);
            pending.future().complete(out);
        } catch (Throwable t) {
            pending.future().completeExceptionally(t);
        } finally {
            if (pending.state() != null) {
                pending.state().releaseButton(pending.button());
            }
        }
    }

    public static void clearPendingRelease() {
        PendingRelease pending = PENDING_RELEASE.getAndSet(null);
        if (pending == null) {
            return;
        }
        if (pending.state() != null) {
            pending.state().releaseButton(pending.button());
        }
        try {
            KeiThreads.callClient(() -> {
                Screen target = pending.screen();
                if (target != null && !(target instanceof KeiScreen) && !(target instanceof KeiSettingsScreen)) {
                    target.mouseReleased(pending.x(), pending.y(), pending.button());
                }
                return null;
            });
        } catch (Exception ignored) {
        }
        if (!pending.future().isDone()) {
            pending.future().completeExceptionally(new IllegalStateException("Cancelled"));
        }
    }

    @Override
    public JsonObject key(String keyName, String action, int modifiers) throws Exception {
        int keyCode = KeyNames.resolve(keyName);
        String mode = action == null || action.isBlank() ? "tap" : action.trim().toLowerCase(Locale.ROOT);
        if (!mode.equals("tap") && !mode.equals("press") && !mode.equals("release")) {
            throw new IllegalArgumentException("action must be tap, press or release");
        }
        return KeiThreads.callClient(() -> {
            Screen screen = requireExternalScreen();
            rememberScreen(screen);
            if (mode.equals("tap") || mode.equals("press")) {
                screen.keyPressed(keyCode, 0, modifiers);
                state.pressKey(keyCode);
            }
            if (mode.equals("tap") || mode.equals("release")) {
                screen.keyReleased(keyCode, 0, modifiers);
                state.releaseKey(keyCode);
            }
            JsonObject out = new JsonObject();
            out.addProperty("key", keyName);
            out.addProperty("keyCode", keyCode);
            out.addProperty("action", mode);
            Minecraft minecraft = Minecraft.getInstance();
            out.addProperty("screen", minecraft.screen == null ? "none" : minecraft.screen.getClass().getSimpleName());
            return out;
        });
    }

    @Override
    public JsonObject scroll(int x, int y, double delta) throws Exception {
        return KeiThreads.callClient(() -> {
            Screen screen = requireExternalScreen();
            rememberScreen(screen);
            screen.mouseScrolled(x, y, delta);
            JsonObject out = result(screen, "scroll", x, y);
            out.addProperty("delta", delta);
            return out;
        });
    }

    @Override
    public JsonObject typeText(String text) throws Exception {
        return KeiThreads.callClient(() -> {
            Screen screen = requireExternalScreen();
            rememberScreen(screen);
            int typed = 0;
            for (int i = 0; i < text.length(); i++) {
                char c = text.charAt(i);
                if (screen.charTyped(c, 0)) {
                    typed++;
                }
            }
            JsonObject out = new JsonObject();
            out.addProperty("typed", typed);
            out.addProperty("length", text.length());
            out.addProperty("screen", Minecraft.getInstance().screen == null ? "none"
                    : Minecraft.getInstance().screen.getClass().getSimpleName());
            return out;
        });
    }

    @Override
    public void releaseAll() {
        try {
            KeiThreads.callClient(() -> {
                InputSimulationState.Released released = state.releaseAllState();
                if (released.keys().isEmpty() && released.buttons().isEmpty()) {
                    buttonPositions.clear();
                    return null;
                }
                Minecraft minecraft = Minecraft.getInstance();
                Screen current = minecraft == null ? null : minecraft.screen;
                Screen target = current != null && !(current instanceof KeiScreen)
                        && !(current instanceof KeiSettingsScreen) ? current : lastExternalScreen;
                if (target != null && !(target instanceof KeiScreen) && !(target instanceof KeiSettingsScreen)) {
                    for (int key : released.keys()) {
                        try {
                            target.keyReleased(key, 0, 0);
                        } catch (RuntimeException ignored) {
                        }
                    }
                    for (int button : released.buttons()) {
                        double[] pos = buttonPositions.get(button);
                        double x = pos != null ? pos[0] : lastMouseX;
                        double y = pos != null ? pos[1] : lastMouseY;
                        try {
                            target.mouseReleased(x, y, button);
                        } catch (RuntimeException ignored) {
                        }
                    }
                }
                buttonPositions.clear();
                return null;
            });
        } catch (Exception e) {
            state.releaseAll();
            buttonPositions.clear();
        }
    }

    public boolean hasHeldInput() {
        return state.heldKeyCount() > 0 || state.heldButtonCount() > 0;
    }

    private static Screen requireExternalScreen() {
        Minecraft minecraft = Minecraft.getInstance();
        Screen screen = minecraft == null ? null : minecraft.screen;
        if (screen == null) {
            throw new IllegalStateException("Input fallback requires an open game screen");
        }
        if (screen instanceof KeiScreen || screen instanceof KeiSettingsScreen) {
            throw new IllegalStateException("Input fallback refuses to operate KEI OS");
        }
        return screen;
    }

    private static int buttonId(String button) {
        String value = button == null || button.isBlank() ? "left" : button.trim().toLowerCase(Locale.ROOT);
        return switch (value) {
            case "left" -> 0;
            case "middle" -> 2;
            case "right" -> 1;
            default -> throw new IllegalArgumentException("button must be left, right or middle");
        };
    }

    private static JsonObject result(Screen screen, String action, int x, int y) {
        Minecraft minecraft = Minecraft.getInstance();
        JsonObject out = new JsonObject();
        out.addProperty("action", action);
        out.addProperty("x", x);
        out.addProperty("y", y);
        out.addProperty("screen", minecraft.screen == null ? "none" : minecraft.screen.getClass().getSimpleName());
        return out;
    }

    private static Slot findSlotAt(AbstractContainerScreen<?> containerScreen, double x, double y) {
        int left = containerScreen.getGuiLeft();
        int top = containerScreen.getGuiTop();
        for (Slot slot : containerScreen.getMenu().slots) {
            if (x >= left + slot.x && x < left + slot.x + 16
                    && y >= top + slot.y && y < top + slot.y + 16 && slot.isActive()) {
                return slot;
            }
        }
        return null;
    }

    private static void updateHoveredSlot(Screen screen, double x, double y) {
        if (!(screen instanceof AbstractContainerScreen<?> containerScreen)) {
            return;
        }
        try {
            int left = containerScreen.getGuiLeft();
            int top = containerScreen.getGuiTop();
            Slot hovered = null;
            for (Slot slot : containerScreen.getMenu().slots) {
                if (x >= left + slot.x && x < left + slot.x + 16
                        && y >= top + slot.y && y < top + slot.y + 16) {
                    hovered = slot;
                    break;
                }
            }
            Field field;
            try {
                field = AbstractContainerScreen.class.getDeclaredField("hoveredSlot");
            } catch (NoSuchFieldException e) {
                field = ObfuscationReflectionHelper.findField(AbstractContainerScreen.class, "f_97734_");
            }
            field.setAccessible(true);
            field.set(containerScreen, hovered);
        } catch (Throwable ignored) {
        }
    }
}
