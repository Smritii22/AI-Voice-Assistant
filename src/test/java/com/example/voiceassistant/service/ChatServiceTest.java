package com.example.voiceassistant.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.voiceassistant.domain.Message;
import com.example.voiceassistant.domain.Role;
import com.example.voiceassistant.persistence.InMemoryConversationRepository;
import com.example.voiceassistant.provider.llm.LlmClient;
import com.example.voiceassistant.provider.llm.LlmException;
import com.example.voiceassistant.provider.llm.MockLlmClient;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ChatServiceTest {

    private static final ChatOptions OPTIONS = new ChatOptions(Duration.ofSeconds(5), 20);

    private final InMemoryConversationRepository repository = new InMemoryConversationRepository();
    private final ExecutorService executor = Executors.newCachedThreadPool();
    private String conversationId;

    @BeforeEach
    void setUp() {
        conversationId = repository.createConversation("Test").id();
    }

    @AfterEach
    void tearDown() {
        executor.shutdownNow();
    }

    private ChatService serviceWith(LlmClient llm) {
        return new ChatService(repository, llm, executor);
    }

    @Test
    void sendSavesUserMessageAndStoresReply() throws Exception {
        ChatService service = serviceWith(new MockLlmClient(Duration.ZERO));

        SendResult result = service.send(conversationId, "  hello  ", OPTIONS);
        Message reply = result.reply().get(2, TimeUnit.SECONDS);

        assertEquals("hello", result.userMessage().content());
        assertEquals(Role.ASSISTANT, reply.role());
        assertTrue(reply.content().startsWith("You said: hello"));

        List<Message> stored = repository.findMessages(conversationId);
        assertEquals(2, stored.size());
        assertEquals(Role.USER, stored.get(0).role());
        assertEquals(Role.ASSISTANT, stored.get(1).role());
    }

    @Test
    void blankAndOverlongMessagesAreRejected() {
        ChatService service = serviceWith(new MockLlmClient(Duration.ZERO));

        assertThrows(IllegalArgumentException.class, () -> service.send(conversationId, "   ", OPTIONS));
        assertThrows(IllegalArgumentException.class, () -> service.send(conversationId, null, OPTIONS));
        assertThrows(
                IllegalArgumentException.class,
                () -> service.send(conversationId, "x".repeat(ChatService.MAX_MESSAGE_LENGTH + 1), OPTIONS));
        assertTrue(repository.findMessages(conversationId).isEmpty());
    }

    @Test
    void providerFailureFailsTheFutureAndKeepsTheUserMessage() {
        ChatService service = serviceWith(new MockLlmClient(Duration.ZERO));

        SendResult result = service.send(conversationId, "/fail please", OPTIONS);
        ExecutionException error =
                assertThrows(ExecutionException.class, () -> result.reply().get(2, TimeUnit.SECONDS));

        assertInstanceOf(LlmException.class, error.getCause());
        assertEquals(1, repository.findMessages(conversationId).size());
    }

    @Test
    void cancellingInterruptsTheWorker() throws Exception {
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch interrupted = new CountDownLatch(1);
        LlmClient blocking = context -> {
            started.countDown();
            try {
                Thread.sleep(10_000);
            } catch (InterruptedException e) {
                interrupted.countDown();
                throw e;
            }
            return "never";
        };
        ChatService service = serviceWith(blocking);

        SendResult result = service.send(conversationId, "hi", OPTIONS);
        assertTrue(started.await(2, TimeUnit.SECONDS));
        result.reply().cancel(true);

        assertTrue(interrupted.await(2, TimeUnit.SECONDS));
        assertThrows(CancellationException.class, () -> result.reply().get());
        assertEquals(1, repository.findMessages(conversationId).size());
    }

    @Test
    void slowProviderTimesOut() {
        LlmClient blocking = context -> {
            Thread.sleep(10_000);
            return "never";
        };
        ChatService service = serviceWith(blocking);

        SendResult result = service.send(conversationId, "hi", new ChatOptions(Duration.ofMillis(150), 20));
        ExecutionException error =
                assertThrows(ExecutionException.class, () -> result.reply().get(3, TimeUnit.SECONDS));

        assertInstanceOf(TimeoutException.class, error.getCause());
    }

    @Test
    void contextIsBounded() throws Exception {
        AtomicReference<List<Message>> seen = new AtomicReference<>();
        ChatService service = serviceWith(context -> {
            seen.set(context);
            return "ok";
        });
        ChatOptions small = new ChatOptions(Duration.ofSeconds(5), 3);

        for (int i = 0; i < 4; i++) {
            service.send(conversationId, "message " + i, small).reply().get(2, TimeUnit.SECONDS);
        }

        assertEquals(3, seen.get().size());
        assertEquals("message 3", seen.get().get(2).content());
    }

    @Test
    void retryRepliesToTheExistingConversationWithoutNewUserMessage() throws Exception {
        ChatService service = serviceWith(new MockLlmClient(Duration.ZERO));
        SendResult failed = service.send(conversationId, "/fail", OPTIONS);
        assertThrows(ExecutionException.class, () -> failed.reply().get(2, TimeUnit.SECONDS));

        // A retry of a still-failing message fails again, and adds no extra user message.
        assertThrows(
                ExecutionException.class,
                () -> service.requestReply(conversationId, OPTIONS).get(2, TimeUnit.SECONDS));
        assertEquals(1, repository.findMessages(conversationId).size());
    }
}
