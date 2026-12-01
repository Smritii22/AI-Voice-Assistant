package com.example.voiceassistant.service;

import com.example.voiceassistant.audio.AudioException;
import com.example.voiceassistant.audio.AudioRecorder;
import com.example.voiceassistant.audio.RecordedAudio;
import com.example.voiceassistant.provider.stt.SpeechToTextException;
import com.example.voiceassistant.provider.stt.SpeechToTextService;
import java.time.Duration;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/**
 * Push-to-talk: start listening, then stop to get an editable transcript. It knows
 * nothing about JavaFX and never sends the transcript anywhere; the user reviews it first.
 */
public class VoiceInputService {

    /** Recordings shorter than this are treated as an accidental click. */
    static final double MIN_SECONDS = 0.4;

    /** If the loudest sample is below this, the microphone captured effectively nothing. */
    static final int MIN_PEAK = 100;

    private final AudioRecorder recorder;
    private final SpeechToTextService speechToText;
    private final ExecutorService executor;
    private final Locale locale;

    /** @param locale language hint for recognition, or null to auto-detect */
    public VoiceInputService(
            AudioRecorder recorder, SpeechToTextService speechToText, ExecutorService executor, Locale locale) {
        this.recorder = recorder;
        this.speechToText = speechToText;
        this.executor = executor;
        this.locale = locale;
    }

    /**
     * Opens the microphone. Only called when the user presses the microphone button.
     *
     * @param onLimitReached called on a background thread when the maximum length is reached
     * @throws AudioException if there is no microphone or it cannot be opened
     */
    public VoiceSession startListening(Runnable onLimitReached) {
        return new VoiceSession(recorder.start(onLimitReached));
    }

    /** One push-to-talk recording. */
    public final class VoiceSession {

        private final AudioRecorder.Recording recording;

        private VoiceSession(AudioRecorder.Recording recording) {
            this.recording = recording;
        }

        /**
         * Stops recording and transcribes in the background. The future completes with the
         * transcript, fails with a user-safe exception, or is cancelled if the caller cancels it.
         */
        public CompletableFuture<String> stopAndTranscribe(Duration timeout) {
            CompletableFuture<String> result = new CompletableFuture<>();
            Future<?> task = executor.submit(() -> transcribe(result));

            result.orTimeout(timeout.toMillis(), TimeUnit.MILLISECONDS).whenComplete((text, error) -> {
                if (error != null) {
                    task.cancel(true);
                }
            });
            return result;
        }

        /** Stops the microphone and discards the audio. */
        public void cancel() {
            recording.cancel();
        }

        private void transcribe(CompletableFuture<String> result) {
            try {
                RecordedAudio audio = recording.stop();
                validate(audio);
                String text = speechToText.transcribe(audio.wav(), locale);
                if (text == null || text.isBlank()) {
                    throw new SpeechToTextException("No speech was recognised. Try again, closer to the microphone.");
                }
                result.complete(text.strip());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                result.cancel(false);
            } catch (Throwable t) {
                result.completeExceptionally(t);
            }
        }

        private void validate(RecordedAudio audio) {
            if (audio.seconds() < MIN_SECONDS) {
                throw new AudioException("That was too short. Press Speak, talk, then press Stop.");
            }
            if (audio.peak() < MIN_PEAK) {
                throw new AudioException(
                        "No sound was detected. Check your microphone, and that Windows allows desktop apps "
                                + "to use it (Settings > Privacy & security > Microphone).");
            }
        }
    }
}
