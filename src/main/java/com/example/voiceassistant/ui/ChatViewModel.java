package com.example.voiceassistant.ui;

import com.example.voiceassistant.domain.Message;
import com.example.voiceassistant.domain.Role;
import com.example.voiceassistant.domain.UserFacingException;
import com.example.voiceassistant.service.ChatOptions;
import com.example.voiceassistant.service.ChatService;
import com.example.voiceassistant.service.SendResult;
import com.example.voiceassistant.service.SpeechOutputService;
import com.example.voiceassistant.service.VoiceInputService;
import java.time.Duration;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeoutException;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

/**
 * Screen logic for the chat window. It holds everything the view displays and talks to the
 * chat, voice-input and speech-output services; it contains no layout code.
 *
 * <p>Typed text and spoken text share one editable {@link #draftProperty() draft}: a transcript
 * is placed there for the user to review and correct, and is only sent when they press Send.
 *
 * <p>Speech output never blocks anything: sending a message or pressing the microphone first
 * silences the assistant. All methods and properties are used on the JavaFX thread. Results that
 * arrive on background threads are handed over through {@code uiExecutor} (Platform::runLater in the app).
 */
public final class ChatViewModel {

    private static final System.Logger LOG = System.getLogger(ChatViewModel.class.getName());
    private static final Duration TRANSCRIBE_TIMEOUT = Duration.ofSeconds(30);

    private final ChatService chatService;
    private final VoiceInputService voiceInputService;
    private final SpeechOutputService speechOutputService;
    private final String conversationId;
    private final Executor uiExecutor;
    private final ChatOptions options = ChatOptions.defaults();

    private final ObservableList<Message> messages = FXCollections.observableArrayList();
    private final StringProperty draft = new SimpleStringProperty("");
    private final BooleanProperty autoSpeak = new SimpleBooleanProperty(false);
    private final ReadOnlyObjectWrapper<ChatState> state = new ReadOnlyObjectWrapper<>(ChatState.IDLE);
    private final ReadOnlyStringWrapper statusText = new ReadOnlyStringWrapper("Ready");
    private final ReadOnlyBooleanWrapper retryAvailable = new ReadOnlyBooleanWrapper(false);
    private final ReadOnlyStringWrapper speakingMessageId = new ReadOnlyStringWrapper("");

    private CompletableFuture<Message> currentReply;
    private VoiceInputService.VoiceSession voiceSession;
    private CompletableFuture<String> currentTranscription;
    private CompletableFuture<Void> currentSpeech;

    public ChatViewModel(
            ChatService chatService,
            VoiceInputService voiceInputService,
            SpeechOutputService speechOutputService,
            String conversationId,
            Executor uiExecutor) {
        this.chatService = chatService;
        this.voiceInputService = voiceInputService;
        this.speechOutputService = speechOutputService;
        this.conversationId = conversationId;
        this.uiExecutor = uiExecutor;
    }

    public ObservableList<Message> messages() {
        return messages;
    }

    /** The text in the input box, typed or transcribed. */
    public StringProperty draftProperty() {
        return draft;
    }

    /** When true, every new answer is read aloud automatically. */
    public BooleanProperty autoSpeakProperty() {
        return autoSpeak;
    }

    public ReadOnlyObjectProperty<ChatState> stateProperty() {
        return state.getReadOnlyProperty();
    }

    public ReadOnlyStringProperty statusTextProperty() {
        return statusText.getReadOnlyProperty();
    }

    public ReadOnlyBooleanProperty retryAvailableProperty() {
        return retryAvailable.getReadOnlyProperty();
    }

    /** Id of the message being read aloud, or an empty string. */
    public ReadOnlyStringProperty speakingMessageIdProperty() {
        return speakingMessageId.getReadOnlyProperty();
    }

    /** True while recording, transcribing or waiting for an answer. Speaking does not count. */
    public boolean isBusy() {
        ChatState current = state.get();
        return current == ChatState.LISTENING
                || current == ChatState.TRANSCRIBING
                || current == ChatState.GENERATING;
    }

