package hu.unideb.inf.javafx;

import hu.unideb.inf.javafx.controller.TerminalShellController;
import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.stage.Stage;

import java.io.IOException;

public class TerminalApplication extends Application {

    @Override
    public void start(Stage stage) throws IOException {
        FXMLLoader loader = new FXMLLoader(
                TerminalApplication.class.getResource("/fxml/terminal-shell.fxml")
        );
        Scene scene = new Scene(loader.load(), 1024, 680);

        TerminalShellController shellController = loader.getController();
        shellController.setDemoMode(true);
        shellController.setStatusMessage("Terminál elindítva");
        shellController.setActionHandler(action ->
                shellController.setStatusMessage("Művelet: " + action.name())
        );

        scene.setOnKeyPressed(event -> shellController.handleKeyPress(event.getCode()));

        stage.setTitle("Smart WMS Terminál");
        stage.setScene(scene);
        stage.show();
    }

    public static void main(String[] args) {
        launch();
    }
}