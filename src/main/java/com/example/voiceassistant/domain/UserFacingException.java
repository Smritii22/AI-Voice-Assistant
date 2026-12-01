package com.example.voiceassistant.domain;

/**
 * Base class for failures whose message is safe to show to the user: no keys,
 * no prompts, no transcripts, no raw provider responses. Anything else that goes
 * wrong is shown as a generic message instead.
 */
public class UserFacingException extends RuntimeException {

    public UserFacingException(String userSafeMessage) {
        super(userSafeMessage);
    }

    public UserFacingException(String userSafeMessage, Throwable cause) {
        super(userSafeMessage, cause);
    }
}
