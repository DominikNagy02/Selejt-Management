package hu.unideb.inf.javafx.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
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
        session.start("test-jwt", "worker", "WORKER");
        api = new HttpWmsTerminalApi(
                httpClient,
                "http://localhost:8080/",
                session,
                HttpWmsTerminalApi.createObjectMapper(),
                new ProblemDetailParser()
        );
    }

    @Test
    void loginParsesSuccessfulResponse() {
        mockHttp(200, """
                {"jwtToken":"abc","username":"worker","role":"WORKER"}
                """);

        var result = api.login("worker", "worker123").join();

        assertEquals("abc", result.jwtToken());
        assertEquals("WORKER", result.role());
    }

    @Test
    void suggestShelvesAndFetchTasksParseJsonLists() {
        mockHttp(200, """
                [{"shelfId":11,"shelfCode":"S-01-01","zoneType":"NORMAL","remainingWeightKg":100.0,"remainingVolumeM3":1.5}]
                """);
        List<WmsTerminalApi.ShelfSuggestion> shelves = api.suggestShelves("599123", 10).join();
        assertEquals(1, shelves.size());
        assertEquals("S-01-01", shelves.get(0).shelfCode());

        mockHttp(200, """
                [{"id":1,"taskType":"PICKING","status":"PENDING","priority":1,"productName":"Csavar","lotNumber":"L1","sourceShelfCode":"S-01-01","sourceTierLevel":0,"targetShelfCode":null,"targetTierLevel":0,"quantity":5}]
                """);
        List<WmsTerminalApi.TerminalTask> tasks = api.fetchMyTasks().join();
        assertEquals(1, tasks.size());
        assertEquals("PICKING", tasks.get(0).taskType());
    }

    @Test
    void inboundTaskTransitionsAndTransferSucceed() {
        mockHttp(201, """
                {"inventoryItemId":88,"shelfCode":"S-04-12","quantity":50,"currentShelfWeightKg":120.5,"currentShelfVolumeM3":1.2,"status":"STORED"}
                """);
        var inbound = api.submitInbound(new WmsTerminalApi.InboundRequest(
                "599123", 45L, 0, "BATCH-1", 50, LocalDate.of(2027, 12, 31)
        )).join();
        assertEquals(88L, inbound.inventoryItemId());

        mockHttp(200, """
                {"id":1,"taskType":"PICKING","status":"IN_PROGRESS","priority":1,"productName":"Csavar","lotNumber":"L1","sourceShelfCode":"S-01-01","sourceTierLevel":0,"targetShelfCode":null,"targetTierLevel":0,"quantity":5}
                """);
        assertEquals("IN_PROGRESS", api.acceptTask(1L).join().status());
        assertEquals("IN_PROGRESS", api.completeTask(1L).join().status());

        mockHttp(204, "");
        assertDoesNotThrow(() -> api.submitTransfer(
                new WmsTerminalApi.TransferRequest("S-01-01", 0, "S-02-01", 0, 5)
        ).join());
    }

    @Test
    void non2xxResponseThrowsParsedApiProblemException() {
        mockHttp(409, """
                {"title":"Shelf Capacity Exceeded","status":409,"detail":"Polc megtelt"}
                """);

        CompletionException ex = assertThrows(CompletionException.class,
                () -> api.submitInbound(new WmsTerminalApi.InboundRequest("599", 1L, 0, "B1", 999, null)).join());
        ApiProblemException problem = assertInstanceOf(ApiProblemException.class, ex.getCause());

        assertEquals(409, problem.getStatus());
        assertEquals("Polc megtelt", problem.getDetail());
    }

    @Test
    void invalidJsonResponseThrowsApiProblemException() {
        mockHttp(200, "nem-json");

        CompletionException ex = assertThrows(CompletionException.class,
                () -> api.fetchMyTasks().join());
        assertInstanceOf(ApiProblemException.class, ex.getCause());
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