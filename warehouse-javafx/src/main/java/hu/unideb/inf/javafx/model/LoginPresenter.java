package hu.unideb.inf.javafx.model;

import hu.unideb.inf.javafx.service.ApiProblemException;
import hu.unideb.inf.javafx.service.TerminalSession;
import hu.unideb.inf.javafx.service.WmsTerminalApi;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

public class LoginPresenter {

    public record LoginOutcome(boolean success, String message) {
        public static LoginOutcome ok(String message) {
            return new LoginOutcome(true, message);
        }

        public static LoginOutcome fail(String message) {
            return new LoginOutcome(false, message);
        }
    }

    private WmsTerminalApi api;
    private final TerminalSession session;

    public LoginPresenter(WmsTerminalApi api, TerminalSession session) {
        this.api = api;
        this.session = session;
    }

    public void setApi(WmsTerminalApi api) {
        this.api = api;
    }

    public CompletableFuture<LoginOutcome> login(String username, String password) {
        if (username == null || username.isBlank()) {
            return CompletableFuture.completedFuture(LoginOutcome.fail("A felhasználónév megadása kötelező."));
        }
        if (password == null || password.isBlank()) {
            return CompletableFuture.completedFuture(LoginOutcome.fail("A jelszó megadása kötelező."));
        }

        return api.login(username.trim(), password)
                .thenApply(result -> {
                    session.start(result.jwtToken(), result.username(), result.role());
                    return LoginOutcome.ok("Sikeres bejelentkezés: " + result.username());
                })
                .exceptionally(throwable -> {
                    Throwable cause = (throwable instanceof CompletionException && throwable.getCause() != null)
                            ? throwable.getCause()
                            : throwable;

                    if (cause instanceof ApiProblemException problem) {
                        if (problem.getStatus() == 401) {
                            return LoginOutcome.fail("Hibás felhasználónév vagy jelszó (401).");
                        }
                        return LoginOutcome.fail(problem.getDetail());
                    }
                    return LoginOutcome.fail("A szerver nem érhető el. Kapcsold be a demó módot, vagy ellenőrizd a kapcsolatot.");
                });
    }
}