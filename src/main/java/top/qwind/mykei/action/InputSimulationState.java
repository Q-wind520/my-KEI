package top.qwind.mykei.action;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public final class InputSimulationState {
    public record Released(List<Integer> keys, List<Integer> buttons) {
    }

    private final Set<Integer> keys = new LinkedHashSet<>();
    private final Set<Integer> buttons = new LinkedHashSet<>();

    public synchronized void pressKey(int keyCode) {
        keys.add(keyCode);
    }

    public synchronized void releaseKey(int keyCode) {
        keys.remove(keyCode);
    }

    public synchronized void pressButton(int button) {
        buttons.add(button);
    }

    public synchronized void releaseButton(int button) {
        buttons.remove(button);
    }

    public synchronized List<Integer> releaseAll() {
        List<Integer> released = new ArrayList<>(keys);
        keys.clear();
        buttons.clear();
        return released;
    }

    public synchronized Released releaseAllState() {
        Released released = new Released(new ArrayList<>(keys), new ArrayList<>(buttons));
        keys.clear();
        buttons.clear();
        return released;
    }

    public synchronized int heldKeyCount() {
        return keys.size();
    }

    public synchronized int heldButtonCount() {
        return buttons.size();
    }
}
