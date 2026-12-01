package com.example.voiceassistant.provider.llm;

import com.example.voiceassistant.domain.Message;
import java.util.List;

/**
 * Anything that can turn a conversation into an answer: a mock now, a real
 * provider adapter in Phase 2. Implementations block, so callers run them on a
 * background thread. Provider SDK types must never leak out of this interface.
 */
public interface LlmClient {

    /**
     * @param context the (already bounded) conversation so far, oldest first
     * @return the assistant's answer text
     * @throws LlmException if the provider fails
     * @throws InterruptedException if the calling thread is cancelled while waiting
     */
    String generate(List<Message> context) throws InterruptedException;
}
