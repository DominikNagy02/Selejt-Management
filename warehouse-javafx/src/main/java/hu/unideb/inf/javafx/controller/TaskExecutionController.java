package hu.unideb.inf.javafx.controller;

import hu.unideb.inf.core.dto.TaskResponse;
import hu.unideb.inf.core.enums.TaskStatus;
import hu.unideb.inf.javafx.model.TaskExecutionPresenter;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;

import java.util.function.Consumer;

public class TaskExecutionController {

    private TaskExecutionPresenter presenter;
    private Consumer<String> statusUpdater;
    private boolean busy;

    @FXML
    private Button refreshButton;

    @FXML
    private ListView<TaskResponse> tasksListView;

    @FXML
    private Label taskDetailsLabel;

    @FXML
    private Label expectedShelfLabel;

    @FXML
    private Button acceptButton;

    @FXML
    private TextField scannedShelfField;

    @FXML
    private TextField completedQuantityField;

    @FXML
    private TextField noteField;

    @FXML
    private Button completeButton;

    @FXML
    private Label feedbackLabel;

    @FXML
    public void initialize() {
        tasksListView.setCellFactory(list -> new ListCell<>() {
            @Override
            protected void updateItem(TaskResponse item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                } else {
                    String route = formatRoute(item);
                    setText(String.format(
                            "#%d  [%s]  %s  |  SKU: %s  |  %d db  |  P%d  |  %s",
                            item.id(),
                            item.status(),
                            item.taskType(),
                            item.productSku() != null ? item.productSku() : "-",
                            item.quantity(),
                            item.priority(),
                            route
                    ));
                }
            }
        });

