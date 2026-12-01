package com.example.voiceassistant.service;

import java.util.regex.Pattern;

/**
 * Turns an AI answer into something pleasant to listen to: no markdown symbols, no code
 * blocks read out character by character, links replaced by the word "link", and a length cap.
 */
public final class SpeechText {

    private static final Pattern FENCED_CODE = Pattern.compile("(?s)```.*?(```|$)");
    private static final Pattern MARKDOWN_LINK = Pattern.compile("\\[([^\\]]+)\\]\\([^)]*\\)");
    private static final Pattern URL = Pattern.compile("https?://[^\\s)]+");
    private static final Pattern LINE_MARKER = Pattern.compile("^\\s{0,3}(#{1,6}|[-*+]|>)\\s+");
    private static final Pattern MARKUP_CHARS = Pattern.compile("[*`]+|(?<![A-Za-z0-9])_+|_+(?![A-Za-z0-9])");
    private static final String SENTENCE_END_CHARS = ".!?:;,)\"'\u2026\u201D\u2019";

    private SpeechText() {}

    /** @return text ready to be spoken, or an empty string if there is nothing to read aloud */
    public static String forSpeech(String text, int maxChars) {
        if (text == null) {
            return "";
        }
        String cleaned = FENCED_CODE.matcher(text).replaceAll(" (code omitted) ");
        cleaned = MARKDOWN_LINK.matcher(cleaned).replaceAll("$1");
        cleaned = URL.matcher(cleaned).replaceAll("link");

        StringBuilder out = new StringBuilder();
        for (String line : cleaned.split("\\R")) {
            String spoken = LINE_MARKER.matcher(line).replaceFirst("");
            spoken = MARKUP_CHARS.matcher(spoken).replaceAll("").strip().replaceAll("\\s+", " ");
            if (spoken.isEmpty()) {
                continue;
            }
            if (SENTENCE_END_CHARS.indexOf(spoken.charAt(spoken.length() - 1)) < 0) {
                spoken += "."; // gives list items and headings a natural pause
            }
            if (out.length() > 0) {
                out.append(' ');
            }
            out.append(spoken);
        }
        return truncate(out.toString(), maxChars);
    }

    private static String truncate(String text, int maxChars) {
        if (text.length() <= maxChars) {
            return text;
        }
        String cut = text.substring(0, maxChars);
        int sentenceEnd = Math.max(cut.lastIndexOf(". "), Math.max(cut.lastIndexOf("! "), cut.lastIndexOf("? ")));
        if (sentenceEnd > maxChars / 2) {
            return cut.substring(0, sentenceEnd + 1);
        }
        int space = cut.lastIndexOf(' ');
        return (space > 0 ? cut.substring(0, space) : cut) + ".";
    }
}
