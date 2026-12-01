package com.example.voiceassistant.provider.llm;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.voiceassistant.domain.Message;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.List;
import org.junit.jupiter.api.Test;

class GroqLlmClientTest {

    @Test
    void requestBodyHasModelSystemPromptAndConversation() {
        GroqLlmClient client = new GroqLlmClient("test-key", "test-model");

        String json = client.buildRequestBody(List.of(
                Message.user("c1", "Hi \"there\""), Message.assistant("c1", "Hello!"), Message.user("c1", "Bye")));

        JsonObject body = JsonParser.parseString(json).getAsJsonObject();
        JsonArray messages = body.getAsJsonArray("messages");
        assertEquals("test-model", body.get("model").getAsString());
        assertEquals(4, messages.size());
        assertEquals("system", messages.get(0).getAsJsonObject().get("role").getAsString());
        assertEquals("user", messages.get(1).getAsJsonObject().get("role").getAsString());
        assertEquals("Hi \"there\"", messages.get(1).getAsJsonObject().get("content").getAsString());
        assertEquals("assistant", messages.get(2).getAsJsonObject().get("role").getAsString());
        assertFalse(json.contains("test-key"), "the API key must never be in the request body");
    }

    @Test
    void parsesAnswerFromTypicalResponse() {
        String response = "{\"id\":\"x\",\"choices\":[{\"index\":0,\"message\":"
                + "{\"role\":\"assistant\",\"content\":\"  Hello there!  \"},\"finish_reason\":\"stop\"}]}";

        assertEquals("Hello there!", GroqLlmClient.parseAnswer(response));
    }

    @Test
    void unreadableOrEmptyResponsesBecomeSafeErrors() {
        assertThrows(LlmException.class, () -> GroqLlmClient.parseAnswer("not json"));
        assertThrows(LlmException.class, () -> GroqLlmClient.parseAnswer("{\"choices\":[]}"));
        assertThrows(LlmException.class, () -> GroqLlmClient.parseAnswer("{\"error\":\"x\"}"));
        assertThrows(
                LlmException.class,
                () -> GroqLlmClient.parseAnswer("{\"choices\":[{\"message\":{\"content\":\"   \"}}]}"));
    }

    @Test
    void httpStatusesMapToFriendlyMessages() {
        assertTrue(GroqLlmClient.mapError(401).getMessage().contains("API key"));
        assertTrue(GroqLlmClient.mapError(429).getMessage().contains("rate limit"));
        assertTrue(GroqLlmClient.mapError(404).getMessage().contains("model"));
        assertTrue(GroqLlmClient.mapError(503).getMessage().contains("problems"));
    }

    @Test
    void missingKeyIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new GroqLlmClient("  ", "m"));
    }
}
