package com.example.voiceassistant.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AppConfigTest {

    @Test
    void parsesKeyValueLinesAndIgnoresCommentsAndBlanks() {
        Map<String, String> values = AppConfig.parse(List.of(
                "# comment", "", "GROQ_API_KEY = abc123 ", "GROQ_MODEL=\"some-model\"", "no-equals-sign", "=novalue"));

        assertEquals("abc123", values.get("GROQ_API_KEY"));
        assertEquals("some-model", values.get("GROQ_MODEL"));
        assertEquals(2, values.size());
    }

    @Test
    void environmentVariableWinsOverFile() {
        AppConfig config = new AppConfig(Map.of("KEY", "from-file"), name -> "from-env");
        assertEquals("from-env", config.get("KEY").orElseThrow());
    }

    @Test
    void fallsBackToFileAndThenToDefault() {
        AppConfig config = new AppConfig(Map.of("KEY", "from-file"), name -> null);
        assertEquals("from-file", config.get("KEY").orElseThrow());
        assertTrue(config.get("MISSING").isEmpty());
        assertEquals("fallback", config.get("MISSING", "fallback"));
    }

    @Test
    void readsUtf16FilesWrittenByWindowsPowerShell(@TempDir Path dir) throws IOException {
        Path file = dir.resolve(".env");
        byte[] text = "GROQ_API_KEY=abc\r\n".getBytes(StandardCharsets.UTF_16LE);
        byte[] withBom = new byte[text.length + 2];
        withBom[0] = (byte) 0xFF;
        withBom[1] = (byte) 0xFE;
        System.arraycopy(text, 0, withBom, 2, text.length);
        Files.write(file, withBom);

        Map<String, String> values = AppConfig.parse(AppConfig.readText(file).lines().toList());
        assertEquals("abc", values.get("GROQ_API_KEY"));
    }

    @Test
    void readsUtf8FileWithBom(@TempDir Path dir) throws IOException {
        Path file = dir.resolve(".env");
        Files.write(file, new byte[] {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF, 'A', '=', 'b'});

        assertEquals("b", AppConfig.parse(AppConfig.readText(file).lines().toList()).get("A"));
    }
}
