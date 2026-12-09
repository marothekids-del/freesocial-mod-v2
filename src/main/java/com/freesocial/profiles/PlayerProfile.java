package com.freesocial.profiles;

public record PlayerProfile(
        String id, String username, String minecraftUsername, String minecraftUuid,
        String bio, String statusText, boolean online, String lastSeenAt) {}
