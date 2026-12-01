package com.example.voiceassistant.audio;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import javax.sound.sampled.AudioFileFormat;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;

/** Small helpers for raw 16-bit little-endian PCM audio. */
public final class PcmAudio {

    private PcmAudio() {}

    /** Loudest sample in the buffer, 0 to 32768. */
    public static int peakAmplitude(byte[] pcm) {
        int peak = 0;
        for (int i = 0; i + 1 < pcm.length; i += 2) {
            short sample = (short) ((pcm[i + 1] << 8) | (pcm[i] & 0xFF));
            peak = Math.max(peak, Math.abs((int) sample));
        }
        return peak;
    }

    public static double seconds(byte[] pcm, AudioFormat format) {
        return pcm.length / (double) (format.getFrameSize() * format.getFrameRate());
    }

    /** Wraps raw PCM in a WAV container, which speech services accept as a normal audio file. */
    public static byte[] toWav(byte[] pcm, AudioFormat format) {
        long frames = pcm.length / format.getFrameSize();
        try (AudioInputStream stream = new AudioInputStream(new ByteArrayInputStream(pcm), format, frames);
                ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            AudioSystem.write(stream, AudioFileFormat.Type.WAVE, out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new AudioException("The recording could not be prepared. Please try again.", e);
        }
    }
}
