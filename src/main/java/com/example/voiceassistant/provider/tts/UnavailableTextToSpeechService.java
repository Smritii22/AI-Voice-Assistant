package com.example.voiceassistant.provider.tts;

/** Used on systems without a supported voice, so the rest of the app keeps working. */
public class UnavailableTextToSpeechService implements TextToSpeechService {

    @Override
    public void speak(String text, VoiceOptions options) {
        throw new TextToSpeechException("Spoken answers need the built-in Windows voices, which are not available here.");
    }
}
