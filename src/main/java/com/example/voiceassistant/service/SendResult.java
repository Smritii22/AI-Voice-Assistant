package com.example.voiceassistant.service;

import com.example.voiceassistant.domain.Message;
import java.util.concurrent.CompletableFuture;

/**
 * What {@link ChatService#send} returns right away.
 *
 * @param userMessage the saved user message, ready to show immediately
 * @param reply       completes with the assistant's answer, fails with the error,
 *                    or is cancelled if the user cancels
 */
public record SendResult(Message userMessage, CompletableFuture<Message> reply) {}
