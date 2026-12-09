package com.freesocial.messaging;

public record DirectMessage(String id, String senderId, String receiverId, String content, String createdAt, boolean read) {}
