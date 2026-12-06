package hu.unideb.inf.javafx;

import hu.unideb.inf.javafx.controller.LoginController;
import hu.unideb.inf.javafx.controller.TerminalShellController;
import hu.unideb.inf.javafx.model.LoginPresenter;
import hu.unideb.inf.javafx.service.HttpWmsTerminalApi;
import hu.unideb.inf.javafx.service.MockWmsTerminalApi;
import hu.unideb.inf.javafx.service.TerminalSession;
import hu.unideb.inf.javafx.service.WmsTerminalApi;
import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.stage.Stage;

import java.io.IOException;

public class TerminalApplication extends Application {

    private final TerminalSession session = new TerminalSession();
    private final MockWmsTerminalApi mockApi = new MockWmsTerminalApi();
    private final HttpWmsTerminalApi httpApi = new HttpWmsTerminalApi(session);
    private boolean demoMode = true;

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
                case LOGOUT -> {
                    session.clear();
                    shell.updateSession(session);
                    shell.setStatusMessage("Kijelentkezve");
                    try {
                        showLogin(shell);
                    } catch (IOException e) {
                        shell.setStatusMessage("Hiba a belépő képernyő betöltésekor");
                    }
                }
                default -> shell.setStatusMessage("Művelet: " + action.name());
            }
        });

        scene.setOnKeyPressed(event -> shell.handleKeyPress(event.getCode()));

        stage.setTitle("Smart WMS Terminál");
        stage.setScene(scene);
        stage.show();
    }

    private void showLogin(TerminalShellController shell) throws IOException {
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
                },
                isDemo -> {
                    this.demoMode = isDemo;
                    presenter.setApi(activeApi());
                    shell.setDemoMode(isDemo);
                }
        );
        shell.setContent(loginView);
    }

    private WmsTerminalApi activeApi() {
        return demoMode ? mockApi : httpApi;
    }

    public static void main(String[] args) {
        launch();
    }
}