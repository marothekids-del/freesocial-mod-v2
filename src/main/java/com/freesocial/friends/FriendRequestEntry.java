package com.freesocial.friends;

public record FriendRequestEntry(
        String requestId, String senderId, String receiverId,
        String otherUsername, String otherMinecraftUsername, String status, boolean incoming) {}
