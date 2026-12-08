package hu.unideb.inf.javafx.controller;

import hu.unideb.inf.core.dto.InboundResponse;
import hu.unideb.inf.core.dto.ShelfResponse;
import hu.unideb.inf.javafx.model.TransferPresenter;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;

import java.math.BigDecimal;
import java.util.function.Consumer;

public class TransferController {

    private static final String DEMO_SOURCE_SHELF = "S-NORM-01";
    private static final String DEMO_TARGET_SHELF = "S-NORM-02";

    private TransferPresenter presenter;
    private Consumer<String> statusUpdater;
    private boolean busy;

    @FXML
    private TextField sourceShelfField;

    @FXML
    private Button loadSourceButton;

    @FXML
    private Label sourceShelfInfoLabel;

    @FXML
    private ListView<InboundResponse> sourceItemsListView;

    @FXML
    private TextField targetShelfField;

    @FXML
    private Button loadTargetButton;

    @FXML
    private Label targetShelfInfoLabel;

    @FXML
    private TextField quantityField;

    @FXML
    private TextField targetTierField;

    @FXML
    private TextField reasonField;

    @FXML
    private Button submitButton;

    @FXML
    private Label feedbackLabel;

    @FXML
    public void initialize() {
        sourceItemsListView.setCellFactory(list -> new ListCell<>() {
            @Override
            protected void updateItem(InboundResponse item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                } else {
                    String sku = item.productSku() != null ? item.productSku() : "-";
                    String name = item.productName() != null ? item.productName() : "Termék";
                    String batch = item.batchNumber() != null ? item.batchNumber() : "-";
                    int tier = item.tierLevel() != null ? item.tierLevel() : 0;
                    setText(String.format(
                            "#%d  |  %s (%s)  |  Sarzs: %s  |  Szint: L%d  |  Elérhető: %d db",
                            item.inventoryItemId(), name, sku, batch, tier, item.quantity()
                    ));
                }
            }
        });

