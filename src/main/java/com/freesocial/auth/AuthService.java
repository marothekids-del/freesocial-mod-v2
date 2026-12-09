package com.freesocial.auth;

import com.freesocial.api.ApiResult;
import com.freesocial.api.SupabaseHttpClient;
import com.freesocial.security.InputValidator;
import com.google.gson.JsonObject;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.session.Session;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

public final class AuthService {
    private final SupabaseHttpClient http;
    private final SessionStorage storage;
    private final Executor executor;
    private volatile AuthSession currentSession;

    public AuthService(SupabaseHttpClient http, SessionStorage storage, Executor executor) {
        this.http = http;
        this.storage = storage;
        this.executor = executor;
    }

    public boolean isAuthenticated() { return currentSession != null && !currentSession.isExpired(); }
    public AuthSession getCurrentSession() { return currentSession; }
    public String getAccessToken() { return currentSession != null ? currentSession.accessToken() : null; }

    public CompletableFuture<Boolean> restoreSessionAsync() {
        Optional<AuthSession> saved = storage.load();
        if (saved.isEmpty()) return CompletableFuture.completedFuture(false);
        AuthSession session = saved.get();
        if (!session.isExpired()) {
            this.currentSession = session;
            return CompletableFuture.completedFuture(true);
        }
        if (session.refreshToken() == null || session.refreshToken().isBlank()) {
            storage.clear();
            return CompletableFuture.completedFuture(false);
        }
        return refreshTokenAsync(session.refreshToken());
    }

    private CompletableFuture<Boolean> refreshTokenAsync(String refreshToken) {
        JsonObject payload = new JsonObject();
        payload.addProperty("refresh_token", refreshToken);
        return http.requestAsync("POST", "/auth/v1/token?grant_type=refresh_token", null, payload.toString(), Map.of())
                .thenApply(res -> {
                    if (!res.success() || res.data() == null || !res.data().isJsonObject()) {
                        storage.clear();
                        currentSession = null;
                        return false;
                    }
                    AuthSession refreshed = parseSessionFromAuthResponse(res.data().getAsJsonObject());
                    if (refreshed == null) { storage.clear(); return false; }
                    this.currentSession = refreshed;
                    storage.save(refreshed);
                    return true;
                });
    }

    public CompletableFuture<ApiResult<String>> registerAsync(String email, String username, String password, String confirmPassword) {
        if (!InputValidator.isValidEmail(email)) return CompletableFuture.completedFuture(ApiResult.fail(400, "Enter a valid email address."));
        if (!InputValidator.isValidUsername(username)) return CompletableFuture.completedFuture(ApiResult.fail(400, "Username must be 3-20 alphanumeric/underscore characters."));
        if (!InputValidator.isValidPassword(password)) return CompletableFuture.completedFuture(ApiResult.fail(400, "Password must be at least 8 characters."));
        if (!password.equals(confirmPassword)) return CompletableFuture.completedFuture(ApiResult.fail(400, "Passwords do not match."));

        Session mcSession = MinecraftClient.getInstance().getSession();
        String mcUsername = mcSession != null ? mcSession.getUsername() : "";
        String mcUuid = (mcSession != null && mcSession.getUuidOrNull() != null) ? mcSession.getUuidOrNull().toString() : "";

        JsonObject metadata = new JsonObject();
        metadata.addProperty("username", username.trim());
        metadata.addProperty("minecraft_username", mcUsername);
        metadata.addProperty("minecraft_uuid", mcUuid);

        JsonObject body = new JsonObject();
        body.addProperty("email", email.trim());
        body.addProperty("password", password);
        body.add("data", metadata);

        return http.requestAsync("POST", "/auth/v1/signup", null, body.toString(), Map.of())
                .thenApply(res -> {
                    if (!res.success()) return ApiResult.fail(res.statusCode(), res.errorMessage());
                    if (res.data() != null && res.data().isJsonObject()) {
                        JsonObject obj = res.data().getAsJsonObject();
                        if (obj.has("access_token") && !obj.get("access_token").isJsonNull()) {
                            AuthSession session = parseSessionFromAuthResponse(obj);
                            if (session != null) { this.currentSession = session; storage.save(session); }
                        }
                    }
                    return ApiResult.ok(res.statusCode(), "Account created. Check your inbox to verify your email.");
                });
    }

