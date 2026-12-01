package com.example.voiceassistant.audio;

import com.example.voiceassistant.domain.UserFacingException;

/** A microphone or recording problem. The message is safe to show to the user. */
public class AudioException extends UserFacingException {

    public AudioException(String userSafeMessage) {
        super(userSafeMessage);
    }

    public AudioException(String userSafeMessage, Throwable cause) {
        super(userSafeMessage, cause);
    }
}