        tasksListView.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, newVal) -> {
            if (presenter != null) {
                presenter.selectTask(newVal);
            }
            updateSelectedTaskView(newVal);
        });
    }

    public void init(TaskExecutionPresenter presenter, Consumer<String> statusUpdater) {
        this.presenter = presenter;
        this.statusUpdater = statusUpdater;
        updateSelectedTaskView(null);
        onRefreshTasks();
    }

    public String getExpectedShelfCode() {
        if (presenter == null) {
            return null;
        }
        return presenter.expectedShelfCode(presenter.getSelectedTask());
    }

    public void handleScannedShelf(String shelfCode) {
        if (presenter == null || busy || scannedShelfField.isDisable()) {
            return;
        }
        if (shelfCode == null || shelfCode.isBlank()) {
            showFeedback(false, "Nincs beolvasott polckód.");
            return;
        }
        scannedShelfField.setText(shelfCode.trim());
        showFeedback(true, "Polc beolvasva: " + shelfCode.trim());
        updateStatus("Beolvasott polc: " + shelfCode.trim());
        if (!completedQuantityField.isDisable()) {
            completedQuantityField.requestFocus();
            completedQuantityField.selectAll();
        }
    }

    public void triggerRefresh() {
        if (!refreshButton.isDisable()) {
            onRefreshTasks();
        }
    }

    public void triggerAccept() {
        if (!acceptButton.isDisable()) {
            onAcceptTask();
        }
    }

    public void triggerComplete() {
        if (!completeButton.isDisable()) {
            onCompleteTask();
        }
    }

    public void triggerCancelInputs() {
        if (busy) {
            return;
        }
        scannedShelfField.clear();
        noteField.clear();
        hideFeedback();
    }

    @FXML
    protected void onRefreshTasks() {
        if (presenter == null || busy) {
            return;
        }
        hideFeedback();
        setBusy(true);

        presenter.loadTasks()
                .thenAccept(outcome -> Platform.runLater(() -> {
                    setBusy(false);
                    tasksListView.getItems().setAll(outcome.tasks());
                    TaskResponse selected = presenter.getSelectedTask();
                    if (selected != null) {
                        tasksListView.getSelectionModel().select(selected);
                    } else {
                        updateSelectedTaskView(null);
                    }
                    showFeedback(outcome.success(), outcome.message());
                    updateStatus(outcome.message());
                }));
    }

    @FXML
    protected void onAcceptTask() {
        if (presenter == null || busy) {
            return;
        }
        hideFeedback();
        setBusy(true);

        presenter.acceptSelectedTask()
                .thenAccept(outcome -> Platform.runLater(() -> {
                    setBusy(false);
                    refreshListFromPresenter();
                    showFeedback(outcome.success(), outcome.message());
                    updateStatus(outcome.message());
                    if (outcome.success()) {
                        scannedShelfField.requestFocus();
                    }
                }));
    }

    @FXML
    protected void onCompleteTask() {
        if (presenter == null || busy) {
            return;
        }
        hideFeedback();
        setBusy(true);

        presenter.completeSelectedTask(
                        scannedShelfField.getText(),
                        completedQuantityField.getText(),
                        noteField.getText()
                )
                .thenAccept(outcome -> Platform.runLater(() -> {
                    setBusy(false);
                    refreshListFromPresenter();
                    showFeedback(outcome.success(), outcome.message());
                    updateStatus(outcome.message());
                    if (outcome.success()) {
                        scannedShelfField.clear();
                        noteField.clear();
                    }
                }));
    }

    private void refreshListFromPresenter() {
        if (presenter == null) {
            return;
        }
        TaskResponse selected = presenter.getSelectedTask();
        tasksListView.getItems().setAll(presenter.getTasks());
        if (selected != null) {
            tasksListView.getSelectionModel().select(selected);
        }
        updateSelectedTaskView(selected);
    }

    private void updateSelectedTaskView(TaskResponse task) {
        if (task == null) {
            taskDetailsLabel.setText("Válassz ki egy feladatot a listából.");
            expectedShelfLabel.setText("Elvárt polc: -");
            completedQuantityField.clear();
            updateButtonStates(null);
            return;
        }

        String expected = presenter != null ? presenter.expectedShelfCode(task) : null;
        String noteText = (task.note() == null || task.note().isBlank()) ? "-" : task.note();
        taskDetailsLabel.setText(String.format(
                "Feladat #%d (%s)  |  Állapot: %s  |  Útvonal: %s  |  Mennyiség: %d db  |  Megjegyzés: %s",
                task.id(), task.taskType(), task.status(), formatRoute(task), task.quantity(), noteText
        ));
        expectedShelfLabel.setText("Elvárt polc: " + (expected != null ? expected : "-"));
        completedQuantityField.setText(String.valueOf(task.quantity()));
        updateButtonStates(task);
    }

    private void updateButtonStates(TaskResponse task) {
        refreshButton.setDisable(busy);
        boolean canAccept = !busy && task != null && task.status() == TaskStatus.PENDING;
        boolean canComplete = !busy && task != null && task.status() == TaskStatus.IN_PROGRESS;

        acceptButton.setDisable(!canAccept);
        completeButton.setDisable(!canComplete);
        scannedShelfField.setDisable(!canComplete);
        completedQuantityField.setDisable(!canComplete);
        noteField.setDisable(!canComplete);
    }

    private void setBusy(boolean busy) {
        this.busy = busy;
        updateButtonStates(presenter != null ? presenter.getSelectedTask() : null);
    }

    private String formatRoute(TaskResponse task) {
        String from = formatLocation(task.fromShelfCode(), task.fromTierLevel());
        String to = formatLocation(task.toShelfCode(), task.toTierLevel());
        if (from != null && to != null) {
            return from + " → " + to;
        }
        if (from != null) {
            return "Forrás: " + from;
        }
        if (to != null) {
            return "Cél: " + to;
        }
        return "-";
    }

    private String formatLocation(String shelfCode, Integer tier) {
        if (shelfCode == null || shelfCode.isBlank()) {
            return null;
        }
        return tier != null ? shelfCode + " (L" + tier + ")" : shelfCode;
    }

    private void showFeedback(boolean success, String message) {
        feedbackLabel.getStyleClass().removeAll("success-label", "error-label");
        feedbackLabel.getStyleClass().add(success ? "success-label" : "error-label");
        feedbackLabel.setText(message);
        feedbackLabel.setVisible(true);
        feedbackLabel.setManaged(true);
    }

    private void hideFeedback() {
        feedbackLabel.setVisible(false);
        feedbackLabel.setManaged(false);
    }

    private void updateStatus(String message) {
        if (statusUpdater != null) {
            statusUpdater.accept(message);
        }
    }
}
