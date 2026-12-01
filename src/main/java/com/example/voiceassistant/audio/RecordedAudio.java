package com.example.voiceassistant.audio;

/**
 * A finished recording.
 *
 * @param wav     the audio as a complete WAV file
 * @param seconds length of the recording
 * @param peak    loudest sample (0 to 32768); near 0 means silence, e.g. a blocked microphone
 */
public record RecordedAudio(byte[] wav, double seconds, int peak) {}
