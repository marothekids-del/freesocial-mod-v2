package com.freesocial.friends;

import com.freesocial.api.ApiResult;
import com.freesocial.api.SupabaseHttpClient;
import com.freesocial.auth.AuthService;
import com.freesocial.profiles.PlayerProfile;
import com.freesocial.profiles.ProfileService;
import com.freesocial.security.InputValidator;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

public final class FriendsService {
    private final SupabaseHttpClient http;
    private final AuthService auth;
    private final Executor executor;

    public FriendsService(SupabaseHttpClient http, AuthService auth, Executor executor) {
        this.http = http;
        this.auth = auth;
        this.executor = executor;
    }

    public CompletableFuture<ApiResult<List<PlayerProfile>>> searchUsersAsync(String query) {
        if (!auth.isAuthenticated()) return CompletableFuture.completedFuture(ApiResult.fail(401, "Not logged in."));
        String sanitized = InputValidator.sanitizeSearchTerm(query);
        if (sanitized.length() < 2) return CompletableFuture.completedFuture(ApiResult.ok(200, List.of()));

        String encoded = URLEncoder.encode("%" + sanitized + "%", StandardCharsets.UTF_8);
        String path = "/rest/v1/profiles?username=ilike." + encoded
                + "&id=neq." + auth.getCurrentSession().userId()
                + "&select=id,username,minecraft_username,minecraft_uuid,bio,status_text,last_seen_at&limit=20";

        return http.requestAsync("GET", path, auth.getAccessToken(), null, Map.of())
                .thenApply(res -> {
                    if (!res.success() || res.data() == null || !res.data().isJsonArray()) return ApiResult.fail(res.statusCode(), res.errorMessage());
                    List<PlayerProfile> results = new ArrayList<>();
                    for (JsonElement el : res.data().getAsJsonArray()) results.add(ProfileService.fromJson(el.getAsJsonObject()));
                    return ApiResult.ok(res.statusCode(), results);
                });
    }

    public CompletableFuture<ApiResult<String>> sendFriendRequestAsync(String targetUserId) {
        if (!auth.isAuthenticated()) return CompletableFuture.completedFuture(ApiResult.fail(401, "Not logged in."));
        String selfId = auth.getCurrentSession().userId();
        if (selfId.equals(targetUserId)) return CompletableFuture.completedFuture(ApiResult.fail(400, "Cannot send request to yourself."));

        JsonObject payload = new JsonObject();
        payload.addProperty("sender_id", selfId);
        payload.addProperty("receiver_id", targetUserId);
        payload.addProperty("status", "pending");

        return http.requestAsync("POST", "/rest/v1/friend_requests", auth.getAccessToken(), payload.toString(), Map.of("Prefer", "return=minimal"))
                .thenApply(res -> res.success() ? ApiResult.ok(res.statusCode(), "Friend request sent.") : ApiResult.fail(res.statusCode(), res.errorMessage()));
    }

    public CompletableFuture<ApiResult<List<FriendRequestEntry>>> listPendingRequestsAsync() {
        if (!auth.isAuthenticated()) return CompletableFuture.completedFuture(ApiResult.fail(401, "Not logged in."));
        String selfId = auth.getCurrentSession().userId();
        String path = "/rest/v1/friend_requests?status=eq.pending"
                + "&or=(sender_id.eq." + selfId + ",receiver_id.eq." + selfId + ")"
                + "&select=id,sender_id,receiver_id,status,sender:profiles!friend_requests_sender_id_fkey(username,minecraft_username),receiver:profiles!friend_requests_receiver_id_fkey(username,minecraft_username)";

        return http.requestAsync("GET", path, auth.getAccessToken(), null, Map.of())
                .thenApply(res -> {
                    if (!res.success() || res.data() == null || !res.data().isJsonArray()) return ApiResult.fail(res.statusCode(), res.errorMessage());
                    List<FriendRequestEntry> list = new ArrayList<>();
                    for (JsonElement el : res.data().getAsJsonArray()) {
                        JsonObject row = el.getAsJsonObject();
                        String id = row.get("id").getAsString();
                        String senderId = row.get("sender_id").getAsString();
                        String receiverId = row.get("receiver_id").getAsString();
                        boolean incoming = receiverId.equals(selfId);
                        JsonObject otherObj = incoming ? row.getAsJsonObject("sender") : row.getAsJsonObject("receiver");
                        String otherUser = otherObj != null && otherObj.has("username") ? otherObj.get("username").getAsString() : "Unknown";
                        String otherMc = otherObj != null && otherObj.has("minecraft_username") && !otherObj.get("minecraft_username").isJsonNull()
                                ? otherObj.get("minecraft_username").getAsString() : "";
                        list.add(new FriendRequestEntry(id, senderId, receiverId, otherUser, otherMc, "pending", incoming));
                    }
                    return ApiResult.ok(res.statusCode(), list);
                });
    }

