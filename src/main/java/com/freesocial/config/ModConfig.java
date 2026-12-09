package com.freesocial.config;

import com.freesocial.FreeSocialClient;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public final class ModConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path CONFIG_PATH = FabricLoader.getInstance().getConfigDir().resolve("freesocial.json");

    private String supabaseUrl = "";
    private String supabaseAnonKey = "";
    private boolean showOnlineStatus = true;
    private boolean allowFriendRequests = true;
    private boolean enableSoundNotifications = true;

    public static ModConfig load() {
        if (Files.exists(CONFIG_PATH)) {
            try {
                String json = Files.readString(CONFIG_PATH, StandardCharsets.UTF_8);
                ModConfig loaded = GSON.fromJson(json, ModConfig.class);
                if (loaded != null) return loaded;
            } catch (Exception e) {
                FreeSocialClient.LOGGER.error("Failed to read freesocial.json", e);
            }
        }
        ModConfig defaults = new ModConfig();
        defaults.save();
        return defaults;
    }

    public void save() {
        try {
            Files.createDirectories(CONFIG_PATH.getParent());
            Files.writeString(CONFIG_PATH, GSON.toJson(this), StandardCharsets.UTF_8);
        } catch (IOException e) {
            FreeSocialClient.LOGGER.error("Failed to save freesocial.json", e);
        }
    }

    public boolean isConfigured() {
        return supabaseUrl != null && !supabaseUrl.isBlank() && supabaseAnonKey != null && !supabaseAnonKey.isBlank();
    }

    public String getSupabaseUrl() { return supabaseUrl == null ? "" : supabaseUrl.trim(); }
    public String getSupabaseAnonKey() { return supabaseAnonKey == null ? "" : supabaseAnonKey.trim(); }
    public boolean isShowOnlineStatus() { return showOnlineStatus; }
    public boolean isAllowFriendRequests() { return allowFriendRequests; }
    public boolean isEnableSoundNotifications() { return enableSoundNotifications; }

    public void setSupabaseCredentials(String url, String anonKey) {
        this.supabaseUrl = url == null ? "" : url.trim();
        this.supabaseAnonKey = anonKey == null ? "" : anonKey.trim();
        save();
    }
}
