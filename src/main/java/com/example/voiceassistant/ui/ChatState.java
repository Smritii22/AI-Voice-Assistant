package com.example.voiceassistant.ui;

/** What the chat screen is doing right now. */
public enum ChatState {
    IDLE,
    LISTENING,
    TRANSCRIBING,
    GENERATING,
    SPEAKING,
    FAILED,
    CANCELLED
}
