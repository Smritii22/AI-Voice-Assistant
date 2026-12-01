package com.example.voiceassistant.provider.stt;

import java.util.Locale;

/**
 * Turns recorded speech into text. Hosted (Groq Whisper) today; a local or offline
 * adapter can replace it later without touching the UI. Implementations block,
 * so callers run them on a background thread.
 */
public interface SpeechToTextService {

    /**
     * @param wavAudio a complete WAV file
     * @param locale   language hint, or null to let the service detect it
     * @return the recognised text, possibly empty if nothing was understood
     * @throws SpeechToTextException    if the provider fails
     * @throws InterruptedException     if the calling thread is cancelled while waiting
     */
    String transcribe(byte[] wavAudio, Locale locale) throws InterruptedException;
}
