package hu.unideb.inf.javafx.service;

import java.util.Optional;

public class TerminalSession {

    private String jwtToken;
    private String username;
    private String role;

    public void start(String jwtToken, String username, String role) {
        if (jwtToken == null || jwtToken.isBlank()) {
            throw new IllegalArgumentException("A JWT token nem lehet üres.");
        }
        this.jwtToken = jwtToken.trim();
        this.username = username;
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

    public String getUsername() {
        return username;
    }

    public String getRole() {
        return role;
    }

    public void clear() {
        this.jwtToken = null;
        this.username = null;
        this.role = null;
    }
}
