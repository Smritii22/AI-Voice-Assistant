package com.example.voiceassistant.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * One chat message. Immutable: to "change" a message, create a copy with {@link #withStatus}.
 */
public record Message(
        String id,
        String conversationId,
        Role role,
        String content,
        Instant createdAt,
        MessageStatus status) {

    public Message {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(conversationId, "conversationId");
        Objects.requireNonNull(role, "role");
        Objects.requireNonNull(content, "content");
        Objects.requireNonNull(createdAt, "createdAt");
        Objects.requireNonNull(status, "status");
    }

    public static Message user(String conversationId, String content) {
        return create(conversationId, Role.USER, content);
    }

    public static Message assistant(String conversationId, String content) {
        return create(conversationId, Role.ASSISTANT, content);
    }

    public Message withStatus(MessageStatus newStatus) {
        return new Message(id, conversationId, role, content, createdAt, newStatus);
    }

    private static Message create(String conversationId, Role role, String content) {
        return new Message(
                UUID.randomUUID().toString(),
                conversationId,
                role,
                content,
                Instant.now(),
                MessageStatus.COMPLETE);
    }
}
