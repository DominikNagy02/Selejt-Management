package hu.unideb.inf.javafx.controller;

import hu.unideb.inf.core.dto.ProductResponse;
import hu.unideb.inf.core.dto.ShelfSuggestionResponse;
import hu.unideb.inf.javafx.model.InboundPresenter;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;

import java.util.function.Consumer;

public class InboundController {

    private InboundPresenter presenter;
    private Consumer<String> statusUpdater;
    private boolean busy;

    @FXML
    private TextField barcodeField;

    @FXML
    private Button lookupButton;

    @FXML
    private Label productInfoLabel;

    @FXML
    private TextField quantityField;

    @FXML
    private TextField tierField;

    @FXML
    private TextField batchField;

    @FXML
    private DatePicker expirationDatePicker;

    @FXML
    private Button suggestButton;

    @FXML
    private ListView<ShelfSuggestionResponse> suggestionsListView;

    @FXML
    private Button submitButton;

    @FXML
    private Label feedbackLabel;

    @FXML
    public void initialize() {
        suggestionsListView.setCellFactory(list -> new ListCell<>() {
            @Override
            protected void updateItem(ShelfSuggestionResponse item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                } else {
                    setText(String.format(
                            "%s  |  Zóna: %s  |  Szabad: %s kg / %s m³",
                            item.shelfCode(),
                            item.zoneType(),
                            item.freeWeightKg(),
                            item.freeVolumeM3()
                    ));
                }
            }
        });

        quantityField.textProperty().addListener((obs, oldVal, newVal) -> {
            if (suggestionsListView != null && !suggestionsListView.getItems().isEmpty()) {
                suggestionsListView.getItems().clear();
            }
        });
    }

    public void init(InboundPresenter presenter, Consumer<String> statusUpdater) {
        this.presenter = presenter;
        this.statusUpdater = statusUpdater;
        Platform.runLater(() -> barcodeField.requestFocus());
    }

    public void handleSimulatedScan(String barcode) {
        if (barcodeField != null && !busy) {
            barcodeField.setText(barcode);
            onLookupProduct();
        }
    }

    @FXML
    protected void onLookupProduct() {
        if (presenter == null || busy) {
            return;
        }
        hideFeedback();
        setBusy(true);

        presenter.lookupProduct(barcodeField.getText())
                .thenAccept(outcome -> Platform.runLater(() -> {
                    setBusy(false);
                    if (outcome.success()) {
                        ProductResponse p = outcome.product();
                        String expiryFlag = p.requiresExpiry() ? "KÖTELEZŐ" : "nem kötelező";
                        productInfoLabel.setText(String.format(
                                "%s (%s)  |  Zóna: %s  |  Lejárat: %s",
                                p.name(), p.sku(), p.requiredZoneType(), expiryFlag
                        ));
                        suggestionsListView.getItems().clear();
                        showFeedback(true, outcome.message());
                        updateStatus(outcome.message());
                        quantityField.requestFocus();
                    } else {
                        productInfoLabel.setText("Nincs betöltött termék.");
                        suggestionsListView.getItems().clear();
                        showFeedback(false, outcome.message());
                    }
                }));
    }

    @FXML
    protected void onLoadSuggestions() {
        if (presenter == null || busy) {
            return;
        }
        hideFeedback();
        setBusy(true);

        presenter.loadSuggestions(quantityField.getText())
                .thenAccept(outcome -> Platform.runLater(() -> {
                    setBusy(false);
                    suggestionsListView.getItems().setAll(outcome.suggestions());
                    if (outcome.success() && !outcome.suggestions().isEmpty()) {
                        suggestionsListView.getSelectionModel().selectFirst();
                        showFeedback(true, outcome.message());
                    } else {
                        showFeedback(false, outcome.message());
                    }
                    updateStatus(outcome.message());
                }));
    }

    @FXML
    protected void onSubmitInbound() {
        if (presenter == null || busy) {
            return;
        }
        hideFeedback();
        setBusy(true);

        ShelfSuggestionResponse selectedShelf = suggestionsListView.getSelectionModel().getSelectedItem();
        presenter.submitInbound(
                        selectedShelf,
                        tierField.getText(),
                        batchField.getText(),
                        expirationDatePicker.getValue(),
                        quantityField.getText()
                )
                .thenAccept(outcome -> Platform.runLater(() -> {
                    setBusy(false);
                    showFeedback(outcome.success(), outcome.message());
                    updateStatus(outcome.message());
                    if (outcome.success()) {
                        quantityField.clear();
                        batchField.clear();
                        expirationDatePicker.setValue(null);
                        suggestionsListView.getItems().clear();
                        barcodeField.selectAll();
                        barcodeField.requestFocus();
                    }
                }));
    }

    public void triggerSuggestShelves() {
        if (!suggestButton.isDisable()) {
            onLoadSuggestions();
        }
    }

    public void triggerReset() {
        onResetForm();
    }

    @FXML
    protected void onResetForm() {
        if (busy) {
            return;
        }
        if (presenter != null) {
            presenter.clearSelection();
        }
        barcodeField.clear();
        quantityField.clear();
        tierField.setText("0");
        batchField.clear();
        expirationDatePicker.setValue(null);
        suggestionsListView.getItems().clear();
        productInfoLabel.setText("Nincs betöltött termék.");
        hideFeedback();
        barcodeField.requestFocus();
    }

    private void setBusy(boolean busy) {
        this.busy = busy;
        lookupButton.setDisable(busy);
        suggestButton.setDisable(busy);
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
