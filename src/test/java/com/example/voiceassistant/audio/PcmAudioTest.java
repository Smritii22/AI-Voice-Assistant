package com.example.voiceassistant.audio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class PcmAudioTest {

    private static byte[] samples(int... values) {
        byte[] pcm = new byte[values.length * 2];
        for (int i = 0; i < values.length; i++) {
            pcm[2 * i] = (byte) (values[i] & 0xFF);
            pcm[2 * i + 1] = (byte) ((values[i] >> 8) & 0xFF);
        }
        return pcm;
    }

    @Test
    void peakIsTheLoudestSampleEvenWhenNegative() {
        assertEquals(2000, PcmAudio.peakAmplitude(samples(0, 1000, -2000, 500)));
        assertEquals(32768, PcmAudio.peakAmplitude(samples(-32768)));
    }

    @Test
    void silenceHasZeroPeak() {
        assertEquals(0, PcmAudio.peakAmplitude(new byte[3200]));
        assertEquals(0, PcmAudio.peakAmplitude(new byte[0]));
    }

    @Test
    void secondsFollowsTheSampleRate() {
        byte[] oneSecond = new byte[32_000]; // 16 kHz * 2 bytes
        assertTrue(Math.abs(PcmAudio.seconds(oneSecond, JavaSoundRecorder.FORMAT) - 1.0) < 1e-9);
    }

    @Test
    void wavHasAValidHeaderAndContainsAllSamples() {
        byte[] pcm = samples(1, 2, 3, 4, 5);

        byte[] wav = PcmAudio.toWav(pcm, JavaSoundRecorder.FORMAT);

        assertEquals("RIFF", new String(wav, 0, 4, StandardCharsets.US_ASCII));
        assertEquals("WAVE", new String(wav, 8, 4, StandardCharsets.US_ASCII));
        assertEquals(44 + pcm.length, wav.length);
        int sampleRate = (wav[24] & 0xFF) | (wav[25] & 0xFF) << 8 | (wav[26] & 0xFF) << 16;
        assertEquals(16_000, sampleRate);
    }
}
