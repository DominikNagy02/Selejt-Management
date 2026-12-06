package hu.unideb.inf.javafx.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import hu.unideb.inf.core.dto.InboundRequest;
import hu.unideb.inf.core.dto.InboundResponse;
import hu.unideb.inf.core.dto.LoginRequest;
import hu.unideb.inf.core.dto.LoginResponse;
import hu.unideb.inf.core.dto.PageResponse;
import hu.unideb.inf.core.dto.ProductResponse;
import hu.unideb.inf.core.dto.ShelfResponse;
import hu.unideb.inf.core.dto.ShelfSuggestionResponse;
import hu.unideb.inf.core.dto.TaskCompleteRequest;
import hu.unideb.inf.core.dto.TaskResponse;
import hu.unideb.inf.core.dto.TransferRequest;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

public class HttpWmsTerminalApi implements WmsTerminalApi {

    public static final String DEFAULT_BASE_URL = "http://localhost:8080";

    private final HttpClient httpClient;
    private final String baseUrl;
    private final TerminalSession session;
    private final ObjectMapper objectMapper;
    private final ProblemDetailParser problemParser;

    public HttpWmsTerminalApi(TerminalSession session) {
        this(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build(),
                resolveBaseUrl(),
                session,
                createObjectMapper(),
                new ProblemDetailParser()
        );
    }

    public HttpWmsTerminalApi(
            HttpClient httpClient,
            String baseUrl,
            TerminalSession session,
            ObjectMapper objectMapper,
            ProblemDetailParser problemParser
    ) {
        this.httpClient = httpClient;
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.session = session;
        this.objectMapper = objectMapper;
        this.problemParser = problemParser;
    }

    public static String resolveBaseUrl() {
        String env = System.getenv("WMS_BACKEND_URL");
        return (env == null || env.isBlank()) ? DEFAULT_BASE_URL : env.trim();
    }

    public static ObjectMapper createObjectMapper() {
        ObjectMapper mapper = new ObjectMapper();
        mapper.registerModule(new JavaTimeModule());
        mapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        mapper.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        return mapper;
    }

    @Override
    public CompletableFuture<LoginResponse> login(String username, String password) {
        return sendPost(
                "/api/v1/auth/login",
                new LoginRequest(username, password),
                false,
                new TypeReference<>() {}
        );
    }

    @Override
    public CompletableFuture<ProductResponse> findProductByBarcode(String barcode) {
        String path = "/api/v1/products/barcode/" + encodePathSegment(barcode);
        return sendGet(path, new TypeReference<>() {});
    }

    @Override
    public CompletableFuture<ShelfResponse> findShelfByCode(String shelfCode) {
        String path = "/api/v1/shelves/code/" + encodePathSegment(shelfCode);
        return sendGet(path, new TypeReference<>() {});
    }

    @Override
    public CompletableFuture<List<InboundResponse>> fetchInventoryByShelf(long shelfId) {
        String path = "/api/v1/inventory?shelfId=" + shelfId;
        return sendGet(path, new TypeReference<PageResponse<InboundResponse>>() {})
                .thenApply(this::extractContent);
    }

    @Override
    public CompletableFuture<List<ShelfSuggestionResponse>> suggestShelves(long productId, int quantity) {
        String path = "/api/v1/inventory/suggest-shelf?productId=" + productId + "&quantity=" + quantity;
        return sendGet(path, new TypeReference<>() {});
    }

    @Override
    public CompletableFuture<InboundResponse> submitInbound(InboundRequest request) {
        return sendPost("/api/v1/inventory/inbound", request, true, new TypeReference<>() {});
    }

    @Override
    public CompletableFuture<List<TaskResponse>> fetchMyTasks() {
        return sendGet("/api/v1/tasks/my-tasks", new TypeReference<PageResponse<TaskResponse>>() {})
                .thenApply(this::extractContent);
    }

    @Override
    public CompletableFuture<TaskResponse> acceptTask(long taskId) {
        return sendPost("/api/v1/tasks/" + taskId + "/accept", null, true, new TypeReference<>() {});
    }

    @Override
    public CompletableFuture<TaskResponse> completeTask(long taskId, TaskCompleteRequest request) {
        return sendPost("/api/v1/tasks/" + taskId + "/complete", request, true, new TypeReference<>() {});
    }

    @Override
    public CompletableFuture<InboundResponse> submitTransfer(TransferRequest request) {
        return sendPost("/api/v1/inventory/transfer", request, true, new TypeReference<>() {});
    }

    // --- Belső segédmetódusok ---

    private <T> List<T> extractContent(PageResponse<T> page) {
        return (page == null || page.content() == null) ? List.of() : page.content();
    }

    private String encodePathSegment(String value) {
        return URLEncoder.encode(value == null ? "" : value.trim(), StandardCharsets.UTF_8)
                .replace("+", "%20");
    }

    private <T> CompletableFuture<T> sendGet(String path, TypeReference<T> responseType) {
        HttpRequest request = baseRequest(path, true).GET().build();
        return execute(request, responseType);
    }

    private <T> CompletableFuture<T> sendPost(
            String path,
            Object body,
            boolean authenticated,
            TypeReference<T> responseType
    ) {
        try {
            String json = (body == null) ? "" : objectMapper.writeValueAsString(body);
            HttpRequest request = baseRequest(path, authenticated)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8))
                    .build();
            return execute(request, responseType);
        } catch (Exception e) {
            return CompletableFuture.failedFuture(
                    new ApiProblemException(0, "Kérés összeállítási hiba", e.getMessage(), "about:blank", Map.of())
            );
        }
    }

    private HttpRequest.Builder baseRequest(String path, boolean authenticated) {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + path))
                .timeout(Duration.ofSeconds(10))
                .header("Accept", "application/json");

        if (authenticated && session != null) {
            session.getAuthorizationHeader().ifPresent(header -> builder.header("Authorization", header));
            if (session.getUserId() != null) {
                builder.header("X-User-Id", String.valueOf(session.getUserId()));
            }
            if (session.getRole() != null && !session.getRole().isBlank()) {
                builder.header("X-User-Role", session.getRole());
            }
        }
        return builder;
    }

    private <T> CompletableFuture<T> execute(HttpRequest request, TypeReference<T> responseType) {
        return httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                .thenApply(response -> handleResponse(response, responseType));
    }

    private <T> T handleResponse(HttpResponse<String> response, TypeReference<T> responseType) {
        int status = response.statusCode();
        String body = response.body();

        if (status < 200 || status >= 300) {
            throw problemParser.parse(status, body);
        }
        if (responseType == null || body == null || body.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(body, responseType);
        } catch (Exception e) {
            throw new ApiProblemException(
                    status,
                    "Válasz feldolgozási hiba",
                    "Nem sikerült beolvasni a szerver válaszát: " + e.getMessage(),
                    "about:blank",
                    Map.of()
            );
        }
    }
}