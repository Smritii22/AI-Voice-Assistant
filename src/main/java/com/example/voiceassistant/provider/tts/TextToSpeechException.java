package com.example.voiceassistant.provider.tts;

import com.example.voiceassistant.domain.UserFacingException;

/** A problem reading text aloud. The message is safe to show to the user. */
public class TextToSpeechException extends UserFacingException {

    public TextToSpeechException(String userSafeMessage) {
        super(userSafeMessage);
    }

    public TextToSpeechException(String userSafeMessage, Throwable cause) {
        super(userSafeMessage, cause);
    }
}
