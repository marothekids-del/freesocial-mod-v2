package com.freesocial.messaging;

import com.freesocial.api.ApiResult;
import com.freesocial.api.SupabaseHttpClient;
import com.freesocial.auth.AuthService;
import com.freesocial.security.InputValidator;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

public final class MessagingService {
    private final SupabaseHttpClient http;
    private final AuthService auth;
    private final Executor executor;

    public MessagingService(SupabaseHttpClient http, AuthService auth, Executor executor) {
        this.http = http;
        this.auth = auth;
        this.executor = executor;
    }

    public CompletableFuture<ApiResult<List<DirectMessage>>> fetchConversationAsync(String peerUserId, int limit) {
        if (!auth.isAuthenticated()) return CompletableFuture.completedFuture(ApiResult.fail(401, "Not logged in."));
        String selfId = auth.getCurrentSession().userId();
        String path = "/rest/v1/messages?or=(and(sender_id.eq." + selfId + ",receiver_id.eq." + peerUserId + "),"
                + "and(sender_id.eq." + peerUserId + ",receiver_id.eq." + selfId + "))"
                + "&order=created_at.desc&limit=" + Math.min(Math.max(limit, 1), 100);

        return http.requestAsync("GET", path, auth.getAccessToken(), null, Map.of())
                .thenApply(res -> {
                    if (!res.success() || res.data() == null || !res.data().isJsonArray()) return ApiResult.fail(res.statusCode(), res.errorMessage());
                    List<DirectMessage> msgs = new ArrayList<>();
                    for (JsonElement el : res.data().getAsJsonArray()) {
                        JsonObject row = el.getAsJsonObject();
                        msgs.add(new DirectMessage(
                                row.get("id").getAsString(), row.get("sender_id").getAsString(), row.get("receiver_id").getAsString(),
                                row.get("content").getAsString(), row.get("created_at").getAsString(),
                                row.has("read_at") && !row.get("read_at").isJsonNull()));
                    }
                    Collections.reverse(msgs);
                    return ApiResult.ok(res.statusCode(), msgs);
                });
    }

    public CompletableFuture<ApiResult<Void>> sendMessageAsync(String receiverId, String rawContent) {
        if (!auth.isAuthenticated()) return CompletableFuture.completedFuture(ApiResult.fail(401, "Not logged in."));
        String clean = InputValidator.sanitizeMessage(rawContent);
        if (clean.isEmpty()) return CompletableFuture.completedFuture(ApiResult.fail(400, "Message cannot be empty."));

        JsonObject payload = new JsonObject();
        payload.addProperty("sender_id", auth.getCurrentSession().userId());
        payload.addProperty("receiver_id", receiverId);
        payload.addProperty("content", clean);

        return http.requestAsync("POST", "/rest/v1/messages", auth.getAccessToken(), payload.toString(), Map.of("Prefer", "return=minimal"))
                .thenApply(res -> res.success() ? ApiResult.ok(res.statusCode(), null) : ApiResult.fail(res.statusCode(), res.errorMessage()));
    }
}
