package com.example.voiceassistant.provider.tts;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class WindowsSpeechServiceTest {

    @Test
    void answerTextNeverAppearsInTheCommandLine() {
        List<String> command = WindowsSpeechService.command("powershell.exe");

        assertEquals("powershell.exe", command.get(0));
        assertEquals(WindowsSpeechService.SCRIPT, command.get(command.size() - 1));
        assertFalse(WindowsSpeechService.SCRIPT.contains("\""), "the script must not contain double quotes");
    }

    @Test
    void textTravelsAsBase64SoSymbolsAndHindiSurvive() {
        String text = "He said \"hi\"; $(Remove-Item x) \u0928\u092E\u0938\u094D\u0924\u0947";

        Map<String, String> variables = WindowsSpeechService.environment(text, new VoiceOptions("Microsoft Zira", -3));

        String decoded = new String(
                Base64.getDecoder().decode(variables.get(WindowsSpeechService.TEXT_VARIABLE)), StandardCharsets.UTF_8);
        assertEquals(text, decoded);
        assertEquals("-3", variables.get(WindowsSpeechService.RATE_VARIABLE));
        assertEquals("Microsoft Zira", variables.get(WindowsSpeechService.VOICE_VARIABLE));
    }

    @Test
    void voiceVariableIsOmittedWhenUsingTheDefaultVoice() {
        Map<String, String> variables = WindowsSpeechService.environment("hi", VoiceOptions.defaults());

        assertFalse(variables.containsKey(WindowsSpeechService.VOICE_VARIABLE));
    }

    @Test
    void voiceOptionsClampAndFallBackSafely() {
        assertEquals(10, VoiceOptions.fromSettings(null, "99").rate());
        assertEquals(-10, VoiceOptions.fromSettings(null, "-99").rate());
        assertEquals(0, VoiceOptions.fromSettings(null, "fast").rate());
        assertEquals(0, VoiceOptions.fromSettings(null, "").rate());
        assertEquals(null, VoiceOptions.fromSettings("  ", "2").voiceName());
        assertThrows(IllegalArgumentException.class, () -> new VoiceOptions(null, 11));
        assertTrue(VoiceOptions.fromSettings("Zira", "2").rate() == 2);
    }
}
