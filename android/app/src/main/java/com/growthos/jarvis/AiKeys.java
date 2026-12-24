package com.growthos.jarvis;

import java.util.regex.Pattern;

/** Shape check for a pasted AI key (never contacts any AI service). Plain Java, unit-tested. */
final class AiKeys {
    private static final Pattern GEMINI = Pattern.compile("^(?:AIza[A-Za-z0-9_-]{20,96}|AQ\\.[A-Za-z0-9_-]{20,96})$");
    private static final Pattern CLAUDE = Pattern.compile("^sk-ant-[A-Za-z0-9_-]{20,200}$");
    /** Other services' keys: letters, digits and - _ . only (xai-…, gsk_…, sk-or-…, sk-…, Mistral's plain keys). */
    private static final Pattern OTHER = Pattern.compile("^[A-Za-z0-9][A-Za-z0-9_.-]{19,299}$");

    private AiKeys() {}

    static boolean looksValid(String key) {
        String k = key == null ? "" : key.trim();
        if (GEMINI.matcher(k).matches() || CLAUDE.matcher(k).matches()) return true;
        if (k.startsWith("sk-ant-") || k.startsWith("AIza")) return false; // those services' keys have their own exact shape
        return OTHER.matcher(k).matches();
    }

    /** Why the pasted text can't be a key, or null when it looks like one. */
    static String problem(String key) {
        String k = key == null ? "" : key.trim();
        if (k.isEmpty()) return "Paste your key first. Nothing was saved.";
        if (k.startsWith("sk-ant-admin") || k.startsWith("sk-admin-")) return "That is an admin key. Use a normal API key. Nothing was saved.";
        if (!looksValid(k)) return "That doesn't look like an AI key (for example AQ.… or AIza… for Gemini, sk-ant-… for Claude, sk-… for ChatGPT, xai-… for Grok). Nothing was saved.";
        return null;
    }

    /** The same for a key pasted for this service: a key that clearly belongs to another service is refused. */
    static String problem(String key, AiProvider p) {
        String why = problem(key), k = key == null ? "" : key.trim();
        AiProvider clear = AiProvider.strongDetect(k);
        if (why != null && p != null && p != AiProvider.CUSTOM && !k.isEmpty() && !k.contains("admin") && (clear == null || clear == p))
            return "That isn't a whole " + p.label + " key" + (p.keyHint.contains("…") ? " (it looks like " + p.keyHint + ")" : "") + ". Copy it again. Nothing was saved.";
        if (why != null || p == null || AiProvider.fits(key, p)) return why;
        AiProvider other = AiProvider.strongDetect(key);
        if (other != null) return "That looks like a " + other.label + " key, not a " + p.label + " key. Pick " + other.label + " instead. Nothing was saved.";
        return p.label + " keys look like " + p.keyHint + ". Nothing was saved.";
    }

    /** What to do so the phone's key follows the key saved on KALKI's page (see MainActivity.syncAiKey). */
    enum PageSync { NONE, SAVE, CLEAR_PHONE }

    /**
     * @param pageKey       the key in the page's storage ("" when none)
     * @param pageChanged   true when the page's key differs from the one seen last time
     * @param phoneKey      the key saved on the phone ("" when none)
     * @param phoneFromPage true when the phone's key was copied from the page (not pasted in Jarvis setup)
     */
    static PageSync pageSync(String pageKey, boolean pageChanged, String phoneKey, boolean phoneFromPage) {
        String page = pageKey == null ? "" : pageKey.trim(), phone = phoneKey == null ? "" : phoneKey.trim();
        // Removed on the page: forget the copy, but never a key the user pasted in Jarvis setup.
        if (page.isEmpty()) return phoneFromPage && !phone.isEmpty() ? PageSync.CLEAR_PHONE : PageSync.NONE;
        // Typed on the page since last time: the phone takes it. Unchanged: a key pasted in setup since then stays.
        return pageChanged ? PageSync.SAVE : PageSync.NONE;
    }

    /** A one-way fingerprint of a key, to notice when the page's key changes without storing the key twice. */
    static String fingerprint(String key) {
        if (key == null || key.trim().isEmpty()) return "";
        try {
            byte[] h = java.security.MessageDigest.getInstance("SHA-256").digest(key.trim().getBytes(java.nio.charset.StandardCharsets.UTF_8));
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < 8; i++) b.append(String.format(java.util.Locale.ROOT, "%02x", h[i]));
            return b.toString();
        } catch (java.security.NoSuchAlgorithmException e) { return String.valueOf(key.trim().hashCode()); }
    }
}