    public CompletableFuture<ApiResult<AuthSession>> loginAsync(String email, String password) {
        if (!InputValidator.isValidEmail(email) || password == null || password.isEmpty()) {
            return CompletableFuture.completedFuture(ApiResult.fail(400, "Enter a valid email and password."));
        }
        JsonObject body = new JsonObject();
        body.addProperty("email", email.trim());
        body.addProperty("password", password);

        return http.requestAsync("POST", "/auth/v1/token?grant_type=password", null, body.toString(), Map.of())
                .thenApply(res -> {
                    if (!res.success() || res.data() == null || !res.data().isJsonObject()) {
                        return ApiResult.fail(res.statusCode(), res.errorMessage());
                    }
                    AuthSession session = parseSessionFromAuthResponse(res.data().getAsJsonObject());
                    if (session == null) return ApiResult.fail(500, "Invalid authentication payload.");
                    this.currentSession = session;
                    storage.save(session);
                    return ApiResult.ok(res.statusCode(), session);
                });
    }

    public CompletableFuture<ApiResult<String>> resendVerificationAsync(String email) {
        if (!InputValidator.isValidEmail(email)) return CompletableFuture.completedFuture(ApiResult.fail(400, "Enter a valid email address."));
        JsonObject body = new JsonObject();
        body.addProperty("type", "signup");
        body.addProperty("email", email.trim());
        return http.requestAsync("POST", "/auth/v1/resend", null, body.toString(), Map.of())
                .thenApply(res -> res.success() ? ApiResult.ok(res.statusCode(), "Verification email resent.") : ApiResult.fail(res.statusCode(), res.errorMessage()));
    }

    public CompletableFuture<ApiResult<String>> requestPasswordResetAsync(String email) {
        if (!InputValidator.isValidEmail(email)) return CompletableFuture.completedFuture(ApiResult.fail(400, "Enter a valid email address."));
        JsonObject body = new JsonObject();
        body.addProperty("email", email.trim());
        return http.requestAsync("POST", "/auth/v1/recover", null, body.toString(), Map.of())
                .thenApply(res -> res.success() ? ApiResult.ok(res.statusCode(), "Password recovery email sent.") : ApiResult.fail(res.statusCode(), res.errorMessage()));
    }

    public CompletableFuture<Void> logoutAsync() {
        String token = getAccessToken();
        this.currentSession = null;
        storage.clear();
        if (token == null) return CompletableFuture.completedFuture(null);
        return http.requestAsync("POST", "/auth/v1/logout", token, null, Map.of()).thenAccept(r -> {});
    }

    private AuthSession parseSessionFromAuthResponse(JsonObject obj) {
        if (!obj.has("access_token") || !obj.has("user")) return null;
        String access = obj.get("access_token").getAsString();
        String refresh = obj.has("refresh_token") && !obj.get("refresh_token").isJsonNull() ? obj.get("refresh_token").getAsString() : "";
        long expiresIn = obj.has("expires_in") ? obj.get("expires_in").getAsLong() : 3600L;
        JsonObject user = obj.getAsJsonObject("user");
        String userId = user.get("id").getAsString();
        String email = user.has("email") && !user.get("email").isJsonNull() ? user.get("email").getAsString() : "";
        boolean verified = user.has("email_confirmed_at") && !user.get("email_confirmed_at").isJsonNull();
        return new AuthSession(access, refresh, userId, email, verified, Instant.now().getEpochSecond() + expiresIn);
    }
}
