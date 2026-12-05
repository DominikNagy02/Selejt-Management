package hu.unideb.inf.javafx.service;

import hu.unideb.inf.core.dto.LoginResponse;

import java.util.Optional;

public class TerminalSession {

    private String jwtToken;
    private Long userId;
    private String username;
    private String fullName;
    private String role;

    public void start(LoginResponse response) {
        if (response == null) {
            throw new IllegalArgumentException("A bejelentkezési válasz nem lehet null.");
        }
        String roleName = response.role() != null ? response.role().name() : null;
        start(response.token(), response.userId(), response.username(), response.fullName(), roleName);
    }

    public void start(String jwtToken, String username, String role) {
        start(jwtToken, null, username, username, role);
    }

    public void start(String jwtToken, Long userId, String username, String fullName, String role) {
        if (jwtToken == null || jwtToken.isBlank()) {
            throw new IllegalArgumentException("A JWT token nem lehet üres.");
        }
        this.jwtToken = jwtToken.trim();
        this.userId = userId;
        this.username = username;
        this.fullName = fullName;
        this.role = role;
    }

    public boolean isAuthenticated() {
        return jwtToken != null && !jwtToken.isBlank();
    }

    public Optional<String> getAuthorizationHeader() {
        if (!isAuthenticated()) {
            return Optional.empty();
        }
        return Optional.of("Bearer " + jwtToken);
    }

    public String getJwtToken() {
        return jwtToken;
    }

    public Long getUserId() {
        return userId;
    }

    public String getUsername() {
        return username;
    }

    public String getFullName() {
        return fullName;
    }

    public String getRole() {
        return role;
    }

    public void clear() {
        this.jwtToken = null;
        this.userId = null;
        this.username = null;
        this.fullName = null;
        this.role = null;
    }
}