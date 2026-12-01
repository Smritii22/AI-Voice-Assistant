package com.example.voiceassistant.service;

import com.example.voiceassistant.provider.tts.TextToSpeechException;
import com.example.voiceassistant.provider.tts.TextToSpeechService;
import com.example.voiceassistant.provider.tts.VoiceOptions;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/**
 * Reads answers aloud in the background. It knows nothing about JavaFX. Cancelling the returned
 * future is how playback is stopped: the voice is interrupted and goes silent.
 */
public class SpeechOutputService {

    /** Longest text read in one go, so a huge answer cannot talk for minutes. */
    static final int MAX_SPOKEN_CHARS = 4_000;

    private static final long SAFETY_TIMEOUT_MINUTES = 10;

    private final TextToSpeechService textToSpeech;
    private final ExecutorService executor;
    private final VoiceOptions options;

    public SpeechOutputService(TextToSpeechService textToSpeech, ExecutorService executor, VoiceOptions options) {
        this.textToSpeech = textToSpeech;
        this.executor = executor;
        this.options = options;
    }

    /**
     * Starts reading the text aloud.
     *
     * @return completes when speech ends, fails with a user-safe exception, or is cancelled when stopped
     * @throws TextToSpeechException if there is nothing readable in the text
     */
    public CompletableFuture<Void> speak(String text) {
        String prepared = SpeechText.forSpeech(text, MAX_SPOKEN_CHARS);
        if (prepared.isBlank()) {
            throw new TextToSpeechException("There is nothing to read aloud.");
        }

        CompletableFuture<Void> result = new CompletableFuture<>();
        Future<?> task = executor.submit(() -> {
            try {
                textToSpeech.speak(prepared, options);
                result.complete(null);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                result.cancel(false);
            } catch (Throwable t) {
                result.completeExceptionally(t);
            }
        });

        result.orTimeout(SAFETY_TIMEOUT_MINUTES, TimeUnit.MINUTES).whenComplete((ignored, error) -> {
            if (error != null) {
                task.cancel(true);
            }
        });
        return result;
    }
}
