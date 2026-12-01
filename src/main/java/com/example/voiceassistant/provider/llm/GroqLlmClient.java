package com.example.voiceassistant.provider.llm;

import com.example.voiceassistant.domain.Message;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.List;
import java.util.Locale;

/**
 * Talks to Groq's OpenAI-compatible chat endpoint. Works with any provider that
 * uses the same format (OpenAI, OpenRouter, ...) by changing the endpoint and model.
 *
 * <p>Safety rules: the API key is only ever placed in the Authorization header, and
 * error messages shown to the user never contain the key, the prompt or the raw response.
 */
public class GroqLlmClient implements LlmClient {

    public static final URI DEFAULT_ENDPOINT = URI.create("https://api.groq.com/openai/v1/chat/completions");
    public static final String DEFAULT_MODEL = "openai/gpt-oss-120b";

    private static final System.Logger LOG = System.getLogger(GroqLlmClient.class.getName());
    private static final String SYSTEM_PROMPT =
            "You are a helpful voice assistant. Answer clearly and concisely in plain text, "
                    + "without markdown formatting.";

    private final String apiKey;
    private final String model;
    private final URI endpoint;
    private final Duration requestTimeout;
    private final HttpClient httpClient;

    public GroqLlmClient(String apiKey, String model) {
        this(apiKey, model, DEFAULT_ENDPOINT, Duration.ofSeconds(25));
    }

    public GroqLlmClient(String apiKey, String model, URI endpoint, Duration requestTimeout) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalArgumentException("API key is missing.");
        }
        this.apiKey = apiKey;
        this.model = model;
        this.endpoint = endpoint;
        this.requestTimeout = requestTimeout;
        this.httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    }

    public String model() {
        return model;
    }

    @Override
    public String generate(List<Message> context) throws InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(endpoint)
                .timeout(requestTimeout)
                .header("Authorization", "Bearer " + apiKey)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(buildRequestBody(context)))
                .build();

        HttpResponse<String> response;
        try {
            response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (HttpTimeoutException e) {
            throw new LlmException("Groq did not answer in time. Please retry.", e);
        } catch (IOException e) {
            throw new LlmException("Could not reach Groq. Check your internet connection.", e);
        }

        int status = response.statusCode();
        if (status != 200) {
            LOG.log(System.Logger.Level.WARNING, "Groq returned HTTP " + status);
            throw mapError(status);
        }
        return parseAnswer(response.body());
    }

    String buildRequestBody(List<Message> context) {
        JsonArray messages = new JsonArray();
        messages.add(chatMessage("system", SYSTEM_PROMPT));
        for (Message message : context) {
            messages.add(chatMessage(message.role().name().toLowerCase(Locale.ROOT), message.content()));
        }

        JsonObject body = new JsonObject();
        body.addProperty("model", model);
        body.add("messages", messages);
        body.addProperty("temperature", 0.7);
        body.addProperty("max_tokens", 2048);
        return body.toString();
    }

    static String parseAnswer(String responseBody) {
        try {
            JsonArray choices = JsonParser.parseString(responseBody).getAsJsonObject().getAsJsonArray("choices");
            String content = choices.get(0)
                    .getAsJsonObject()
                    .getAsJsonObject("message")
                    .get("content")
                    .getAsString();
            if (content.isBlank()) {
                throw new LlmException("The AI returned an empty answer.");
            }
            return content.strip();
        } catch (LlmException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new LlmException("The AI sent a reply this app could not read.", e);
        }
    }

    static LlmException mapError(int status) {
        return switch (status) {
            case 401, 403 -> new LlmException("Groq rejected the API key. Check GROQ_API_KEY.");
            case 429 -> new LlmException("Groq free-tier rate limit reached. Wait a minute, then retry.");
            case 400, 404 -> new LlmException(
                    "Groq does not accept this model name (it may be retired). Set GROQ_MODEL in .env to a current model.");
            default -> status >= 500
                    ? new LlmException("Groq is having problems right now. Please retry.")
                    : new LlmException("Groq returned an unexpected error (HTTP " + status + ").");
        };
    }

    private static JsonObject chatMessage(String role, String content) {
        JsonObject message = new JsonObject();
        message.addProperty("role", role);
        message.addProperty("content", content);
        return message;
    }
}
