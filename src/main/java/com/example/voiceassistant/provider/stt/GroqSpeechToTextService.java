package com.example.voiceassistant.provider.stt;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Speech recognition through Groq's hosted Whisper models (OpenAI-compatible endpoint).
 * Uploads the recording and asks for a plain-text answer.
 *
 * <p>Privacy: the audio leaves the computer. The key goes only in the Authorization header,
 * and error messages never contain the key, the audio or the provider's raw response.
 */
public class GroqSpeechToTextService implements SpeechToTextService {

    public static final URI DEFAULT_ENDPOINT = URI.create("https://api.groq.com/openai/v1/audio/transcriptions");
    public static final String DEFAULT_MODEL = "whisper-large-v3-turbo";

    private static final System.Logger LOG = System.getLogger(GroqSpeechToTextService.class.getName());

    private final String apiKey;
    private final String model;
    private final URI endpoint;
    private final Duration requestTimeout;
    private final HttpClient httpClient;

    public GroqSpeechToTextService(String apiKey, String model) {
        this(apiKey, model, DEFAULT_ENDPOINT, Duration.ofSeconds(25));
    }

    public GroqSpeechToTextService(String apiKey, String model, URI endpoint, Duration requestTimeout) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalArgumentException("API key is missing.");
        }
        this.apiKey = apiKey;
        this.model = model;
        this.endpoint = endpoint;
        this.requestTimeout = requestTimeout;
        this.httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    }

    @Override
    public String transcribe(byte[] wavAudio, Locale locale) throws InterruptedException {
        String boundary = "----VoiceAssistant" + UUID.randomUUID();
        byte[] body = MultipartBody.build(boundary, formFields(model, locale), "file", "recording.wav", "audio/wav", wavAudio);

        HttpRequest request = HttpRequest.newBuilder(endpoint)
                .timeout(requestTimeout)
                .header("Authorization", "Bearer " + apiKey)
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .POST(HttpRequest.BodyPublishers.ofByteArray(body))
                .build();

        HttpResponse<String> response;
        try {
            response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (HttpTimeoutException e) {
            throw new SpeechToTextException("Groq took too long to transcribe. Please try again.", e);
        } catch (IOException e) {
            throw new SpeechToTextException("Could not reach Groq. Check your internet connection.", e);
        }

        int status = response.statusCode();
        if (status != 200) {
            LOG.log(System.Logger.Level.WARNING, "Groq speech-to-text returned HTTP " + status);
            throw mapError(status);
        }
        return response.body().strip();
    }

    static Map<String, String> formFields(String model, Locale locale) {
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("model", model);
        fields.put("response_format", "text");
        fields.put("temperature", "0");
        if (locale != null && !locale.getLanguage().isEmpty()) {
            fields.put("language", locale.getLanguage());
        }
        return fields;
    }

    static SpeechToTextException mapError(int status) {
        return switch (status) {
            case 401, 403 -> new SpeechToTextException("Groq rejected the API key. Check GROQ_API_KEY.");
            case 413 -> new SpeechToTextException("That recording is too large to upload. Record something shorter.");
            case 429 -> new SpeechToTextException("Groq's free voice limit was reached. Wait a minute, then retry.");
            case 400, 404 -> new SpeechToTextException(
                    "Groq rejected the recording or the speech model name (it may be retired). "
                            + "Check GROQ_STT_MODEL in .env.");
            default -> status >= 500
                    ? new SpeechToTextException("Groq is having problems right now. Please retry.")
                    : new SpeechToTextException("Groq returned an unexpected error (HTTP " + status + ").");
        };
    }
}
