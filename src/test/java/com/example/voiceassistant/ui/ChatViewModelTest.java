package com.example.voiceassistant.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.voiceassistant.audio.AudioException;
import com.example.voiceassistant.audio.AudioRecorder;
import com.example.voiceassistant.audio.RecordedAudio;
import com.example.voiceassistant.domain.Message;
import com.example.voiceassistant.persistence.InMemoryConversationRepository;
import com.example.voiceassistant.provider.llm.MockLlmClient;
import com.example.voiceassistant.provider.stt.SpeechToTextService;
import com.example.voiceassistant.provider.tts.TextToSpeechException;
import com.example.voiceassistant.provider.tts.TextToSpeechService;
import com.example.voiceassistant.provider.tts.VoiceOptions;
import com.example.voiceassistant.service.ChatService;
import com.example.voiceassistant.service.SpeechOutputService;
import com.example.voiceassistant.service.VoiceInputService;
import java.time.Duration;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Exercises the screen logic without showing a window: UI-thread hand-offs are pumped by the test. */
class ChatViewModelTest {

    private static final RecordedAudio GOOD = new RecordedAudio(new byte[] {1, 2, 3}, 2.0, 5000);

    private final BlockingQueue<Runnable> uiQueue = new LinkedBlockingQueue<>();
    private final ExecutorService executor = Executors.newCachedThreadPool();
    private final AtomicBoolean recordingCancelled = new AtomicBoolean();
    private ChatViewModel viewModel;
    private String conversationId;

    private RecordedAudio recorded = GOOD;
    private AudioException startFailure;
    private SpeechToTextService stt = (wav, locale) -> "spoken text";
    private TextToSpeechService tts = (text, voice) -> {};
    private final AtomicReference<String> lastSpoken = new AtomicReference<>();

    @BeforeEach
    void setUp() {
        InMemoryConversationRepository repository = new InMemoryConversationRepository();
        conversationId = repository.createConversation("t").id();
        ChatService chat = new ChatService(repository, new MockLlmClient(Duration.ZERO), executor);

        AudioRecorder recorder = onLimit -> {
            if (startFailure != null) {
                throw startFailure;
            }
            return new AudioRecorder.Recording() {
                @Override
                public RecordedAudio stop() {
                    return recorded;
                }

                @Override
                public void cancel() {
                    recordingCancelled.set(true);
                }
            };
        };
        // The service reads the fields above lazily, so tests can change them before pressing the mic.
        VoiceInputService voice = new VoiceInputService(recorder, (wav, locale) -> stt.transcribe(wav, locale), executor, null);
        SpeechOutputService speech = new SpeechOutputService(
                (text, options) -> {
                    lastSpoken.set(text);
                    tts.speak(text, options);
                },
                executor,
                VoiceOptions.defaults());
        viewModel = new ChatViewModel(chat, voice, speech, conversationId, uiQueue::add);
    }

    @AfterEach
    void tearDown() {
        executor.shutdownNow();
    }

