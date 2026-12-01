package com.example.voiceassistant.provider.stt;

import com.example.voiceassistant.domain.UserFacingException;

/** A failure from a speech recognition provider. The message must be safe to show to the user. */
public class SpeechToTextException extends UserFacingException {

    public SpeechToTextException(String userSafeMessage) {
        super(userSafeMessage);
    }

    public SpeechToTextException(String userSafeMessage, Throwable cause) {
        super(userSafeMessage, cause);
    }
}
