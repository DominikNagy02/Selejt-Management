package hu.unideb.inf.javafx;

import hu.unideb.inf.javafx.controller.InboundController;
import hu.unideb.inf.javafx.controller.LoginController;
import hu.unideb.inf.javafx.controller.TaskExecutionController;
import hu.unideb.inf.javafx.controller.TerminalShellController;
import hu.unideb.inf.javafx.controller.TransferController;
import hu.unideb.inf.javafx.input.BarcodeScannerBuffer;
import hu.unideb.inf.javafx.model.InboundPresenter;
import hu.unideb.inf.javafx.model.LoginPresenter;
import hu.unideb.inf.javafx.model.TaskExecutionPresenter;
import hu.unideb.inf.javafx.model.TransferPresenter;
import hu.unideb.inf.javafx.service.HttpWmsTerminalApi;
import hu.unideb.inf.javafx.service.MockWmsTerminalApi;
import hu.unideb.inf.javafx.service.TerminalSession;
import hu.unideb.inf.javafx.service.WmsTerminalApi;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.event.EventTarget;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.Label;
import javafx.scene.control.TextInputControl;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.StageStyle;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;

public class TerminalApplication extends Application {

    private static final String DEMO_BARCODE = "5991000000011";
    private static final Duration HID_SCANNER_MAX_GAP = Duration.ofMillis(45);

    private final TerminalSession session = new TerminalSession();
    private final MockWmsTerminalApi mockApi = new MockWmsTerminalApi();
    private final HttpWmsTerminalApi httpApi = new HttpWmsTerminalApi(session);
    private final BarcodeScannerBuffer scannerBuffer =
            new BarcodeScannerBuffer(Clock.systemUTC(), HID_SCANNER_MAX_GAP);

    private boolean demoMode = false;
    private InboundController activeInboundController;
    private TaskExecutionController activeTaskController;
    private TransferController activeTransferController;
    private Stage helpDialog;

