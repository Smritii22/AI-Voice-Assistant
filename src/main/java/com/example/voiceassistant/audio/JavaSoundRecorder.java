package com.example.voiceassistant.audio;

import java.io.ByteArrayOutputStream;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.TargetDataLine;

/**
 * Records from the default microphone with the JDK's own javax.sound API:
 * 16 kHz, 16-bit, mono, which is what speech recognition models expect.
 * The microphone is only opened between {@link #start} and stop or cancel.
 */
public final class JavaSoundRecorder implements AudioRecorder {

    public static final AudioFormat FORMAT = new AudioFormat(16_000f, 16, 1, true, false);

    private final int maxBytes;

    public JavaSoundRecorder(int maxSeconds) {
        if (maxSeconds < 1) {
            throw new IllegalArgumentException("maxSeconds must be at least 1");
        }
        this.maxBytes = FORMAT.getFrameSize() * (int) FORMAT.getFrameRate() * maxSeconds;
    }

    @Override
    public Recording start(Runnable onLimitReached) {
        DataLine.Info info = new DataLine.Info(TargetDataLine.class, FORMAT);
        if (!AudioSystem.isLineSupported(info)) {
            throw new AudioException("No microphone was found. Connect one and try again.");
        }
        TargetDataLine line = null;
        try {
            line = (TargetDataLine) AudioSystem.getLine(info);
            line.open(FORMAT);
            line.start();
        } catch (LineUnavailableException | SecurityException | IllegalArgumentException e) {
            if (line != null) {
                line.close();
            }
            throw new AudioException(
                    "The microphone could not be opened. Close other apps that use it, and check that "
                            + "Windows allows desktop apps to use the microphone.",
                    e);
        }
        return new JavaSoundRecording(line, maxBytes, onLimitReached);
    }

    private static final class JavaSoundRecording implements Recording {

        private final TargetDataLine line;
        private final int maxBytes;
        private final ByteArrayOutputStream pcm = new ByteArrayOutputStream();
        private final Thread captureThread;
        private volatile boolean running = true;
        private RecordedAudio result;

        JavaSoundRecording(TargetDataLine line, int maxBytes, Runnable onLimitReached) {
            this.line = line;
            this.maxBytes = maxBytes;
            this.captureThread = new Thread(() -> capture(onLimitReached), "audio-capture");
            this.captureThread.setDaemon(true);
            this.captureThread.start();
        }

        private void capture(Runnable onLimitReached) {
            byte[] chunk = new byte[4096];
            boolean limitReached = false;
            try {
                while (running) {
                    int read = line.read(chunk, 0, chunk.length);
                    if (read <= 0) {
                        break;
                    }
                    synchronized (pcm) {
                        pcm.write(chunk, 0, read);
                        limitReached = pcm.size() >= maxBytes;
                    }
                    if (limitReached) {
                        break;
                    }
                }
            } catch (RuntimeException e) {
                // The line was closed underneath us by stop() or cancel(); nothing more to record.
            }
            if (limitReached && running) {
                onLimitReached.run();
            }
        }

        @Override
        public synchronized RecordedAudio stop() throws InterruptedException {
            if (result != null) {
                return result;
            }
            running = false;
            try {
                line.stop();
                captureThread.join(2000);
            } finally {
                line.close();
            }
            byte[] data;
            synchronized (pcm) {
                data = pcm.toByteArray();
            }
            result = new RecordedAudio(
                    PcmAudio.toWav(data, FORMAT), PcmAudio.seconds(data, FORMAT), PcmAudio.peakAmplitude(data));
            return result;
        }

        @Override
        public synchronized void cancel() {
            running = false;
            line.stop();
            line.close();
        }
    }
}
