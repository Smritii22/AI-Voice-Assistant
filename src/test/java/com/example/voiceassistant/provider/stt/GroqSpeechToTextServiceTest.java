package com.example.voiceassistant.provider.stt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.Test;

class GroqSpeechToTextServiceTest {

    @Test
    void formFieldsAskForPlainTextAndOnlyIncludeLanguageWhenGiven() {
        Map<String, String> withoutLanguage = GroqSpeechToTextService.formFields("m", null);
        assertEquals("m", withoutLanguage.get("model"));
        assertEquals("text", withoutLanguage.get("response_format"));
        assertFalse(withoutLanguage.containsKey("language"));

        Map<String, String> withLanguage = GroqSpeechToTextService.formFields("m", Locale.forLanguageTag("hi-IN"));
        assertEquals("hi", withLanguage.get("language"));
    }

    @Test
    void httpStatusesMapToFriendlyMessages() {
        assertTrue(GroqSpeechToTextService.mapError(401).getMessage().contains("API key"));
        assertTrue(GroqSpeechToTextService.mapError(413).getMessage().contains("too large"));
        assertTrue(GroqSpeechToTextService.mapError(429).getMessage().contains("limit"));
        assertTrue(GroqSpeechToTextService.mapError(404).getMessage().contains("GROQ_STT_MODEL"));
        assertTrue(GroqSpeechToTextService.mapError(500).getMessage().contains("problems"));
    }

    @Test
    void missingKeyIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new GroqSpeechToTextService(" ", "m"));
    }
}