    @Override
    public void start(Stage stage) throws IOException {
        FXMLLoader shellLoader = new FXMLLoader(
                TerminalApplication.class.getResource("/fxml/terminal-shell.fxml")
        );
        Scene scene = new Scene(shellLoader.load(), 1024, 680);
        TerminalShellController shell = shellLoader.getController();
        shell.setDemoMode(demoMode);
        shell.updateSession(session);

        showLogin(shell);

        shell.setActionHandler(action -> {
            switch (action) {
                case HELP -> toggleHelpDialog(stage);
                case OPEN_INBOUND -> {
                    if (requireAuth(shell, "A bevételezéshez előbb jelentkezz be!")) {
                        openInboundSafe(shell);
                    }
                }
                case OPEN_TASKS -> {
                    if (requireAuth(shell, "A feladatokhoz előbb jelentkezz be!")) {
                        openTasksSafe(shell);
                    }
                }
                case OPEN_TRANSFER -> {
                    if (requireAuth(shell, "Az áthelyezéshez előbb jelentkezz be!")) {
                        openTransferSafe(shell);
                    }
                }
                case REFRESH -> {
                    if (activeTaskController != null) {
                        activeTaskController.triggerRefresh();
                    }
                }
                case SUGGEST_SHELF -> {
                    if (activeInboundController != null) {
                        activeInboundController.triggerSuggestShelves();
                    }
                }
                case ACCEPT_TASK -> {
                    if (activeTaskController != null) {
                        activeTaskController.triggerAccept();
                    }
                }
                case COMPLETE_TASK -> {
                    if (activeTaskController != null) {
                        activeTaskController.triggerComplete();
                    }
                }
                case SIMULATE_SCAN -> {
                    if (requireAuth(shell, "A szkenner szimulációhoz előbb jelentkezz be!")) {
                        triggerSimulatedScan(shell);
                    }
                }
                case CANCEL -> handleEscape(shell);
                case LOGOUT -> {
                    if (!session.isAuthenticated()) {
                        Platform.exit();
                        return;
                    }
                    scannerBuffer.reset();
                    session.clear();
                    clearActiveViews();
                    shell.updateSession(session);
                    shell.setStatusMessage("Kijelentkezve");
                    showLoginSafe(shell);
                }
                case CONFIRM -> {
                    // Handled locally by focused controls and dialogs.
                }
                case TOGGLE_DEMO_MODE -> shell.setStatusMessage(
                        session.isAuthenticated()
                                ? "Módváltáshoz előbb jelentkezz ki (F12)."
                                : "Használd a Demó mód jelölőnégyzetet a belépő képernyőn."
                );
                case CANCEL_TASK -> shell.setStatusMessage("Feladat megszakítása jelenleg webes adminból érhető el.");
            }
        });

        scene.addEventFilter(KeyEvent.KEY_TYPED, event -> {
            if (!shouldCaptureGlobalScan(event.getTarget())) {
                scannerBuffer.reset();
                return;
            }
            String character = event.getCharacter();
            if (character != null && character.length() == 1) {
                char ch = character.charAt(0);
                if (ch >= 32 && ch != 127) {
                    scannerBuffer.onCharacter(ch);
                }
            }
        });

        scene.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() == KeyCode.ENTER) {
                if (shouldCaptureGlobalScan(event.getTarget())) {
                    var scanned = scannerBuffer.onEnter();
                    if (scanned.isPresent()) {
                        event.consume();
                        dispatchScannedCode(scanned.get(), shell);
                        return;
                    }
                } else {
                    scannerBuffer.reset();
                }
                if (event.getTarget() instanceof TextInputControl || event.getTarget() instanceof ButtonBase) {
                    return;
                }
            }
            shell.handleKeyPress(event.getCode());
        });

        stage.setTitle("Smart WMS Terminál");
        stage.setScene(scene);
        stage.show();
    }

    private boolean shouldCaptureGlobalScan(EventTarget target) {
        if (!session.isAuthenticated()) {
            return false;
        }
        // Do not intercept typing or ENTER inside text inputs (e.g. batch, reason, note, quantity fields);
        // dedicated barcode/shelf fields already submit via their own onAction handler on ENTER.
        return !(target instanceof TextInputControl);
    }

    private void triggerSimulatedScan(TerminalShellController shell) {
        if (activeInboundController != null) {
            scannerBuffer.simulateScan(DEMO_BARCODE)
                    .ifPresent(code -> dispatchScannedCode(code, shell));
        } else if (activeTaskController != null) {
            String expected = activeTaskController.getExpectedShelfCode();
            if (expected == null) {
                shell.setStatusMessage("Nincs elvárt polckód a kijelölt feladathoz.");
                return;
            }
            scannerBuffer.simulateScan(expected)
                    .ifPresent(code -> dispatchScannedCode(code, shell));
        } else if (activeTransferController != null) {
            scannerBuffer.simulateScan(activeTransferController.getNextDemoShelfCode())
                    .ifPresent(code -> dispatchScannedCode(code, shell));
        } else {
            shell.setStatusMessage("Szkenner szimuláció csak aktív műveleti képernyőn elérhető.");
        }
    }

    private void dispatchScannedCode(String code, TerminalShellController shell) {
        if (activeInboundController != null) {
            activeInboundController.handleSimulatedScan(code);
        } else if (activeTaskController != null) {
            activeTaskController.handleScannedShelf(code);
        } else if (activeTransferController != null) {
            activeTransferController.handleScannedShelf(code);
        } else {
            shell.setStatusMessage("Beolvasott kód: " + code);
        }
    }

    private void handleEscape(TerminalShellController shell) {
        scannerBuffer.reset();
        if (activeInboundController != null) {
            activeInboundController.triggerReset();
            shell.setStatusMessage("Bevételezési űrlap törölve (ESC)");
        } else if (activeTransferController != null) {
            activeTransferController.triggerReset();
            shell.setStatusMessage("Áthelyezési űrlap törölve (ESC)");
        } else if (activeTaskController != null) {
            activeTaskController.triggerCancelInputs();
            shell.setStatusMessage("Beviteli mezők törölve (ESC)");
        }
    }

    private boolean requireAuth(TerminalShellController shell, String message) {
        if (!session.isAuthenticated()) {
            shell.setStatusMessage(message);
            return false;
        }
        return true;
    }

    private void showLogin(TerminalShellController shell) throws IOException {
        clearActiveViews();
        FXMLLoader loginLoader = new FXMLLoader(
                TerminalApplication.class.getResource("/fxml/login-view.fxml")
        );
        Node loginView = loginLoader.load();
        LoginController loginController = loginLoader.getController();
        LoginPresenter presenter = new LoginPresenter(activeApi(), session);

        loginController.init(
                presenter,
                demoMode,
                () -> {
                    shell.updateSession(session);
                    shell.setStatusMessage("Bejelentkezve: " + session.getUsername());
                    openInboundSafe(shell);
                },
                isDemo -> {
                    this.demoMode = isDemo;
                    presenter.setApi(activeApi());
                    shell.setDemoMode(isDemo);
                }
        );
        shell.setContent(loginView);
    }

    private void showInbound(TerminalShellController shell) throws IOException {
        clearActiveViews();
        FXMLLoader loader = new FXMLLoader(
                TerminalApplication.class.getResource("/fxml/inbound-view.fxml")
        );
        Node view = loader.load();
        InboundController controller = loader.getController();
        controller.init(new InboundPresenter(activeApi()), shell::setStatusMessage);
        this.activeInboundController = controller;
        shell.setContent(view);
        shell.setStatusMessage("Bevételezés aktív");
    }

    private void showTasks(TerminalShellController shell) throws IOException {
        clearActiveViews();
        FXMLLoader loader = new FXMLLoader(
                TerminalApplication.class.getResource("/fxml/tasks-view.fxml")
        );
        Node view = loader.load();
        TaskExecutionController controller = loader.getController();
        controller.init(new TaskExecutionPresenter(activeApi()), shell::setStatusMessage);
        this.activeTaskController = controller;
        shell.setContent(view);
        shell.setStatusMessage("Feladatok aktív");
    }

    private void showTransfer(TerminalShellController shell) throws IOException {
        clearActiveViews();
        FXMLLoader loader = new FXMLLoader(
                TerminalApplication.class.getResource("/fxml/transfer-view.fxml")
        );
        Node view = loader.load();
        TransferController controller = loader.getController();
        controller.init(new TransferPresenter(activeApi()), shell::setStatusMessage);
        this.activeTransferController = controller;
        shell.setContent(view);
        shell.setStatusMessage("Készletáthelyezés aktív");
    }

    private void clearActiveViews() {
        this.activeInboundController = null;
        this.activeTaskController = null;
        this.activeTransferController = null;
    }

    private void showLoginSafe(TerminalShellController shell) {
        try {
            showLogin(shell);
        } catch (IOException e) {
            shell.setStatusMessage("Hiba a belépő képernyő betöltésekor");
        }
    }

    private void openInboundSafe(TerminalShellController shell) {
        try {
            showInbound(shell);
        } catch (IOException e) {
            shell.setStatusMessage("Hiba a bevételezés képernyő betöltésekor");
        }
    }

    private void openTasksSafe(TerminalShellController shell) {
        try {
            showTasks(shell);
        } catch (IOException e) {
            shell.setStatusMessage("Hiba a feladatok képernyő betöltésekor");
        }
    }

    private void openTransferSafe(TerminalShellController shell) {
        try {
            showTransfer(shell);
        } catch (IOException e) {
            shell.setStatusMessage("Hiba az áthelyezés képernyő betöltésekor");
        }
    }

    private WmsTerminalApi activeApi() {
        return demoMode ? mockApi : httpApi;
    }

    private void toggleHelpDialog(Stage owner) {
        if (helpDialog != null && helpDialog.isShowing()) {
            helpDialog.close();
            return;
        }

        if (helpDialog == null) {
            Stage dialog = new Stage(StageStyle.UTILITY);
            dialog.initOwner(owner);
            dialog.initModality(Modality.WINDOW_MODAL);
            dialog.setTitle("Gyorsbillentyűk (F1)");
            dialog.setResizable(false);

            Label title = new Label("SMART WMS TERMINÁL – GYORSBILLENTYŰK");
            title.getStyleClass().add("status-title");

            Label shortcuts = new Label("""
            F1   – Súgó megnyitása / bezárása
            F2   – Bevételezés
            F3   – Feladatlista (Komissiózás)
            F4   – Készletáthelyezés
            F5   – Feladatlista frissítése
            F6   – Polcajánlás lekérése (Bevételezés)
            F7   – Kijelölt feladat elfogadása
            F8   – Vonalkód / polc szkenner szimuláció
            F9   – Kijelölt feladat lezárása
            F12  – Kijelentkezés / Kilépés
            ESC  – Aktív űrlap mezőinek törlése""");
            shortcuts.setWrapText(true);
            shortcuts.setMinHeight(Region.USE_PREF_SIZE);

            Button closeButton = new Button("Bezárás (F1 / ESC)");
            closeButton.getStyleClass().add("primary-button");
            closeButton.setOnAction(e -> dialog.close());

            VBox root = new VBox(12, title, shortcuts, closeButton);
            root.setPadding(new Insets(18));
            root.setPrefWidth(420);

            Scene helpScene = new Scene(root);
            var cssUrl = TerminalApplication.class.getResource("/css/terminal.css");
            if (cssUrl != null) {
                helpScene.getStylesheets().add(cssUrl.toExternalForm());
            }

            helpScene.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
                if (event.getCode() == KeyCode.F1 || event.getCode() == KeyCode.ESCAPE) {
                    event.consume();
                    dialog.close();
                }
            });

            dialog.setScene(helpScene);
            this.helpDialog = dialog;
        }

        helpDialog.show();
        helpDialog.sizeToScene();
        helpDialog.toFront();
    }

    public static void main(String[] args) {
        launch();
    }
}
