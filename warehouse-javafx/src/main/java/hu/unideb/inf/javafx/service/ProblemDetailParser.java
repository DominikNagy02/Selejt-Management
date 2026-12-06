package hu.unideb.inf.javafx.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.LinkedHashMap;
import java.util.Map;

public class ProblemDetailParser {

    private final ObjectMapper objectMapper;

    public ProblemDetailParser() {
        this(new ObjectMapper());
    }

    public ProblemDetailParser(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public ApiProblemException parse(int fallbackStatus, String responseBody) {
        if (responseBody == null || responseBody.isBlank()) {
            return new ApiProblemException(
                    fallbackStatus,
                    "Szerverhiba (" + fallbackStatus + ")",
                    "A szerver nem küldött részletes hibaüzenetet.",
                    "about:blank",
                    Map.of()
            );
        }

        try {
            JsonNode root = objectMapper.readTree(responseBody);
            int status = root.path("status").asInt(fallbackStatus);
            String title = root.path("title").asText("Hiba (" + status + ")");
            String detail = root.path("detail").asText(title);
            String type = root.path("type").asText("about:blank");

            Map<String, String> fieldErrors = extractFieldErrors(root);
            return new ApiProblemException(status, title, detail, type, fieldErrors);
        } catch (Exception e) {
            return new ApiProblemException(
                    fallbackStatus,
                    "Érvénytelen hibaválasz (" + fallbackStatus + ")",
                    responseBody,
                    "about:blank",
                    Map.of()
            );
        }
    }

    private Map<String, String> extractFieldErrors(JsonNode root) {
        JsonNode errorsNode = root.has("fieldErrors") ? root.get("fieldErrors") : root.get("errors");
        if (errorsNode == null || !errorsNode.isObject()) {
            return Map.of();
        }
        Map<String, String> result = new LinkedHashMap<>();
        errorsNode.fields().forEachRemaining(entry -> result.put(entry.getKey(), entry.getValue().asText()));
        return result;
    }
}