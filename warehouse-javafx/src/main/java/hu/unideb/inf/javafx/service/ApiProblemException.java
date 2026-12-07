package hu.unideb.inf.javafx.service;

import java.util.Collections;
import java.util.Map;

public class ApiProblemException extends RuntimeException {

    private final int status;
    private final String title;
    private final String detail;
    private final String type;
    private final Map<String, String> fieldErrors;

    public ApiProblemException(int status, String title, String detail, String type, Map<String, String> fieldErrors) {
        super(detail != null && !detail.isBlank() ? detail : title);
        this.status = status;
        this.title = title;
        this.detail = detail;
        this.type = type;
        this.fieldErrors = fieldErrors == null
                ? Collections.emptyMap()
                : Collections.unmodifiableMap(fieldErrors);
    }

    public int getStatus() {
        return status;
    }

    public String getTitle() {
        return title;
    }

    public String getDetail() {
        return detail;
    }

    public String getType() {
        return type;
    }

    public Map<String, String> getFieldErrors() {
        return fieldErrors;
    }
}