package com.example.voiceassistant.provider.tts;

/**
 * Reads text aloud. Windows' built-in voices today; a hosted or neural voice can replace it
 * later without touching the UI. Implementations block until the speech ends, so callers run
 * them on a background thread and stop playback by interrupting that thread.
 */
public interface TextToSpeechService {

    /**
     * Speaks the text and returns when it has finished.
     *
     * @throws TextToSpeechException if speech is unavailable or fails
     * @throws InterruptedException  if playback is stopped; implementations must silence the voice first
     */
    void speak(String text, VoiceOptions options) throws InterruptedException;
}
