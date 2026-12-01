package com.example.voiceassistant.provider.tts;

/**
 * How the assistant sounds.
 *
 * @param voiceName name of an installed voice, or null for the Windows default
 * @param rate      speaking speed from -10 (slowest) to 10 (fastest); 0 is normal
 */
public record VoiceOptions(String voiceName, int rate) {

    public VoiceOptions {
        if (rate < -10 || rate > 10) {
            throw new IllegalArgumentException("rate must be between -10 and 10");
        }
        if (voiceName != null && voiceName.isBlank()) {
            voiceName = null;
        }
    }

    public static VoiceOptions defaults() {
        return new VoiceOptions(null, 0);
    }

    /** Builds options from text settings. Bad or missing values fall back to the defaults. */
    public static VoiceOptions fromSettings(String voiceName, String rateText) {
        int rate = 0;
        if (rateText != null && !rateText.isBlank()) {
            try {
                rate = Math.max(-10, Math.min(10, Integer.parseInt(rateText.strip())));
            } catch (NumberFormatException e) {
                rate = 0;
            }
        }
        return new VoiceOptions(voiceName, rate);
    }
}