    /** Runs queued UI tasks until the condition holds (or fails after 3 seconds). */
    private void pumpUntil(BooleanSupplier condition) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
        while (!condition.getAsBoolean()) {
            Runnable task = uiQueue.poll(50, TimeUnit.MILLISECONDS);
            if (task != null) {
                task.run();
            }
            if (System.nanoTime() > deadline) {
                throw new AssertionError("condition not reached; state=" + viewModel.stateProperty().get()
                        + " status=" + viewModel.statusTextProperty().get());
            }
        }
    }

    @Test
    void typedMessageGetsAnAnswer() throws Exception {
        assertTrue(viewModel.send("hello"));
        assertEquals(ChatState.GENERATING, viewModel.stateProperty().get());

        pumpUntil(() -> viewModel.stateProperty().get() == ChatState.IDLE);

        assertEquals(2, viewModel.messages().size());
    }

    @Test
    void spokenTranscriptLandsInTheEditableDraftAndIsNotSentAutomatically() throws Exception {
        viewModel.toggleMic();
        assertEquals(ChatState.LISTENING, viewModel.stateProperty().get());
        viewModel.toggleMic();
        assertEquals(ChatState.TRANSCRIBING, viewModel.stateProperty().get());

        pumpUntil(() -> viewModel.stateProperty().get() == ChatState.IDLE);

        assertEquals("spoken text", viewModel.draftProperty().get());
        assertEquals(0, viewModel.messages().size());

        viewModel.draftProperty().set("corrected text");
        assertTrue(viewModel.sendDraft());
        assertEquals("", viewModel.draftProperty().get());
        assertEquals("corrected text", viewModel.messages().get(0).content());
    }

    @Test
    void transcriptIsAppendedToWhatWasAlreadyTyped() throws Exception {
        viewModel.draftProperty().set("hi,");
        viewModel.toggleMic();
        viewModel.toggleMic();

        pumpUntil(() -> viewModel.stateProperty().get() == ChatState.IDLE);

        assertEquals("hi, spoken text", viewModel.draftProperty().get());
    }

    @Test
    void cancelWhileListeningDiscardsTheRecording() {
        viewModel.toggleMic();
        viewModel.cancel();

        assertTrue(recordingCancelled.get());
        assertEquals(ChatState.CANCELLED, viewModel.stateProperty().get());
        assertEquals("", viewModel.draftProperty().get());
        assertFalse(viewModel.retryAvailableProperty().get());
    }

    @Test
    void cannotSendOrStartAnotherRecordingWhileListening() {
        viewModel.toggleMic();

        assertFalse(viewModel.send("hello"));
        assertTrue(viewModel.isBusy());
    }

    @Test
    void silentMicrophoneShowsAHelpfulMessage() throws Exception {
        recorded = new RecordedAudio(new byte[64_000], 2.0, 0);
        viewModel.toggleMic();
        viewModel.toggleMic();

        pumpUntil(() -> viewModel.stateProperty().get() == ChatState.FAILED);

        assertTrue(viewModel.statusTextProperty().get().contains("No sound"));
        assertFalse(viewModel.retryAvailableProperty().get());
    }

    @Test
    void missingMicrophoneFailsImmediatelyWithAReadableMessage() {
        startFailure = new AudioException("No microphone was found. Connect one and try again.");

        viewModel.toggleMic();

        assertEquals(ChatState.FAILED, viewModel.stateProperty().get());
        assertTrue(viewModel.statusTextProperty().get().contains("No microphone"));
    }

    @Test
    void cancelWhileTranscribingStopsIt() throws Exception {
        CountDownLatch started = new CountDownLatch(1);
        stt = (wav, locale) -> {
            started.countDown();
            Thread.sleep(10_000);
            return "never";
        };
        viewModel.toggleMic();
        viewModel.toggleMic();
        assertTrue(started.await(2, TimeUnit.SECONDS));

        viewModel.cancel();
        pumpUntil(() -> viewModel.stateProperty().get() == ChatState.CANCELLED);

        assertEquals("", viewModel.draftProperty().get());
    }

    @Test
    void failedReplyOffersRetry() throws Exception {
        viewModel.send("/fail now");
        pumpUntil(() -> viewModel.stateProperty().get() == ChatState.FAILED);

        assertTrue(viewModel.retryAvailableProperty().get());
        viewModel.retry();
        assertEquals(ChatState.GENERATING, viewModel.stateProperty().get());
        pumpUntil(() -> viewModel.stateProperty().get() == ChatState.FAILED);
        assertEquals(1, viewModel.messages().size());
    }

    @Test
    void disposeReleasesTheMicrophone() {
        viewModel.toggleMic();
        viewModel.dispose();

        assertTrue(recordingCancelled.get());
    }

    // ---------- spoken answers ----------

    /** Sends a message and waits for the answer, returning the assistant's message. */
    private Message answerReady() throws Exception {
        viewModel.send("hello");
        pumpUntil(() -> viewModel.stateProperty().get() == ChatState.IDLE);
        return viewModel.messages().get(1);
    }

    /** Makes the fake voice talk until the test releases it or the voice is silenced. */
    private CountDownLatch[] blockingVoice() {
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch silenced = new CountDownLatch(1);
        tts = (text, voice) -> {
            started.countDown();
            try {
                Thread.sleep(10_000);
            } catch (InterruptedException e) {
                silenced.countDown();
                throw e;
            }
        };
        return new CountDownLatch[] {started, silenced};
    }

    @Test
    void speakButtonReadsTheAnswerAndReturnsToIdle() throws Exception {
        Message answer = answerReady();

        viewModel.toggleSpeak(answer);
        assertEquals(ChatState.SPEAKING, viewModel.stateProperty().get());
        assertEquals(answer.id(), viewModel.speakingMessageIdProperty().get());

        pumpUntil(() -> viewModel.stateProperty().get() == ChatState.IDLE);
        assertTrue(lastSpoken.get().contains("You said: hello"));
        assertEquals("", viewModel.speakingMessageIdProperty().get());
    }

    @Test
    void pressingSpeakAgainStopsTheVoice() throws Exception {
        Message answer = answerReady();
        CountDownLatch[] latches = blockingVoice();

        viewModel.toggleSpeak(answer);
        assertTrue(latches[0].await(2, TimeUnit.SECONDS));
        viewModel.toggleSpeak(answer);

        assertTrue(latches[1].await(2, TimeUnit.SECONDS));
        assertEquals(ChatState.IDLE, viewModel.stateProperty().get());
        assertEquals("", viewModel.speakingMessageIdProperty().get());
    }

    @Test
    void sendingAMessageSilencesTheAssistantFirst() throws Exception {
        Message answer = answerReady();
        CountDownLatch[] latches = blockingVoice();
        viewModel.toggleSpeak(answer);
        assertTrue(latches[0].await(2, TimeUnit.SECONDS));

        assertTrue(viewModel.send("another question"));

        assertTrue(latches[1].await(2, TimeUnit.SECONDS));
        assertEquals(ChatState.GENERATING, viewModel.stateProperty().get());
    }

    @Test
    void pressingTheMicrophoneSilencesTheAssistantBeforeListening() throws Exception {
        Message answer = answerReady();
        CountDownLatch[] latches = blockingVoice();
        viewModel.toggleSpeak(answer);
        assertTrue(latches[0].await(2, TimeUnit.SECONDS));

        viewModel.toggleMic();

        assertTrue(latches[1].await(2, TimeUnit.SECONDS));
        assertEquals(ChatState.LISTENING, viewModel.stateProperty().get());
    }

    @Test
    void cancelButtonStopsSpeaking() throws Exception {
        Message answer = answerReady();
        CountDownLatch[] latches = blockingVoice();
        viewModel.toggleSpeak(answer);
        assertTrue(latches[0].await(2, TimeUnit.SECONDS));

        viewModel.cancel();

        assertTrue(latches[1].await(2, TimeUnit.SECONDS));
        assertEquals(ChatState.IDLE, viewModel.stateProperty().get());
    }

    @Test
    void autoSpeakReadsEachNewAnswer() throws Exception {
        viewModel.autoSpeakProperty().set(true);

        viewModel.send("hi");
        pumpUntil(() -> lastSpoken.get() != null && viewModel.stateProperty().get() == ChatState.IDLE);

        assertTrue(lastSpoken.get().contains("You said: hi"));
    }

    @Test
    void answersAreNotReadAloudUnlessAskedTo() throws Exception {
        answerReady();

        assertEquals(null, lastSpoken.get());
    }

    @Test
    void cannotStartSpeakingWhileAnAnswerIsStillBeingGenerated() {
        viewModel.send("/slow please");
        assertEquals(ChatState.GENERATING, viewModel.stateProperty().get());

        viewModel.toggleSpeak(Message.assistant(conversationId, "some earlier answer"));

        assertEquals(ChatState.GENERATING, viewModel.stateProperty().get());
        assertEquals(null, lastSpoken.get());
        viewModel.cancel();
    }

    @Test
    void speechFailureShowsAReadableMessage() throws Exception {
        Message answer = answerReady();
        tts = (text, voice) -> {
            throw new TextToSpeechException("No Windows voice is installed.");
        };

        viewModel.toggleSpeak(answer);
        pumpUntil(() -> viewModel.stateProperty().get() == ChatState.FAILED);

        assertEquals("No Windows voice is installed.", viewModel.statusTextProperty().get());
    }

    @Test
    void disposeSilencesTheVoice() throws Exception {
        Message answer = answerReady();
        CountDownLatch[] latches = blockingVoice();
        viewModel.toggleSpeak(answer);
        assertTrue(latches[0].await(2, TimeUnit.SECONDS));

        viewModel.dispose();

        assertTrue(latches[1].await(2, TimeUnit.SECONDS));
    }
}
