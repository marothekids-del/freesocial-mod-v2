package com.freesocial.api;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

public final class SupabaseHttpClient {
    private final SupabaseConfig config;
    private final HttpClient client;

    public SupabaseHttpClient(SupabaseConfig config, Executor executor) {
        this.config = config;
        this.client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).executor(executor).build();
    }

    public SupabaseConfig getConfig() { return config; }

    public CompletableFuture<ApiResult<JsonElement>> requestAsync(
            String method, String path, String accessToken, String jsonBody, Map<String, String> extraHeaders) {
        if (!config.isValid()) {
            return CompletableFuture.completedFuture(ApiResult.fail(0, "Supabase URL and Anon Key are not configured."));
        }
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create(config.normalizedUrl() + path))
                .timeout(Duration.ofSeconds(15))
                .header("apikey", config.anonKey())
                .header("Content-Type", "application/json")
                .header("Accept", "application/json");

        String bearer = (accessToken != null && !accessToken.isBlank()) ? accessToken : config.anonKey();
        builder.header("Authorization", "Bearer " + bearer);
        if (extraHeaders != null) extraHeaders.forEach(builder::header);

        HttpRequest.BodyPublisher publisher = (jsonBody == null)
                ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(jsonBody, StandardCharsets.UTF_8);
        builder.method(method, publisher);

        return client.sendAsync(builder.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                .thenApply(this::parseResponse)
                .exceptionally(ex -> ApiResult.fail(0, "Network error: " + ex.getMessage()));
    }

    private ApiResult<JsonElement> parseResponse(HttpResponse<String> response) {
        int status = response.statusCode();
        String body = response.body();
        JsonElement parsed = null;
        if (body != null && !body.isBlank()) {
            try { parsed = JsonParser.parseString(body); } catch (Exception ignored) {}
        }
        if (status >= 200 && status < 300) return ApiResult.ok(status, parsed);
        return ApiResult.fail(status, extractErrorMessage(parsed, status));
    }

    private String extractErrorMessage(JsonElement element, int status) {
        if (element != null && element.isJsonObject()) {
            JsonObject obj = element.getAsJsonObject();
            for (String key : new String[]{"msg", "message", "error_description", "error"}) {
                if (obj.has(key) && !obj.get(key).isJsonNull()) return obj.get(key).getAsString();
            }
        }
        return "Request failed (HTTP " + status + ")";
    }
}
