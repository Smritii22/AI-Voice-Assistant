package com.example.voiceassistant.provider.stt;

import java.time.Duration;
import java.util.Locale;

/** Fake recogniser used when no API key is set. The microphone still records; the audio goes nowhere. */
public class MockSpeechToTextService implements SpeechToTextService {

    private final Duration latency;

    public MockSpeechToTextService(Duration latency) {
        this.latency = latency;
    }

    @Override
    public String transcribe(byte[] wavAudio, Locale locale) throws InterruptedException {
        if (!latency.isZero()) {
            Thread.sleep(latency.toMillis());
        }
        return "This is a mock voice transcript.";
    }
}
