package com.example.voiceassistant.provider.llm;

import com.example.voiceassistant.domain.Message;
import com.example.voiceassistant.domain.Role;
import java.time.Duration;
import java.util.List;

/**
 * Deterministic fake AI for building and testing the chat loop.
 * <ul>
 *   <li>normal text: echoes it back after a short delay</li>
 *   <li>{@code /fail ...}: throws, to exercise the error state</li>
 *   <li>{@code /slow ...}: waits 60 s, to exercise cancel and timeout</li>
 * </ul>
 */
public class MockLlmClient implements LlmClient {

    private final Duration latency;

    public MockLlmClient(Duration latency) {
        this.latency = latency;
    }

    @Override
    public String generate(List<Message> context) throws InterruptedException {
        String lastUserText = lastUserText(context);

        if (lastUserText.startsWith("/fail")) {
            throw new LlmException("The mock AI failed on purpose (you typed /fail).");
        }
        if (lastUserText.startsWith("/slow")) {
            Thread.sleep(60_000);
        }
        if (!latency.isZero()) {
            Thread.sleep(latency.toMillis());
        }
        return "You said: " + lastUserText + "\n\n[mock reply, context = " + context.size() + " messages]";
    }

    private static String lastUserText(List<Message> context) {
        for (int i = context.size() - 1; i >= 0; i--) {
            if (context.get(i).role() == Role.USER) {
                return context.get(i).content();
            }
        }
        throw new LlmException("There is no user message to reply to.");
    }
}
