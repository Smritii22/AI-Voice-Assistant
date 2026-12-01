package com.example.voiceassistant.audio;

/** Starts microphone recordings. Replaceable so tests and other platforms can supply their own. */
public interface AudioRecorder {

    /**
     * Opens the microphone and starts recording.
     *
     * @param onLimitReached called on a background thread if the maximum length is hit
     * @throws AudioException if there is no microphone or it cannot be opened
     */
    Recording start(Runnable onLimitReached);

    /** One recording in progress. */
    interface Recording {

        /** Stops recording and returns the audio. Calling it again returns the same result. */
        RecordedAudio stop() throws InterruptedException;

        /** Stops recording and throws the audio away. Safe to call at any time, any number of times. */
        void cancel();
    }
}
