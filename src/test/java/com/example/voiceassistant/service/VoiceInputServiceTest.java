package com.example.voiceassistant.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.voiceassistant.audio.AudioException;
import com.example.voiceassistant.audio.AudioRecorder;
import com.example.voiceassistant.audio.RecordedAudio;
import com.example.voiceassistant.provider.stt.SpeechToTextException;
import com.example.voiceassistant.provider.stt.SpeechToTextService;
import java.time.Duration;
import java.util.Locale;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class VoiceInputServiceTest {

    private static final Duration TIMEOUT = Duration.ofSeconds(5);
    private static final RecordedAudio GOOD = new RecordedAudio(new byte[] {1, 2, 3}, 2.0, 5000);

    private final ExecutorService executor = Executors.newCachedThreadPool();

    @AfterEach
    void tearDown() {
        executor.shutdownNow();
    }

    private static AudioRecorder recorderReturning(RecordedAudio audio, AtomicBoolean cancelled) {
        return onLimit -> new AudioRecorder.Recording() {
            @Override
            public RecordedAudio stop() {
                return audio;
            }

            @Override
            public void cancel() {
                cancelled.set(true);
            }
        };
    }

    private VoiceInputService serviceWith(RecordedAudio audio, SpeechToTextService stt) {
        return new VoiceInputService(recorderReturning(audio, new AtomicBoolean()), stt, executor, Locale.ENGLISH);
    }

    @Test
    void successReturnsTrimmedTranscriptAndPassesLocale() throws Exception {
        AtomicReference<Locale> seenLocale = new AtomicReference<>();
        VoiceInputService service = serviceWith(GOOD, (wav, locale) -> {
            seenLocale.set(locale);
            return "  hello world  ";
        });

        String text = service.startListening(() -> {}).stopAndTranscribe(TIMEOUT).get(2, TimeUnit.SECONDS);

        assertEquals("hello world", text);
        assertEquals(Locale.ENGLISH, seenLocale.get());
    }

    @Test
    void tooShortRecordingIsRejectedWithoutCallingTheProvider() {
        AtomicBoolean providerCalled = new AtomicBoolean();
        VoiceInputService service = serviceWith(new RecordedAudio(new byte[10], 0.1, 5000), (wav, locale) -> {
            providerCalled.set(true);
            return "x";
        });

        ExecutionException error = assertThrows(
                ExecutionException.class,
                () -> service.startListening(() -> {}).stopAndTranscribe(TIMEOUT).get(2, TimeUnit.SECONDS));

        assertInstanceOf(AudioException.class, error.getCause());
        assertTrue(error.getCause().getMessage().contains("too short"));
        assertTrue(!providerCalled.get());
    }

    @Test
    void silentRecordingExplainsMicrophonePrivacySettings() {
        VoiceInputService service = serviceWith(new RecordedAudio(new byte[64_000], 2.0, 0), (wav, locale) -> "x");

        ExecutionException error = assertThrows(
                ExecutionException.class,
                () -> service.startListening(() -> {}).stopAndTranscribe(TIMEOUT).get(2, TimeUnit.SECONDS));

        assertInstanceOf(AudioException.class, error.getCause());
        assertTrue(error.getCause().getMessage().contains("Microphone"));
    }

    @Test
    void blankTranscriptBecomesAFriendlyError() {
        VoiceInputService service = serviceWith(GOOD, (wav, locale) -> "   ");

        ExecutionException error = assertThrows(
                ExecutionException.class,
                () -> service.startListening(() -> {}).stopAndTranscribe(TIMEOUT).get(2, TimeUnit.SECONDS));

        assertInstanceOf(SpeechToTextException.class, error.getCause());
    }

    @Test
    void providerFailureIsPassedOn() {
        VoiceInputService service = serviceWith(GOOD, (wav, locale) -> {
            throw new SpeechToTextException("provider down");
        });

        ExecutionException error = assertThrows(
                ExecutionException.class,
                () -> service.startListening(() -> {}).stopAndTranscribe(TIMEOUT).get(2, TimeUnit.SECONDS));

        assertEquals("provider down", error.getCause().getMessage());
    }

    @Test
    void cancellingWhileTranscribingInterruptsTheProvider() throws Exception {
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch interrupted = new CountDownLatch(1);
        VoiceInputService service = serviceWith(GOOD, (wav, locale) -> {
            started.countDown();
            try {
                Thread.sleep(10_000);
            } catch (InterruptedException e) {
                interrupted.countDown();
                throw e;
            }
            return "never";
        });

        var transcription = service.startListening(() -> {}).stopAndTranscribe(TIMEOUT);
        assertTrue(started.await(2, TimeUnit.SECONDS));
        transcription.cancel(true);

        assertTrue(interrupted.await(2, TimeUnit.SECONDS));
        assertThrows(CancellationException.class, transcription::get);
    }

    @Test
    void slowProviderTimesOut() {
        VoiceInputService service = serviceWith(GOOD, (wav, locale) -> {
            Thread.sleep(10_000);
            return "never";
        });

        ExecutionException error = assertThrows(
                ExecutionException.class,
                () -> service.startListening(() -> {}).stopAndTranscribe(Duration.ofMillis(150)).get(3, TimeUnit.SECONDS));

        assertInstanceOf(TimeoutException.class, error.getCause());
    }

    @Test
    void cancelDiscardsTheRecording() {
        AtomicBoolean cancelled = new AtomicBoolean();
        VoiceInputService service =
                new VoiceInputService(recorderReturning(GOOD, cancelled), (wav, locale) -> "x", executor, null);

        service.startListening(() -> {}).cancel();

        assertTrue(cancelled.get());
    }
}
