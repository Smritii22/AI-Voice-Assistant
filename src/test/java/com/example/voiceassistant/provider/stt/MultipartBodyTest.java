package com.example.voiceassistant.provider.stt;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class MultipartBodyTest {

    @Test
    void buildsFieldsThenFileThenClosingBoundary() {
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("model", "whisper-x");
        fields.put("response_format", "text");

        byte[] body = MultipartBody.build("BOUND", fields, "file", "recording.wav", "audio/wav", "ABC".getBytes(StandardCharsets.UTF_8));
        String text = new String(body, StandardCharsets.UTF_8);

        assertTrue(text.startsWith("--BOUND\r\nContent-Disposition: form-data; name=\"model\"\r\n\r\nwhisper-x\r\n"));
        assertTrue(text.contains("name=\"response_format\"\r\n\r\ntext\r\n"));
        assertTrue(text.contains(
                "name=\"file\"; filename=\"recording.wav\"\r\nContent-Type: audio/wav\r\n\r\nABC\r\n--BOUND--\r\n"));
        assertTrue(text.endsWith("--BOUND--\r\n"));
    }
}
