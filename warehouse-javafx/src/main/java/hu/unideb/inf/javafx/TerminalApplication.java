package hu.unideb.inf.javafx;

import hu.unideb.inf.javafx.controller.InboundController;
import hu.unideb.inf.javafx.controller.LoginController;
import hu.unideb.inf.javafx.controller.TaskExecutionController;
import hu.unideb.inf.javafx.controller.TerminalShellController;
import hu.unideb.inf.javafx.controller.TransferController;
import hu.unideb.inf.javafx.model.InboundPresenter;
import hu.unideb.inf.javafx.model.LoginPresenter;
import hu.unideb.inf.javafx.model.TaskExecutionPresenter;
import hu.unideb.inf.javafx.model.TransferPresenter;
import hu.unideb.inf.javafx.service.HttpWmsTerminalApi;
import hu.unideb.inf.javafx.service.MockWmsTerminalApi;
import hu.unideb.inf.javafx.service.TerminalSession;
import hu.unideb.inf.javafx.service.WmsTerminalApi;
import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.TextInputControl;
import javafx.scene.input.KeyCode;
import javafx.stage.Stage;

import java.io.IOException;

public class TerminalApplication extends Application {

    private static final String DEMO_BARCODE = "5991000000011";

    private final TerminalSession session = new TerminalSession();
    private final MockWmsTerminalApi mockApi = new MockWmsTerminalApi();
    private final HttpWmsTerminalApi httpApi = new HttpWmsTerminalApi(session);
    private boolean demoMode = false;
    private InboundController activeInboundController;
    private TaskExecutionController activeTaskController;
    private TransferController activeTransferController;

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
                case HELP -> shell.setStatusMessage(
                        "Gyorsbillentyűk: F2 Bevételezés | F3 Feladatok | F4 Áthelyezés | F8 Szimuláció | F12 Kilépés"
                );
                case OPEN_INBOUND -> {
                    if (!session.isAuthenticated()) {
                        shell.setStatusMessage("A bevételezéshez előbb jelentkezz be!");
                        return;
                    }
                    openInboundSafe(shell);
                }
                case OPEN_TASKS -> {
                    if (!session.isAuthenticated()) {
                        shell.setStatusMessage("A feladatokhoz előbb jelentkezz be!");
                        return;
                    }
                    openTasksSafe(shell);
                }
                case OPEN_TRANSFER -> {
                    if (!session.isAuthenticated()) {
                        shell.setStatusMessage("Az áthelyezéshez előbb jelentkezz be!");
                        return;
                    }
                    openTransferSafe(shell);
                }
                case SIMULATE_SCAN -> {
                    if (!session.isAuthenticated()) {
                        shell.setStatusMessage("A szkenner szimulációhoz előbb jelentkezz be!");
                        return;
                    }
                    if (activeInboundController != null) {
                        activeInboundController.handleSimulatedScan(DEMO_BARCODE);
                    } else if (activeTaskController != null) {
                        activeTaskController.handleSimulatedShelfScan();
                    } else if (activeTransferController != null) {
                        activeTransferController.handleSimulatedScan();
                    } else {
                        shell.setStatusMessage("Szkenner szimuláció csak aktív műveleti képernyőn elérhető.");
                    }
                }
                case LOGOUT -> {
                    session.clear();
                    clearActiveViews();
                    shell.updateSession(session);
                    shell.setStatusMessage("Kijelentkezve");
                    showLoginSafe(shell);
                }
                case CONFIRM, CANCEL -> {
                    // Handled locally by focused controls and dialogs.
                }
                default -> {
                    // Reserved for screen-specific shortcuts.
                }
            }
        });

        scene.setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.ENTER
                    && (event.getTarget() instanceof TextInputControl || event.getTarget() instanceof ButtonBase)) {
                return;
            }
            shell.handleKeyPress(event.getCode());
        });

        stage.setTitle("Smart WMS Terminál");
        stage.setScene(scene);
        stage.show();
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

    public static void main(String[] args) {
        launch();
    }
}
