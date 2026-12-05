package hu.unideb.inf.javafx.controller;

import hu.unideb.inf.javafx.model.LoginPresenter;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;

import java.util.function.Consumer;

public class LoginController {

    private LoginPresenter presenter;
    private Runnable onLoginSuccess;
    private Consumer<Boolean> onDemoModeChanged;

    @FXML
    private TextField usernameField;

    @FXML
    private PasswordField passwordField;

    @FXML
    private CheckBox demoModeCheckBox;

    @FXML
    private Button loginButton;

    @FXML
    private Label errorLabel;

    public void init(
            LoginPresenter presenter,
            boolean initialDemoMode,
            Runnable onLoginSuccess,
            Consumer<Boolean> onDemoModeChanged
    ) {
        this.presenter = presenter;
        this.onLoginSuccess = onLoginSuccess;
        this.onDemoModeChanged = onDemoModeChanged;
        if (demoModeCheckBox != null) {
            demoModeCheckBox.setSelected(initialDemoMode);
        }
    }

    @FXML
    protected void onDemoModeToggled() {
        if (onDemoModeChanged != null && demoModeCheckBox != null) {
            onDemoModeChanged.accept(demoModeCheckBox.isSelected());
        }
    }

    @FXML
    protected void onLogin() {
        if (presenter == null) {
            return;
        }
        hideError();
        setBusy(true);

        presenter.login(usernameField.getText(), passwordField.getText())
                .thenAccept(outcome -> Platform.runLater(() -> {
                    setBusy(false);
                    if (outcome.success()) {
                        if (onLoginSuccess != null) {
                            onLoginSuccess.run();
                        }
                    } else {
                        showError(outcome.message());
                    }
                }));
    }

    private void setBusy(boolean busy) {
        if (loginButton != null) {
            loginButton.setDisable(busy);
        }
    }

    private void showError(String message) {
        if (errorLabel != null) {
            errorLabel.setText(message);
            errorLabel.setVisible(true);
            errorLabel.setManaged(true);
        }
    }

    private void hideError() {
        if (errorLabel != null) {
            errorLabel.setVisible(false);
            errorLabel.setManaged(false);
        }
    }
}