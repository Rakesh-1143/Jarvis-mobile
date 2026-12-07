package com.growthos.jarvis;

import java.util.regex.Pattern;

/** Shape check for a pasted AI key (never contacts Google or Anthropic). Plain Java, unit-tested. */
final class AiKeys {
    private static final Pattern GEMINI = Pattern.compile("^(?:AIza[A-Za-z0-9_-]{20,96}|AQ\\.[A-Za-z0-9_-]{20,96})$");
    private static final Pattern CLAUDE = Pattern.compile("^sk-ant-[A-Za-z0-9_-]{20,200}$");

    private AiKeys() {}

    static boolean looksValid(String key) {
        String k = key == null ? "" : key.trim();
        return GEMINI.matcher(k).matches() || CLAUDE.matcher(k).matches();
    }

    /** Why the pasted text can't be a key, or null when it looks like one. */
    static String problem(String key) {
        String k = key == null ? "" : key.trim();
        if (k.isEmpty()) return "Paste your key first. Nothing was saved.";
        if (k.startsWith("sk-ant-admin")) return "That is an Anthropic admin key. Use a normal API key (sk-ant-api…). Nothing was saved.";
        if (!looksValid(k)) return "That doesn't look like a Gemini key (AIza…) or a Claude key (sk-ant-…). Nothing was saved.";
        return null;
    }
}
