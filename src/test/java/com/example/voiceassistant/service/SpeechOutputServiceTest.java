package com.example.voiceassistant.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.voiceassistant.provider.tts.TextToSpeechException;
import com.example.voiceassistant.provider.tts.VoiceOptions;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class SpeechOutputServiceTest {

    private final ExecutorService executor = Executors.newCachedThreadPool();
    private final VoiceOptions options = new VoiceOptions("Test Voice", 2);

    @AfterEach
    void tearDown() {
        executor.shutdownNow();
    }

    @Test
    void speaksCleanedTextWithTheConfiguredVoice() throws Exception {
        AtomicReference<String> spoken = new AtomicReference<>();
        AtomicReference<VoiceOptions> usedOptions = new AtomicReference<>();
        SpeechOutputService service = new SpeechOutputService(
                (text, voice) -> {
                    spoken.set(text);
                    usedOptions.set(voice);
                },
                executor,
                options);

        service.speak("**Hello** world").get(2, TimeUnit.SECONDS);

        assertEquals("Hello world.", spoken.get());
        assertEquals(options, usedOptions.get());
    }

    @Test
    void nothingReadableIsRejectedImmediately() {
        SpeechOutputService service = new SpeechOutputService((text, voice) -> {}, executor, options);

        assertThrows(TextToSpeechException.class, () -> service.speak("***"));
    }

    @Test
    void cancellingSilencesTheVoice() throws Exception {
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch silenced = new CountDownLatch(1);
        SpeechOutputService service = new SpeechOutputService(
                (text, voice) -> {
                    started.countDown();
                    try {
                        Thread.sleep(10_000);
                    } catch (InterruptedException e) {
                        silenced.countDown(); // a real adapter kills the speech process here
                        throw e;
                    }
                },
                executor,
                options);

        var speech = service.speak("a long answer");
        assertTrue(started.await(2, TimeUnit.SECONDS));
        speech.cancel(true);

        assertTrue(silenced.await(2, TimeUnit.SECONDS));
        assertThrows(CancellationException.class, speech::get);
    }

    @Test
    void failuresArePassedOn() {
        SpeechOutputService service = new SpeechOutputService(
                (text, voice) -> {
                    throw new TextToSpeechException("no voice installed");
                },
                executor,
                options);

        ExecutionException error =
                assertThrows(ExecutionException.class, () -> service.speak("hello").get(2, TimeUnit.SECONDS));

        assertInstanceOf(TextToSpeechException.class, error.getCause());
    }
}
