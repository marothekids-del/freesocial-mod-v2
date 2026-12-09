package com.freesocial.auth;

import com.freesocial.FreeSocialClient;
import com.google.gson.Gson;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

public final class SessionStorage {
    private static final Gson GSON = new Gson();
    private static final Path SESSION_PATH = FabricLoader.getInstance().getConfigDir().resolve("freesocial_session.json");

    public void save(AuthSession session) {
        try {
            Files.createDirectories(SESSION_PATH.getParent());
            Files.writeString(SESSION_PATH, GSON.toJson(session), StandardCharsets.UTF_8);
        } catch (Exception e) {
            FreeSocialClient.LOGGER.error("Failed to persist session", e);
        }
    }

    public Optional<AuthSession> load() {
        if (!Files.exists(SESSION_PATH)) return Optional.empty();
        try {
            String raw = Files.readString(SESSION_PATH, StandardCharsets.UTF_8);
            AuthSession session = GSON.fromJson(raw, AuthSession.class);
            if (session == null || session.accessToken() == null || session.userId() == null) return Optional.empty();
            return Optional.of(session);
        } catch (Exception e) {
            clear();
            return Optional.empty();
        }
    }

    public void clear() {
        try { Files.deleteIfExists(SESSION_PATH); } catch (Exception ignored) {}
    }
}
