package com.freesocial.profiles;

import com.freesocial.api.ApiResult;
import com.freesocial.api.SupabaseHttpClient;
import com.freesocial.auth.AuthService;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.session.Session;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

public final class ProfileService {
    private final SupabaseHttpClient http;
    private final AuthService auth;
    private final Executor executor;
    private volatile PlayerProfile cachedSelf;

    public ProfileService(SupabaseHttpClient http, AuthService auth, Executor executor) {
        this.http = http;
        this.auth = auth;
        this.executor = executor;
    }

    public PlayerProfile getCachedSelf() { return cachedSelf; }

    public CompletableFuture<ApiResult<PlayerProfile>> fetchOwnProfileAsync() {
        if (!auth.isAuthenticated()) return CompletableFuture.completedFuture(ApiResult.fail(401, "Not logged in."));
        String path = "/rest/v1/profiles?id=eq." + auth.getCurrentSession().userId() + "&select=*";
        return http.requestAsync("GET", path, auth.getAccessToken(), null, Map.of())
                .thenApply(res -> {
                    if (!res.success() || res.data() == null || !res.data().isJsonArray()) return ApiResult.fail(res.statusCode(), res.errorMessage());
                    JsonArray arr = res.data().getAsJsonArray();
                    if (arr.isEmpty()) return ApiResult.fail(404, "Profile not found.");
                    PlayerProfile profile = fromJson(arr.get(0).getAsJsonObject());
                    this.cachedSelf = profile;
                    return ApiResult.ok(res.statusCode(), profile);
                });
    }

    public CompletableFuture<Void> syncMinecraftIdentityAsync() {
        if (!auth.isAuthenticated()) return CompletableFuture.completedFuture(null);
        Session mc = MinecraftClient.getInstance().getSession();
        if (mc == null || mc.getUuidOrNull() == null) return CompletableFuture.completedFuture(null);

        JsonObject patch = new JsonObject();
        patch.addProperty("minecraft_username", mc.getUsername());
        patch.addProperty("minecraft_uuid", mc.getUuidOrNull().toString());
        patch.addProperty("last_seen_at", Instant.now().toString());

        String path = "/rest/v1/profiles?id=eq." + auth.getCurrentSession().userId();
        return http.requestAsync("PATCH", path, auth.getAccessToken(), patch.toString(), Map.of("Prefer", "return=minimal"))
                .thenAccept(r -> fetchOwnProfileAsync());
    }

    public CompletableFuture<ApiResult<Void>> updateBioAsync(String newBio) {
        if (!auth.isAuthenticated()) return CompletableFuture.completedFuture(ApiResult.fail(401, "Not logged in."));
        String safeBio = newBio == null ? "" : newBio.trim();
        if (safeBio.length() > 240) safeBio = safeBio.substring(0, 240);

        JsonObject patch = new JsonObject();
        patch.addProperty("bio", safeBio);
        String path = "/rest/v1/profiles?id=eq." + auth.getCurrentSession().userId();
        return http.requestAsync("PATCH", path, auth.getAccessToken(), patch.toString(), Map.of("Prefer", "return=minimal"))
                .thenApply(res -> res.success() ? ApiResult.ok(res.statusCode(), null) : ApiResult.fail(res.statusCode(), res.errorMessage()));
    }

    public CompletableFuture<Void> sendPresenceHeartbeatAsync(String activity) {
        if (!auth.isAuthenticated()) return CompletableFuture.completedFuture(null);
        JsonObject patch = new JsonObject();
        patch.addProperty("status_text", activity);
        patch.addProperty("last_seen_at", Instant.now().toString());
        String path = "/rest/v1/profiles?id=eq." + auth.getCurrentSession().userId();
        return http.requestAsync("PATCH", path, auth.getAccessToken(), patch.toString(), Map.of("Prefer", "return=minimal"))
                .thenAccept(r -> {});
    }

    public static PlayerProfile fromJson(JsonObject obj) {
        String id = getStr(obj, "id");
        String username = getStr(obj, "username");
        String mcUser = getStr(obj, "minecraft_username");
        String mcUuid = getStr(obj, "minecraft_uuid");
        String bio = getStr(obj, "bio");
        String statusText = getStr(obj, "status_text");
        String lastSeen = getStr(obj, "last_seen_at");

        boolean isOnline = false;
        if (!lastSeen.isBlank()) {
            try { isOnline = Instant.now().minusSeconds(75).isBefore(Instant.parse(lastSeen)); } catch (Exception ignored) {}
        }
        return new PlayerProfile(id, username, mcUser, mcUuid, bio, statusText, isOnline, lastSeen);
    }

    private static String getStr(JsonObject obj, String key) {
        if (!obj.has(key) || obj.get(key).isJsonNull()) return "";
        JsonElement el = obj.get(key);
        return el.isJsonPrimitive() ? el.getAsString() : "";
    }
}