    // ---------- typing and sending ----------

    /** Sends whatever is in the input box and clears it if it was accepted. */
    public boolean sendDraft() {
        if (send(draft.get())) {
            draft.set("");
            return true;
        }
        return false;
    }

    /** @return true if the message was accepted */
    public boolean send(String text) {
        if (isBusy() || text == null || text.isBlank()) {
            return false;
        }
        stopSpeaking();
        try {
            SendResult result = chatService.send(conversationId, text, options);
            messages.add(result.userMessage());
            track(result.reply());
            return true;
        } catch (IllegalArgumentException e) {
            setState(ChatState.FAILED, e.getMessage(), false);
            return false;
        }
    }

    // ---------- voice input ----------

    /** Push-to-talk button: starts listening, or stops and transcribes if already listening. */
    public void toggleMic() {
        if (state.get() == ChatState.LISTENING) {
            stopListening();
        } else if (!isBusy()) {
            stopSpeaking(); // the microphone must never hear the assistant
            startListening();
        }
    }

    private void startListening() {
        try {
            voiceSession = voiceInputService.startListening(() -> uiExecutor.execute(this::stopListening));
            setState(ChatState.LISTENING, "● Listening… press Stop when you are done.", false);
        } catch (UserFacingException e) {
            setState(ChatState.FAILED, e.getMessage(), false);
        }
    }

    private void stopListening() {
        if (state.get() != ChatState.LISTENING || voiceSession == null) {
            return; // already stopped, for example by the maximum length arriving after a click
        }
        CompletableFuture<String> transcription = voiceSession.stopAndTranscribe(TRANSCRIBE_TIMEOUT);
        voiceSession = null;
        currentTranscription = transcription;
        setState(ChatState.TRANSCRIBING, "Transcribing…", false);
        transcription.whenComplete(
                (text, error) -> uiExecutor.execute(() -> onTranscriptionFinished(transcription, text, error)));
    }

    private void onTranscriptionFinished(CompletableFuture<String> transcription, String text, Throwable error) {
        if (transcription != currentTranscription) {
            return;
        }
        currentTranscription = null;

        if (error == null) {
            String existing = draft.get();
            draft.set(existing == null || existing.isBlank() ? text : existing.stripTrailing() + " " + text);
            setState(ChatState.IDLE, "Transcript ready. Edit it if needed, then press Send.", false);
            return;
        }
        Throwable cause = unwrap(error);
        if (cause instanceof CancellationException) {
            setState(ChatState.CANCELLED, "Cancelled.", false);
        } else {
            LOG.log(System.Logger.Level.WARNING, "Voice input failed: " + cause.getClass().getSimpleName());
            setState(ChatState.FAILED, describe(cause, "Transcribing took too long. Please try again."), false);
        }
    }

    // ---------- speech output ----------

    /** Speak/Stop button on an answer: reads it aloud, or stops if it is already being read. */
    public void toggleSpeak(Message message) {
        if (state.get() == ChatState.SPEAKING && message.id().equals(speakingMessageId.get())) {
            stopSpeaking();
        } else {
            speak(message);
        }
    }

    private void speak(Message message) {
        if (isBusy()) {
            return; // never talk over a recording, a transcription or a pending answer
        }
        stopSpeaking(); // switching from one answer to another
        try {
            CompletableFuture<Void> speech = speechOutputService.speak(message.content());
            currentSpeech = speech;
            speakingMessageId.set(message.id());
            setState(ChatState.SPEAKING, "Speaking…", false);
            speech.whenComplete((ignored, error) -> uiExecutor.execute(() -> onSpeechFinished(speech, error)));
        } catch (UserFacingException e) {
            setState(ChatState.FAILED, e.getMessage(), false);
        }
    }

    /** Silences the assistant if it is talking. Does nothing otherwise. */
    private void stopSpeaking() {
        if (state.get() != ChatState.SPEAKING || currentSpeech == null) {
            return;
        }
        CompletableFuture<Void> speech = currentSpeech;
        currentSpeech = null; // so the completion callback for this speech is ignored
        speakingMessageId.set("");
        speech.cancel(true);
        setState(ChatState.IDLE, "Ready", false);
    }

