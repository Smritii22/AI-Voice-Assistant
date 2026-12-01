package com.example.voiceassistant.provider.tts;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Speaks with the voices built into Windows (System.Speech), by running a small fixed
 * PowerShell command. No account, key, download or internet connection is needed.
 *
 * <p>The answer text is never placed in the command line: it travels in an environment
 * variable as Base64, so quotes or symbols in an answer can never be run as commands, and
 * non-English text (for example Hindi) arrives intact. Stopping kills the PowerShell process,
 * which silences the voice immediately.
 */
public final class WindowsSpeechService implements TextToSpeechService {

    static final String TEXT_VARIABLE = "VA_TTS_TEXT_B64";
    static final String VOICE_VARIABLE = "VA_TTS_VOICE";
    static final String RATE_VARIABLE = "VA_TTS_RATE";

    /** One fixed line. It contains no double quotes so it passes through the process API unchanged. */
    static final String SCRIPT = "$ErrorActionPreference = 'Stop'; "
            + "Add-Type -AssemblyName System.Speech; "
            + "$s = New-Object System.Speech.Synthesis.SpeechSynthesizer; "
            + "try { "
            + "if ($env:VA_TTS_VOICE) { try { $s.SelectVoice($env:VA_TTS_VOICE) } catch { } }; "
            + "if ($env:VA_TTS_RATE) { $s.Rate = [int]$env:VA_TTS_RATE }; "
            + "$t = [System.Text.Encoding]::UTF8.GetString([Convert]::FromBase64String($env:VA_TTS_TEXT_B64)); "
            + "$s.Speak($t) "
            + "} finally { $s.Dispose() }";

    private static final System.Logger LOG = System.getLogger(WindowsSpeechService.class.getName());

    /** @return true when running on Windows, the only system this adapter supports */
    public static boolean isSupported() {
        return System.getProperty("os.name", "").toLowerCase().contains("win");
    }

    @Override
    public void speak(String text, VoiceOptions options) throws InterruptedException {
        ProcessBuilder builder = new ProcessBuilder(command(powershellPath()));
        builder.environment().putAll(environment(text, options));
        builder.redirectOutput(ProcessBuilder.Redirect.DISCARD);
        builder.redirectError(ProcessBuilder.Redirect.DISCARD);

        Process process;
        try {
            process = builder.start();
        } catch (IOException e) {
            throw new TextToSpeechException("Windows speech could not be started on this computer.", e);
        }
        try {
            int exitCode = process.waitFor(); // throws InterruptedException when the user presses Stop
            if (exitCode != 0) {
                LOG.log(System.Logger.Level.WARNING, "Windows speech exited with code " + exitCode);
                throw new TextToSpeechException(
                        "Windows could not read this aloud. Check that a speech voice is installed.");
            }
        } finally {
            if (process.isAlive()) {
                process.destroyForcibly();
            }
        }
    }

    static List<String> command(String powershellExe) {
        return List.of(
                powershellExe,
                "-NoProfile",
                "-NonInteractive",
                "-WindowStyle",
                "Hidden",
                "-Command",
                SCRIPT);
    }

    static Map<String, String> environment(String text, VoiceOptions options) {
        Map<String, String> variables = new HashMap<>();
        variables.put(TEXT_VARIABLE, Base64.getEncoder().encodeToString(text.getBytes(StandardCharsets.UTF_8)));
        variables.put(RATE_VARIABLE, String.valueOf(options.rate()));
        if (options.voiceName() != null) {
            variables.put(VOICE_VARIABLE, options.voiceName());
        }
        return variables;
    }

    /** Uses the full path to Windows PowerShell so a look-alike program earlier on the PATH is never run. */
    static String powershellPath() {
        String systemRoot = System.getenv("SystemRoot");
        if (systemRoot != null) {
            Path candidate = Path.of(systemRoot, "System32", "WindowsPowerShell", "v1.0", "powershell.exe");
            if (Files.isRegularFile(candidate)) {
                return candidate.toString();
            }
        }
        return "powershell.exe";
    }
}
