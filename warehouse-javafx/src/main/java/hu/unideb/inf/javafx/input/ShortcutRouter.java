package hu.unideb.inf.javafx.input;

import javafx.scene.input.KeyCode;

import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;

public class ShortcutRouter {

    private final Map<KeyCode, ShortcutAction> bindings = new EnumMap<>(KeyCode.class);

    public ShortcutRouter() {
        bindings.put(KeyCode.F1, ShortcutAction.HELP);
        bindings.put(KeyCode.F2, ShortcutAction.OPEN_INBOUND);
        bindings.put(KeyCode.F3, ShortcutAction.OPEN_TASKS);
        bindings.put(KeyCode.F4, ShortcutAction.OPEN_TRANSFER);
        bindings.put(KeyCode.F5, ShortcutAction.REFRESH);
        bindings.put(KeyCode.F6, ShortcutAction.SUGGEST_SHELF);
        bindings.put(KeyCode.F7, ShortcutAction.ACCEPT_TASK);
        bindings.put(KeyCode.F8, ShortcutAction.SIMULATE_SCAN);
        bindings.put(KeyCode.F9, ShortcutAction.COMPLETE_TASK);
        bindings.put(KeyCode.F10, ShortcutAction.CANCEL_TASK);
        bindings.put(KeyCode.F11, ShortcutAction.TOGGLE_DEMO_MODE);
        bindings.put(KeyCode.F12, ShortcutAction.LOGOUT);
        bindings.put(KeyCode.ENTER, ShortcutAction.CONFIRM);
        bindings.put(KeyCode.ESCAPE, ShortcutAction.CANCEL);
    }

    public Optional<ShortcutAction> resolve(KeyCode keyCode) {
        if (keyCode == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(bindings.get(keyCode));
    }
}