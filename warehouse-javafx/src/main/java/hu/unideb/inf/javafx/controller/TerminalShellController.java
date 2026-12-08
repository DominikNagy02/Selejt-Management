package hu.unideb.inf.javafx.controller;

import hu.unideb.inf.javafx.input.ShortcutAction;
import hu.unideb.inf.javafx.input.ShortcutRouter;
import hu.unideb.inf.javafx.service.TerminalSession;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.StackPane;

import java.util.function.Consumer;

public class TerminalShellController {

    private final ShortcutRouter shortcutRouter = new ShortcutRouter();
    private Consumer<ShortcutAction> actionHandler;

    @FXML
    private Label modeLabel;

    @FXML
    private Label userLabel;

    @FXML
    private Label statusMessageLabel;

    @FXML
    private StackPane contentPane;

    @FXML
    private Button logoutButton;

    public void setActionHandler(Consumer<ShortcutAction> actionHandler) {
        this.actionHandler = actionHandler;
    }

    public void setContent(Node node) {
        if (contentPane != null && node != null) {
            contentPane.getChildren().setAll(node);
        }
    }

    public void updateSession(TerminalSession session) {
        boolean authenticated = session != null && session.isAuthenticated();
        if (userLabel != null) {
            userLabel.setText(authenticated
                    ? session.getUsername() + " [" + session.getRole() + "]"
                    : "Nincs bejelentkezve");
        }
        if (logoutButton != null) {
            logoutButton.setText(authenticated ? "F12 Kijelentkezés" : "F12 Kilépés");
        }
    }

    public void setDemoMode(boolean demoMode) {
        if (modeLabel == null) {
            return;
        }
        modeLabel.setText(demoMode ? "DEMÓ MÓD" : "ÉLŐ MÓD");
        modeLabel.getStyleClass().remove("demo-badge");
        if (demoMode) {
            modeLabel.getStyleClass().add("demo-badge");
        }
    }

    public void setStatusMessage(String message) {
        if (statusMessageLabel != null) {
            statusMessageLabel.setText(message == null ? "" : message);
        }
    }

    public void handleKeyPress(KeyCode keyCode) {
        shortcutRouter.resolve(keyCode).ifPresent(this::dispatch);
    }

    @FXML
    protected void onOpenInbound() {
        dispatch(ShortcutAction.OPEN_INBOUND);
    }

    @FXML
    protected void onOpenTasks() {
        dispatch(ShortcutAction.OPEN_TASKS);
    }

    @FXML
    protected void onOpenTransfer() {
        dispatch(ShortcutAction.OPEN_TRANSFER);
    }

    @FXML
    protected void onSimulateScan() {
        dispatch(ShortcutAction.SIMULATE_SCAN);
    }

    @FXML
    protected void onLogout() {
        dispatch(ShortcutAction.LOGOUT);
    }

    private void dispatch(ShortcutAction action) {
        if (actionHandler != null) {
            actionHandler.accept(action);
        }
    }
}