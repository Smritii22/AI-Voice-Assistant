package com.example.voiceassistant.provider.llm;

import com.example.voiceassistant.domain.UserFacingException;

/**
 * A failure from an AI provider. The message must be safe to show to the user:
 * no keys, no raw provider responses, no prompt text.
 */
public class LlmException extends UserFacingException {

    public LlmException(String userSafeMessage) {
        super(userSafeMessage);
    }

    public LlmException(String userSafeMessage, Throwable cause) {
        super(userSafeMessage, cause);
    }
}