        sourceItemsListView.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, newVal) -> {
            if (presenter != null) {
                presenter.selectItem(newVal);
            }
            if (newVal != null) {
                quantityField.setText(String.valueOf(newVal.quantity()));
            }
        });
    }

    public void init(TransferPresenter presenter, Consumer<String> statusUpdater) {
        this.presenter = presenter;
        this.statusUpdater = statusUpdater;
        Platform.runLater(() -> sourceShelfField.requestFocus());
    }

    public String getNextDemoShelfCode() {
        return (presenter != null && presenter.getSourceShelf() == null)
                ? DEMO_SOURCE_SHELF
                : DEMO_TARGET_SHELF;
    }

    public void handleScannedShelf(String shelfCode) {
        if (presenter == null || busy || shelfCode == null || shelfCode.isBlank()) {
            return;
        }
        if (presenter.getSourceShelf() == null) {
            sourceShelfField.setText(shelfCode.trim());
            onLoadSourceShelf();
        } else {
            targetShelfField.setText(shelfCode.trim());
            onLoadTargetShelf();
        }
    }

    public void triggerReset() {
        if (busy) {
            return;
        }
        onResetForm();
    }

    @FXML
    protected void onLoadSourceShelf() {
        if (presenter == null || busy) {
            return;
        }
        hideFeedback();
        setBusy(true);

        presenter.loadSourceShelf(sourceShelfField.getText())
                .thenAccept(outcome -> Platform.runLater(() -> {
                    setBusy(false);
                    sourceItemsListView.getItems().setAll(outcome.items());
                    if (outcome.success()) {
                        sourceShelfInfoLabel.setText(formatShelfInfo("Forrás", outcome.shelf()));
                        if (!outcome.items().isEmpty()) {
                            sourceItemsListView.getSelectionModel().selectFirst();
                            targetShelfField.requestFocus();
                        }
                        showFeedback(true, outcome.message());
                    } else {
                        sourceShelfInfoLabel.setText("Nincs betöltött forráspolc.");
                        showFeedback(false, outcome.message());
                    }
                    updateStatus(outcome.message());
                }));
    }

    @FXML
    protected void onLoadTargetShelf() {
        if (presenter == null || busy) {
            return;
        }
        hideFeedback();
        setBusy(true);

        presenter.loadTargetShelf(targetShelfField.getText())
                .thenAccept(outcome -> Platform.runLater(() -> {
                    setBusy(false);
                    if (outcome.success()) {
                        targetShelfInfoLabel.setText(formatShelfInfo("Cél", outcome.shelf()));
                        showFeedback(true, outcome.message());
                        quantityField.requestFocus();
                        quantityField.selectAll();
                    } else {
                        targetShelfInfoLabel.setText("Nincs betöltött célpolc.");
                        showFeedback(false, outcome.message());
                    }
                    updateStatus(outcome.message());
                }));
    }

    @FXML
    protected void onSubmitTransfer() {
        if (presenter == null || busy) {
            return;
        }
        hideFeedback();
        setBusy(true);

        presenter.submitTransfer(
                        targetTierField.getText(),
                        quantityField.getText(),
                        reasonField.getText()
                )
                .thenAccept(outcome -> Platform.runLater(() -> {
                    if (!outcome.success()) {
                        setBusy(false);
                        showFeedback(false, outcome.message());
                        updateStatus(outcome.message());
                        return;
                    }

                    String successMessage = outcome.message();
                    reasonField.clear();
                    quantityField.clear();
                    targetTierField.setText("0");
                    showFeedback(true, successMessage);
                    updateStatus(successMessage);

                    ShelfResponse currentSource = presenter.getSourceShelf();
                    if (currentSource != null && currentSource.code() != null) {
                        refreshSourceShelfAfterTransfer(currentSource.code(), successMessage);
                    } else {
                        setBusy(false);
                        sourceShelfField.selectAll();
                        sourceShelfField.requestFocus();
                    }
                }));
    }

    private void refreshSourceShelfAfterTransfer(String shelfCode, String transferMessage) {
        presenter.loadSourceShelf(shelfCode)
                .thenAccept(reloadOutcome -> Platform.runLater(() -> {
                    setBusy(false);
                    sourceItemsListView.getItems().setAll(reloadOutcome.items());
                    if (reloadOutcome.success()) {
                        sourceShelfInfoLabel.setText(formatShelfInfo("Forrás", reloadOutcome.shelf()));
                        if (!reloadOutcome.items().isEmpty()) {
                            sourceItemsListView.getSelectionModel().selectFirst();
                        }
                        showFeedback(true, transferMessage);
                        updateStatus(transferMessage);
                    } else {
                        sourceShelfInfoLabel.setText("Nincs betöltött forráspolc.");
                        showFeedback(false, reloadOutcome.message());
                        updateStatus(reloadOutcome.message());
                    }
                    sourceShelfField.selectAll();
                    sourceShelfField.requestFocus();
                }));
    }

    @FXML
    protected void onResetForm() {
        if (busy) {
            return;
        }
        if (presenter != null) {
            presenter.clearAll();
        }
        sourceShelfField.clear();
        targetShelfField.clear();
        quantityField.clear();
        targetTierField.setText("0");
        reasonField.clear();
        sourceItemsListView.getItems().clear();
        sourceShelfInfoLabel.setText("Nincs betöltött forráspolc.");
        targetShelfInfoLabel.setText("Nincs betöltött célpolc.");
        hideFeedback();
        sourceShelfField.requestFocus();
    }

    private String formatShelfInfo(String prefix, ShelfResponse shelf) {
        BigDecimal freeWeight = safeDiff(shelf.maxWeightKg(), shelf.currentWeightKg());
        BigDecimal freeVolume = safeDiff(shelf.maxVolumeM3(), shelf.currentVolumeM3());
        return String.format(
                "%s: %s (Zóna: %s, Típus: %s, Max szint: %d)  |  Szabad: %s kg / %s m³",
                prefix, shelf.code(), shelf.zoneCode(), shelf.storageType(),
                shelf.maxTiers(), freeWeight, freeVolume
        );
    }

    private BigDecimal safeDiff(BigDecimal max, BigDecimal current) {
        if (max == null) {
            return BigDecimal.ZERO;
        }
        return current == null ? max : max.subtract(current);
    }

    private void setBusy(boolean busy) {
        this.busy = busy;
        loadSourceButton.setDisable(busy);
        loadTargetButton.setDisable(busy);
        submitButton.setDisable(busy);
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
