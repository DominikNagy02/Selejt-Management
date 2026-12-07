package hu.unideb.inf.javafx.input;

import javafx.scene.input.KeyCode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ShortcutRouterTest {

    private final ShortcutRouter router = new ShortcutRouter();

    @ParameterizedTest
    @CsvSource({
            "F1, HELP",
            "F2, OPEN_INBOUND",
            "F3, OPEN_TASKS",
            "F4, OPEN_TRANSFER",
            "F5, REFRESH",
            "F6, SUGGEST_SHELF",
            "F7, ACCEPT_TASK",
            "F8, SIMULATE_SCAN",
            "F9, COMPLETE_TASK",
            "F10, CANCEL_TASK",
            "F11, TOGGLE_DEMO_MODE",
            "F12, LOGOUT",
            "ENTER, CONFIRM",
            "ESCAPE, CANCEL"
    })
    void resolvesMappedKeysToExpectedActions(KeyCode keyCode, ShortcutAction expected) {
        assertEquals(Optional.of(expected), router.resolve(keyCode));
    }

    @Test
    void returnsEmptyForUnmappedOrNullKey() {
        assertTrue(router.resolve(KeyCode.A).isEmpty());
        assertTrue(router.resolve(null).isEmpty());
    }
}