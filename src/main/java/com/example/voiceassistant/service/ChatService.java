package com.example.voiceassistant.service;

import com.example.voiceassistant.domain.Message;
import com.example.voiceassistant.domain.MessageStatus;
import com.example.voiceassistant.persistence.ConversationRepository;
import com.example.voiceassistant.provider.llm.LlmClient;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/**
 * Application service for the chat loop. It knows nothing about JavaFX:
 * it saves messages, builds a bounded context, calls the {@link LlmClient}
 * on a background thread and reports the outcome through a future.
 */
public class ChatService {

    /** Hard limit on a single typed message. */
    public static final int MAX_MESSAGE_LENGTH = 4_000;

    private final ConversationRepository repository;
    private final LlmClient llmClient;
    private final ExecutorService executor;

    public ChatService(ConversationRepository repository, LlmClient llmClient, ExecutorService executor) {
        this.repository = repository;
        this.llmClient = llmClient;
        this.executor = executor;
    }

    /**
     * Saves the user's message and starts generating a reply in the background.
     *
     * @throws IllegalArgumentException if the message is blank or too long, or the conversation is unknown
     */
    public SendResult send(String conversationId, String text, ChatOptions options) {
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException("Message must not be empty.");
        }
        if (text.length() > MAX_MESSAGE_LENGTH) {
            throw new IllegalArgumentException(
                    "Message is too long (max " + MAX_MESSAGE_LENGTH + " characters).");
        }
        requireConversation(conversationId);

        Message userMessage = Message.user(conversationId, text.strip());
        repository.saveMessage(userMessage);
        return new SendResult(userMessage, requestReply(conversationId, options));
    }

    /**
     * Generates an assistant reply for the conversation as it currently stands.
     * Also used to retry after a failure or cancellation.
     *
     * <p>Cancelling the returned future interrupts the background work. A timeout
     * fails the future with a {@link java.util.concurrent.TimeoutException}.
     */
    public CompletableFuture<Message> requestReply(String conversationId, ChatOptions options) {
        requireConversation(conversationId);

        CompletableFuture<Message> result = new CompletableFuture<>();
        Future<?> task = executor.submit(() -> runReply(conversationId, options, result));

        // Any non-normal ending (cancel, timeout, error) also interrupts the worker thread.
        result.orTimeout(options.timeout().toMillis(), TimeUnit.MILLISECONDS)
                .whenComplete((reply, error) -> {
                    if (error != null) {
                        task.cancel(true);
                    }
                });
        return result;
    }

    /** Stops background work. Call when the app closes. */
    public void shutdown() {
        executor.shutdownNow();
    }

    private void runReply(String conversationId, ChatOptions options, CompletableFuture<Message> result) {
        try {
            List<Message> context = boundedContext(conversationId, options.maxContextMessages());
            String answer = llmClient.generate(context);

            if (result.isDone()) {
                return; // cancelled or timed out while the provider was answering
            }
            Message reply = Message.assistant(conversationId, answer);
            repository.saveMessage(reply);
            result.complete(reply);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            result.cancel(false);
        } catch (Throwable t) {
            result.completeExceptionally(t);
        }
    }

    private List<Message> boundedContext(String conversationId, int maxMessages) {
        List<Message> complete = repository.findMessages(conversationId).stream()
                .filter(m -> m.status() == MessageStatus.COMPLETE)
                .toList();
        int from = Math.max(0, complete.size() - maxMessages);
        return complete.subList(from, complete.size());
    }

    private void requireConversation(String conversationId) {
        if (repository.findConversation(conversationId).isEmpty()) {
            throw new IllegalArgumentException("Unknown conversation.");
        }
    }
}
