package com.example.voiceassistant.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class SpeechTextTest {

    @Test
    void plainTextPassesThroughUnchanged() {
        assertEquals("Hello there. How are you?", SpeechText.forSpeech("Hello there. How are you?", 1000));
    }

    @Test
    void markdownSymbolsAreRemoved() {
        String spoken = SpeechText.forSpeech("# Title\n**Bold** and *italic* and `code`.", 1000);

        assertEquals("Title. Bold and italic and code.", spoken);
    }

    @Test
    void listItemsGetPausesAndLosesBullets() {
        String spoken = SpeechText.forSpeech("Steps:\n- first thing\n- second thing\n1. numbered", 1000);

        assertEquals("Steps: first thing. second thing. 1. numbered.", spoken);
    }

    @Test
    void codeBlocksAreNotReadOut() {
        String spoken = SpeechText.forSpeech("Use this:\n```java\nSystem.out.println(1);\n```\nThat is all.", 1000);

        assertTrue(spoken.contains("code omitted"));
        assertFalse(spoken.contains("println"));
        assertTrue(spoken.endsWith("That is all."));
    }

    @Test
    void linksKeepTheirLabelAndBareUrlsBecomeTheWordLink() {
        assertEquals(
                "See the docs and also link.",
                SpeechText.forSpeech("See [the docs](https://example.com/a?b=1) and also https://example.com/x.", 1000));
    }

    @Test
    void identifiersKeepTheirUnderscoresAndLanguagesKeepTheirSharp() {
        assertEquals("Use snake_case in C# code.", SpeechText.forSpeech("Use snake_case in C# code.", 1000));
    }

    @Test
    void hindiTextSurvives() {
        assertEquals("\u0928\u092E\u0938\u094D\u0924\u0947 \u0926\u094B\u0938\u094D\u0924.", SpeechText.forSpeech("\u0928\u092E\u0938\u094D\u0924\u0947 \u0926\u094B\u0938\u094D\u0924", 1000));
    }

    @Test
    void longTextIsCutAtASentenceBoundary() {
        String text = "One two three. Four five six. Seven eight nine. Ten eleven twelve.";

        String spoken = SpeechText.forSpeech(text, 35);

        assertEquals("One two three. Four five six.", spoken);
    }

    @Test
    void emptyOrSymbolOnlyTextGivesNothingToSpeak() {
        assertEquals("", SpeechText.forSpeech(null, 100));
        assertEquals("", SpeechText.forSpeech("   \n  ", 100));
        assertEquals("", SpeechText.forSpeech("***", 100));
    }
}
