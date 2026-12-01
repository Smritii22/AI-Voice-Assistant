package com.example.voiceassistant.domain;

/** Lifecycle of a stored message. Only COMPLETE messages are sent to the AI as context. */
public enum MessageStatus {
    PENDING,
    COMPLETE,
    FAILED,
    CANCELLED
}