    public CompletableFuture<ApiResult<Void>> acceptRequestAsync(String requestId) {
        if (!auth.isAuthenticated()) return CompletableFuture.completedFuture(ApiResult.fail(401, "Not logged in."));
        JsonObject rpcBody = new JsonObject();
        rpcBody.addProperty("p_request_id", requestId);
        return http.requestAsync("POST", "/rest/v1/rpc/accept_friend_request", auth.getAccessToken(), rpcBody.toString(), Map.of())
                .thenApply(res -> res.success() ? ApiResult.ok(res.statusCode(), null) : ApiResult.fail(res.statusCode(), res.errorMessage()));
    }

    public CompletableFuture<ApiResult<Void>> declineOrCancelRequestAsync(String requestId) {
        if (!auth.isAuthenticated()) return CompletableFuture.completedFuture(ApiResult.fail(401, "Not logged in."));
        return http.requestAsync("DELETE", "/rest/v1/friend_requests?id=eq." + requestId, auth.getAccessToken(), null, Map.of())
                .thenApply(res -> res.success() ? ApiResult.ok(res.statusCode(), null) : ApiResult.fail(res.statusCode(), res.errorMessage()));
    }

    public CompletableFuture<ApiResult<List<FriendEntry>>> listFriendsAsync() {
        if (!auth.isAuthenticated()) return CompletableFuture.completedFuture(ApiResult.fail(401, "Not logged in."));
        String selfId = auth.getCurrentSession().userId();
        String path = "/rest/v1/friendships?or=(user_a.eq." + selfId + ",user_b.eq." + selfId + ")"
                + "&select=id,user_a,user_b,"
                + "profile_a:profiles!friendships_user_a_fkey(id,username,minecraft_username,minecraft_uuid,bio,status_text,last_seen_at),"
                + "profile_b:profiles!friendships_user_b_fkey(id,username,minecraft_username,minecraft_uuid,bio,status_text,last_seen_at)";

        return http.requestAsync("GET", path, auth.getAccessToken(), null, Map.of())
                .thenApply(res -> {
                    if (!res.success() || res.data() == null || !res.data().isJsonArray()) return ApiResult.fail(res.statusCode(), res.errorMessage());
                    List<FriendEntry> friends = new ArrayList<>();
                    JsonArray arr = res.data().getAsJsonArray();
                    for (JsonElement el : arr) {
                        JsonObject row = el.getAsJsonObject();
                        String friendshipId = row.get("id").getAsString();
                        String userA = row.get("user_a").getAsString();
                        JsonObject friendObj = userA.equals(selfId) ? row.getAsJsonObject("profile_b") : row.getAsJsonObject("profile_a");
                        if (friendObj != null) friends.add(new FriendEntry(friendshipId, ProfileService.fromJson(friendObj)));
                    }
                    return ApiResult.ok(res.statusCode(), friends);
                });
    }

    public CompletableFuture<ApiResult<Void>> removeFriendAsync(String friendshipId) {
        if (!auth.isAuthenticated()) return CompletableFuture.completedFuture(ApiResult.fail(401, "Not logged in."));
        return http.requestAsync("DELETE", "/rest/v1/friendships?id=eq." + friendshipId, auth.getAccessToken(), null, Map.of())
                .thenApply(res -> res.success() ? ApiResult.ok(res.statusCode(), null) : ApiResult.fail(res.statusCode(), res.errorMessage()));
    }
}
