package com.example.voiceassistant.service;

import java.time.Duration;

/**
 * Per-request settings.
 *
 * @param timeout            how long to wait for the AI before giving up
 * @param maxContextMessages how many recent messages are sent to the AI (keeps requests bounded)
 */
public record ChatOptions(Duration timeout, int maxContextMessages) {

    public ChatOptions {
        if (timeout == null || timeout.isZero() || timeout.isNegative()) {
            throw new IllegalArgumentException("timeout must be positive");
        }
        if (maxContextMessages < 1) {
            throw new IllegalArgumentException("maxContextMessages must be at least 1");
        }
    }

    public static ChatOptions defaults() {
        return new ChatOptions(Duration.ofSeconds(30), 20);
    }
}
