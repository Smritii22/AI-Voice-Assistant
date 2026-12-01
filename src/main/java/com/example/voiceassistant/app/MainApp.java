package com.example.voiceassistant.app;

import com.example.voiceassistant.audio.AudioRecorder;
import com.example.voiceassistant.audio.JavaSoundRecorder;
import com.example.voiceassistant.config.AppConfig;
import com.example.voiceassistant.domain.Conversation;
import com.example.voiceassistant.persistence.ConversationRepository;
import com.example.voiceassistant.persistence.InMemoryConversationRepository;
import com.example.voiceassistant.provider.llm.GroqLlmClient;
import com.example.voiceassistant.provider.llm.LlmClient;
import com.example.voiceassistant.provider.llm.MockLlmClient;
import com.example.voiceassistant.provider.stt.GroqSpeechToTextService;
import com.example.voiceassistant.provider.stt.MockSpeechToTextService;
import com.example.voiceassistant.provider.stt.SpeechToTextService;
import com.example.voiceassistant.provider.tts.TextToSpeechService;
import com.example.voiceassistant.provider.tts.UnavailableTextToSpeechService;
import com.example.voiceassistant.provider.tts.VoiceOptions;
import com.example.voiceassistant.provider.tts.WindowsSpeechService;
import com.example.voiceassistant.service.ChatService;
import com.example.voiceassistant.service.SpeechOutputService;
import com.example.voiceassistant.service.VoiceInputService;
import com.example.voiceassistant.ui.ChatView;
import com.example.voiceassistant.ui.ChatViewModel;
import java.net.URL;
import java.time.Duration;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.stage.Stage;

/**
 * Composition root: the one place where concrete classes are chosen and wired together.
 * Only this class knows which AI and which speech recogniser are in use.
 */
public class MainApp extends Application {

    private static final int MAX_RECORDING_SECONDS = 60;

    private ChatService chatService;
    private ChatViewModel viewModel;

    @Override
    public void start(Stage stage) {
        ConversationRepository repository = new InMemoryConversationRepository();

        // Real AI and real speech recognition when a key is configured, otherwise mocks.
        AppConfig config = AppConfig.load();
        Optional<String> apiKey = config.get("GROQ_API_KEY");
        Locale speechLocale = config.get("STT_LANGUAGE").map(Locale::forLanguageTag).orElse(null);

        LlmClient llmClient;
        SpeechToTextService speechToText;
        String providerLabel;
        String setupHint;
        String voiceNotice;
        if (apiKey.isPresent()) {
            String model = config.get("GROQ_MODEL", GroqLlmClient.DEFAULT_MODEL);
            String sttModel = config.get("GROQ_STT_MODEL", GroqSpeechToTextService.DEFAULT_MODEL);
            llmClient = new GroqLlmClient(apiKey.get(), model);
            speechToText = new GroqSpeechToTextService(apiKey.get(), sttModel);
            providerLabel = "Groq · " + model;
            setupHint = null;
            voiceNotice = "The microphone is only on while you press it. Recordings are sent to Groq to be transcribed.";
        } else {
            llmClient = new MockLlmClient(Duration.ofMillis(800));
            speechToText = new MockSpeechToTextService(Duration.ofMillis(600));
            providerLabel = "Mock AI";
            setupHint = "No GROQ_API_KEY found. " + config.describeEnvFile()
                    + " Replies and voice transcripts are placeholders until a key is set.";
            voiceNotice = "The microphone is only on while you press it. Nothing leaves this computer in mock mode.";
        }

        ExecutorService executor = Executors.newCachedThreadPool(runnable -> {
            Thread thread = new Thread(runnable, "chat-worker");
            thread.setDaemon(true);
            return thread;
        });
        chatService = new ChatService(repository, llmClient, executor);

        AudioRecorder recorder = new JavaSoundRecorder(MAX_RECORDING_SECONDS);
        VoiceInputService voiceInput = new VoiceInputService(recorder, speechToText, executor, speechLocale);

        // Spoken answers use the voices built into Windows: no key, works offline.
        TextToSpeechService textToSpeech =
                WindowsSpeechService.isSupported() ? new WindowsSpeechService() : new UnavailableTextToSpeechService();
        VoiceOptions voiceOptions =
                VoiceOptions.fromSettings(config.get("TTS_VOICE").orElse(null), config.get("TTS_RATE").orElse(null));
        SpeechOutputService speechOutput = new SpeechOutputService(textToSpeech, executor, voiceOptions);

        Conversation conversation = repository.createConversation("New conversation");
        viewModel = new ChatViewModel(chatService, voiceInput, speechOutput, conversation.id(), Platform::runLater);

        Scene scene = new Scene(new ChatView(viewModel, providerLabel, setupHint, voiceNotice), 980, 740);
        URL stylesheet = getClass().getResource("/css/app.css");
        if (stylesheet != null) {
            scene.getStylesheets().add(stylesheet.toExternalForm());
        }

        stage.setTitle("Voice AI Assistant");
        stage.setMinWidth(520);
        stage.setMinHeight(560);
        stage.setScene(scene);
        stage.show();
    }

    @Override
    public void stop() {
        if (viewModel != null) {
            viewModel.dispose(); // never leave the microphone or the voice running
        }
        if (chatService != null) {
            chatService.shutdown();
        }
    }
}