    private void onSpeechFinished(CompletableFuture<Void> speech, Throwable error) {
        if (speech != currentSpeech) {
            return; // stopped or replaced
        }
        currentSpeech = null;
        speakingMessageId.set("");

        if (error == null || unwrap(error) instanceof CancellationException) {
            setState(ChatState.IDLE, "Ready", false);
            return;
        }
        Throwable cause = unwrap(error);
        LOG.log(System.Logger.Level.WARNING, "Speech failed: " + cause.getClass().getSimpleName());
        setState(ChatState.FAILED, describe(cause, "Speaking took too long and was stopped."), false);
    }

    // ---------- cancel, retry, shutdown ----------

    /** Cancels whatever is in progress: recording, transcribing, generating or speaking. */
    public void cancel() {
        switch (state.get()) {
            case LISTENING -> {
                discardRecording();
                setState(ChatState.CANCELLED, "Recording discarded.", false);
            }
            case TRANSCRIBING -> {
                if (currentTranscription != null) {
                    currentTranscription.cancel(true);
                }
            }
            case GENERATING -> {
                if (currentReply != null) {
                    currentReply.cancel(true);
                }
            }
            case SPEAKING -> stopSpeaking();
            default -> {}
        }
    }

    /** Asks for a new answer to the last user message after a failure or cancellation. */
    public void retry() {
        if (retryAvailable.get() && !isBusy()) {
            track(chatService.requestReply(conversationId, options));
        }
    }

    /** Call when the window closes so the microphone and the voice are never left running. */
    public void dispose() {
        discardRecording();
        if (currentSpeech != null) {
            CompletableFuture<Void> speech = currentSpeech;
            currentSpeech = null;
            speech.cancel(true);
        }
    }

    private void discardRecording() {
        if (voiceSession != null) {
            voiceSession.cancel();
            voiceSession = null;
        }
    }

    // ---------- replies ----------

    private void track(CompletableFuture<Message> reply) {
        currentReply = reply;
        setState(ChatState.GENERATING, "Thinking…", false);
        reply.whenComplete((message, error) -> uiExecutor.execute(() -> onReplyFinished(reply, message, error)));
    }

    private void onReplyFinished(CompletableFuture<Message> reply, Message message, Throwable error) {
        if (reply != currentReply) {
            return; // a newer request replaced this one
        }
        currentReply = null;

        if (error == null) {
            messages.add(message);
            setState(ChatState.IDLE, "Ready", false);
            if (autoSpeak.get()) {
                speak(message);
            }
            return;
        }
        Throwable cause = unwrap(error);
        if (cause instanceof CancellationException) {
            setState(ChatState.CANCELLED, "Cancelled. You can retry or send a new message.", true);
        } else {
            LOG.log(System.Logger.Level.WARNING, "Reply failed: " + cause.getClass().getSimpleName());
            setState(
                    ChatState.FAILED,
                    describe(cause, "The assistant took too long to respond. Please retry."),
                    true);
        }
    }

    // ---------- helpers ----------

    private void setState(ChatState newState, String text, boolean retryable) {
        state.set(newState);
        statusText.set(text);
        boolean lastIsUser = !messages.isEmpty() && messages.get(messages.size() - 1).role() == Role.USER;
        retryAvailable.set(retryable && lastIsUser);
    }

    private static Throwable unwrap(Throwable error) {
        Throwable current = error;
        while (current instanceof CompletionException && current.getCause() != null) {
            current = current.getCause();
        }
        return current;
    }

    /** Maps technical errors to short, safe messages. Never shows stack traces or raw provider text. */
    private static String describe(Throwable cause, String timeoutMessage) {
        if (cause instanceof TimeoutException) {
            return timeoutMessage;
        }
        if (cause instanceof UserFacingException) {
            return cause.getMessage();
        }
        return "Something went wrong. Please try again.";
    }
}
