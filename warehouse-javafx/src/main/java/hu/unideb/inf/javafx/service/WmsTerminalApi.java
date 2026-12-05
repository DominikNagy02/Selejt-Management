package hu.unideb.inf.javafx.service;

import hu.unideb.inf.core.dto.InboundRequest;
import hu.unideb.inf.core.dto.InboundResponse;
import hu.unideb.inf.core.dto.LoginResponse;
import hu.unideb.inf.core.dto.ProductResponse;
import hu.unideb.inf.core.dto.ShelfResponse;
import hu.unideb.inf.core.dto.ShelfSuggestionResponse;
import hu.unideb.inf.core.dto.TaskCompleteRequest;
import hu.unideb.inf.core.dto.TaskResponse;
import hu.unideb.inf.core.dto.TransferRequest;

import java.util.List;
import java.util.concurrent.CompletableFuture;

public interface WmsTerminalApi {

    CompletableFuture<LoginResponse> login(String username, String password);

    CompletableFuture<ProductResponse> findProductByBarcode(String barcode);

    CompletableFuture<ShelfResponse> findShelfByCode(String shelfCode);

    CompletableFuture<List<InboundResponse>> fetchInventoryByShelf(long shelfId);

    CompletableFuture<List<ShelfSuggestionResponse>> suggestShelves(long productId, int quantity);

    CompletableFuture<InboundResponse> submitInbound(InboundRequest request);

    CompletableFuture<List<TaskResponse>> fetchMyTasks();

    CompletableFuture<TaskResponse> acceptTask(long taskId);

    CompletableFuture<TaskResponse> completeTask(long taskId, TaskCompleteRequest request);

    CompletableFuture<InboundResponse> submitTransfer(TransferRequest request);
}