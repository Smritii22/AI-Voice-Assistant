package com.example.voiceassistant.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** A chat thread. Messages are stored separately and looked up by conversation id. */
public record Conversation(String id, String title, Instant createdAt, Instant updatedAt) {

    public Conversation {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(title, "title");
        Objects.requireNonNull(createdAt, "createdAt");
        Objects.requireNonNull(updatedAt, "updatedAt");
    }

    public static Conversation create(String title) {
        Instant now = Instant.now();
        return new Conversation(UUID.randomUUID().toString(), title, now, now);
    }

    public Conversation withTitle(String newTitle) {
        return new Conversation(id, newTitle, createdAt, Instant.now());
    }

    public Conversation touch() {
        return new Conversation(id, title, createdAt, Instant.now());
    }
}
