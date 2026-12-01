package com.example.voiceassistant.config;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

/**
 * Reads settings such as API keys. An environment variable wins; otherwise the value
 * comes from a git-ignored {@code .env} file in the folder the app is started from.
 * Values are never logged.
 */
public final class AppConfig {

    private static final System.Logger LOG = System.getLogger(AppConfig.class.getName());

    private final Map<String, String> fileValues;
    private final Function<String, String> environment;
    private final Path envFile;
    private final boolean envFileFound;
    private final boolean misnamedTxtFile;

    public AppConfig(Map<String, String> fileValues, Function<String, String> environment) {
        this(fileValues, environment, null, false, false);
    }

    private AppConfig(
            Map<String, String> fileValues,
            Function<String, String> environment,
            Path envFile,
            boolean envFileFound,
            boolean misnamedTxtFile) {
        this.fileValues = Map.copyOf(fileValues);
        this.environment = environment;
        this.envFile = envFile;
        this.envFileFound = envFileFound;
        this.misnamedTxtFile = misnamedTxtFile;
    }

    public static AppConfig load() {
        return load(Path.of(".env"));
    }

    public static AppConfig load(Path envFile) {
        Map<String, String> values = Map.of();
        boolean found = Files.isRegularFile(envFile);
        // Windows Notepad often saves ".env" as ".env.txt" when file extensions are hidden.
        boolean misnamed = !found && Files.isRegularFile(envFile.resolveSibling(envFile.getFileName() + ".txt"));
        if (found) {
            try {
                values = parse(readText(envFile).lines().toList());
            } catch (IOException e) {
                LOG.log(System.Logger.Level.WARNING, "Could not read " + envFile + ": " + e.getClass().getSimpleName());
            }
        }
        return new AppConfig(values, System::getenv, envFile.toAbsolutePath(), found, misnamed);
    }

    /**
     * A short, secret-free explanation of where settings were looked for. Shown in the app when
     * no key is found, so a wrongly placed or misnamed file is easy to spot.
     */
    public String describeEnvFile() {
        if (envFile == null) {
            return "";
        }
        if (envFileFound) {
            return ".env was read from " + envFile.getParent() + " but has no GROQ_API_KEY value.";
        }
        if (misnamedTxtFile) {
            return "Found .env.txt in " + envFile.getParent() + ". Rename it to .env.";
        }
        return "No .env file in " + envFile.getParent() + ".";
    }

    public Optional<String> get(String key) {
        String value = environment.apply(key);
        if (value == null || value.isBlank()) {
            value = fileValues.get(key);
        }
        return Optional.ofNullable(value).map(String::strip).filter(v -> !v.isEmpty());
    }

    public String get(String key, String defaultValue) {
        return get(key).orElse(defaultValue);
    }

    /** Parses KEY=VALUE lines. Blank lines and lines starting with # are ignored. */
    static Map<String, String> parse(List<String> lines) {
        Map<String, String> values = new HashMap<>();
        for (String raw : lines) {
            String line = raw.replace("\uFEFF", "").strip();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            int equals = line.indexOf('=');
            if (equals < 1) {
                continue;
            }
            String key = line.substring(0, equals).strip();
            String value = line.substring(equals + 1).strip();
            if (value.length() >= 2
                    && (value.startsWith("\"") && value.endsWith("\"")
                            || value.startsWith("'") && value.endsWith("'"))) {
                value = value.substring(1, value.length() - 1);
            }
            values.put(key, value);
        }
        return values;
    }

    /**
     * Reads a text file, handling the encodings Windows tools produce: plain UTF-8,
     * UTF-8 with BOM, and UTF-16 (what PowerShell's {@code >} redirect writes).
     */
    static String readText(Path file) throws IOException {
        byte[] bytes = Files.readAllBytes(file);
        if (bytes.length >= 2 && (bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xFF) == 0xFE) {
            return decode(bytes, 2, StandardCharsets.UTF_16LE);
        }
        if (bytes.length >= 2 && (bytes[0] & 0xFF) == 0xFE && (bytes[1] & 0xFF) == 0xFF) {
            return decode(bytes, 2, StandardCharsets.UTF_16BE);
        }
        if (bytes.length >= 3
                && (bytes[0] & 0xFF) == 0xEF
                && (bytes[1] & 0xFF) == 0xBB
                && (bytes[2] & 0xFF) == 0xBF) {
            return decode(bytes, 3, StandardCharsets.UTF_8);
        }
        return decode(bytes, 0, StandardCharsets.UTF_8);
    }

    private static String decode(byte[] bytes, int offset, Charset charset) {
        return new String(bytes, offset, bytes.length - offset, charset);
    }
}
