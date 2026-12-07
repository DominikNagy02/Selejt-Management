package hu.unideb.inf.javafx.service;

import hu.unideb.inf.core.dto.InboundRequest;
import hu.unideb.inf.core.dto.TaskCompleteRequest;
import hu.unideb.inf.core.dto.TransferRequest;
import hu.unideb.inf.core.enums.InventoryStatus;
import hu.unideb.inf.core.enums.Role;
import hu.unideb.inf.core.enums.TaskStatus;
import hu.unideb.inf.core.enums.TaskType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class HttpWmsTerminalApiTest {

    @Mock
    private HttpClient httpClient;

    @Mock
    private HttpResponse<String> httpResponse;

    private TerminalSession session;
    private HttpWmsTerminalApi api;

    @BeforeEach
    void setUp() {
        session = new TerminalSession();
        session.start("test-jwt", 2L, "worker", "Worker Demo", "WORKER");
        api = new HttpWmsTerminalApi(
                httpClient,
                "http://localhost:8080/",
                session,
                HttpWmsTerminalApi.createObjectMapper(),
                new ProblemDetailParser()
        );
    }

    @Test
    void loginParsesCoreLoginResponseAndOmitsAuthHeaders() {
        mockHttp(200, """
                {
                  "token":"abc",
                  "tokenType":"Bearer",
                  "expiresAt":"2026-12-05T18:00:00Z",
                  "userId":2,
                  "username":"worker",
                  "fullName":"Worker Demo",
                  "role":"WORKER"
                }
                """);

        var result = api.login("worker", "worker123").join();

        assertEquals("abc", result.token());
        assertEquals(2L, result.userId());
        assertEquals(Role.WORKER, result.role());

        ArgumentCaptor<HttpRequest> captor = ArgumentCaptor.forClass(HttpRequest.class);
        verify(httpClient).sendAsync(captor.capture(), any());
        HttpRequest req = captor.getValue();
        assertTrue(req.uri().toString().endsWith("/api/v1/auth/login"));
        assertEquals("application/json", req.headers().firstValue("Content-Type").orElse(""));
        assertTrue(req.headers().firstValue("Authorization").isEmpty());
        assertTrue(req.headers().firstValue("X-User-Id").isEmpty());
        assertTrue(req.headers().firstValue("X-User-Role").isEmpty());
    }

    @Test
    void lookupEndpointsAndSuggestShelvesUseExpectedUrlsAndBearerTokenOnly() {
        mockHttp(200, """
                {"id":1,"sku":"SKU-M8","barcode":"599123","name":"Csavar","unitWeightKg":2.5,"unitVolumeM3":0.02,"requiresExpiry":false,"requiredZoneType":"NORMAL","minStockLevel":10,"active":true}
                """);
        var product = api.findProductByBarcode("599123").join();
        assertEquals(1L, product.id());

        mockHttp(200, """
                {"id":45,"zoneId":1,"zoneCode":"Z-1","code":"S-04-12","storageType":"RACK","maxTiers":3,"maxWeightKg":500,"maxVolumeM3":4,"currentWeightKg":100,"currentVolumeM3":1,"active":true}
                """);
        var shelf = api.findShelfByCode("S-04-12").join();
        assertEquals(45L, shelf.id());

        mockHttp(200, """
                {"content":[{"inventoryItemId":501,"productId":1,"productSku":"SKU-M8","productName":"Csavar","shelfId":45,"shelfCode":"S-04-12","tierLevel":0,"batchNumber":"B1","quantity":20,"status":"STORED"}],"page":0,"size":20,"totalElements":1,"totalPages":1,"first":true,"last":true}
                """);
        var inventory = api.fetchInventoryByShelf(45L).join();
        assertEquals(1, inventory.size());
        assertEquals(501L, inventory.get(0).inventoryItemId());

        mockHttp(200, """
                [{"shelfId":11,"shelfCode":"S-01-01","zoneType":"NORMAL","freeWeightKg":100.0,"freeVolumeM3":1.5}]
                """);
        var shelves = api.suggestShelves(1L, 10).join();
        assertEquals(1, shelves.size());
        assertEquals("S-01-01", shelves.get(0).shelfCode());

        ArgumentCaptor<HttpRequest> captor = ArgumentCaptor.forClass(HttpRequest.class);
        verify(httpClient, atLeastOnce()).sendAsync(captor.capture(), any());
        List<HttpRequest> requests = captor.getAllValues();

        assertTrue(requests.get(0).uri().toString().endsWith("/api/v1/products/barcode/599123"));
        assertTrue(requests.get(1).uri().toString().endsWith("/api/v1/shelves/code/S-04-12"));
        assertTrue(requests.get(2).uri().toString().endsWith("/api/v1/inventory?shelfId=45&status=STORED"));
        assertTrue(requests.get(3).uri().toString().endsWith("/api/v1/inventory/suggest-shelf?productId=1&quantity=10"));

        for (HttpRequest req : requests) {
            assertEquals("Bearer test-jwt", req.headers().firstValue("Authorization").orElse(""));
            assertTrue(req.headers().firstValue("X-User-Id").isEmpty());
            assertTrue(req.headers().firstValue("X-User-Role").isEmpty());
        }
    }

    @Test
    void inboundTasksPageCompleteAndTransferSucceedAndEmptyPostUsesNoBody() {
        mockHttp(201, """
                {"inventoryItemId":88,"productId":1,"productSku":"SKU-M8","productName":"Csavar","shelfId":45,"shelfCode":"S-04-12","tierLevel":0,"batchNumber":"BATCH-1","quantity":50,"currentShelfWeightKg":120.5,"currentShelfVolumeM3":1.2,"status":"STORED"}
                """);
        var inbound = api.submitInbound(new InboundRequest(
                1L, 45L, 0, "BATCH-1", LocalDate.of(2027, 12, 31), 50
        )).join();
        assertEquals(88L, inbound.inventoryItemId());
        assertEquals(InventoryStatus.STORED, inbound.status());

        mockHttp(200, """
                {"content":[{"id":1,"taskType":"PICKING","status":"PENDING","priority":1,"productId":1,"productSku":"SKU-M8","fromShelfCode":"S-04-12","fromTierLevel":0,"quantity":5,"lines":[]}],"page":0,"size":20,"totalElements":1,"totalPages":1,"first":true,"last":true}
                """);
        var tasks = api.fetchMyTasks().join();
        assertEquals(1, tasks.size());
        assertEquals(TaskType.PICKING, tasks.get(0).taskType());

        mockHttp(200, """
                {"id":1,"taskType":"PICKING","status":"IN_PROGRESS","priority":1,"quantity":5,"lines":[]}
                """);
        assertEquals(TaskStatus.IN_PROGRESS, api.acceptTask(1L).join().status());

        mockHttp(200, """
                {"id":1,"taskType":"PICKING","status":"COMPLETED","priority":1,"quantity":5,"lines":[]}
                """);
        assertEquals(TaskStatus.COMPLETED, api.completeTask(1L, new TaskCompleteRequest("S-04-12", 5, "OK")).join().status());

        mockHttp(200, """
                {"inventoryItemId":88,"productId":1,"shelfId":25,"shelfCode":"S-02-05","tierLevel":0,"quantity":5,"status":"STORED"}
                """);
        var transferred = api.submitTransfer(new TransferRequest(88L, 45L, 0, 25L, 0, 5, "Áthelyezés")).join();
        assertEquals("S-02-05", transferred.shelfCode());

        ArgumentCaptor<HttpRequest> captor = ArgumentCaptor.forClass(HttpRequest.class);
        verify(httpClient, atLeastOnce()).sendAsync(captor.capture(), any());
        List<HttpRequest> requests = captor.getAllValues();

        // submitInbound sends JSON Content-Type
        HttpRequest inboundReq = requests.get(0);
        assertEquals("application/json", inboundReq.headers().firstValue("Content-Type").orElse(""));
        assertEquals("Bearer test-jwt", inboundReq.headers().firstValue("Authorization").orElse(""));

        // acceptTask sends no body and omits Content-Type header
        HttpRequest acceptReq = requests.get(2);
        assertTrue(acceptReq.uri().toString().endsWith("/api/v1/tasks/1/accept"));
        assertTrue(acceptReq.headers().firstValue("Content-Type").isEmpty());
        assertEquals(0L, acceptReq.bodyPublisher().orElseThrow().contentLength());
        assertEquals("Bearer test-jwt", acceptReq.headers().firstValue("Authorization").orElse(""));
    }

    @Test
    void non2xxAndInvalidJsonThrowApiProblemException() {
        mockHttp(409, """
                {"title":"Shelf Capacity Exceeded","status":409,"detail":"Polc megtelt"}
                """);
        CompletionException conflictEx = assertThrows(CompletionException.class,
                () -> api.submitInbound(new InboundRequest(1L, 1L, 0, "B1", null, 999)).join());
        ApiProblemException problem = assertInstanceOf(ApiProblemException.class, conflictEx.getCause());
        assertEquals(409, problem.getStatus());

        mockHttp(200, "nem-json");
        CompletionException jsonEx = assertThrows(CompletionException.class, () -> api.fetchMyTasks().join());
        assertInstanceOf(ApiProblemException.class, jsonEx.getCause());
    }

    @Test
    void defaultConstructorAndBaseUrlWork() {
        assertNotNull(HttpWmsTerminalApi.resolveBaseUrl());
        assertNotNull(new HttpWmsTerminalApi(session));
    }

    @SuppressWarnings("unchecked")
    private void mockHttp(int status, String body) {
        when(httpResponse.statusCode()).thenReturn(status);
        when(httpResponse.body()).thenReturn(body);
        when(httpClient.sendAsync(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenReturn(CompletableFuture.completedFuture(httpResponse));
    }
}
