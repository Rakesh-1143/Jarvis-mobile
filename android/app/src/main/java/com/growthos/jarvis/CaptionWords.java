package com.growthos.jarvis;

/**
 * What the live caption shows, one event after another: the owner's words while they speak, "Thinking…" while Jarvis works
 * on them, then the sentence it is saying. Plain Java (unit-tested); {@link LiveCaption} draws it.
 */
final class CaptionWords {
    enum Who { NOBODY, LISTENING, OWNER, THINKING, JARVIS }

    static final String LISTENING = "Listening…", THINKING = "Thinking…";
    /** About four lines on a phone: more would cover the app under it. */
    static final int LONGEST = 150;
    /** How long it stays when nothing new comes, so it never hangs on the screen. */
    static final int LISTENING_MS = 8000, OWNER_MS = 6000, THINKING_MS = 12_000, OVER_MS = 1500;

    private Who who = Who.NOBODY;
    /** The owner's words so far. */
    private String words = "";
    /** What Jarvis is saying, how much of it is said (-1 = the voice doesn't tell). */
    private String sentence = "";
    private int said = -1;
    /** The turn is over: what is shown stays a moment to be read, then goes. */
    private boolean over;

    Who who() { return who; }

    /** Jarvis listens for one command. */
    void listening() { set(Who.LISTENING); words = ""; }

    /** Nobody has to say anything now: Jarvis waits for "Hey Jarvis", or for the next command of a conversation. */
    void waiting() {
        if (who == Who.LISTENING || who == Who.THINKING) who = Who.NOBODY;
        over = true;
    }

    /** What a screen may show of the owner's words: without "Hey Jarvis". Null for the spoken password (VoiceUnlockFlow.shown). */
    static String shown(String heard) {
        String own = WakePhrase.command(heard);
        own = (own == null ? heard == null ? "" : heard : own).trim();
        return own.startsWith("(password") ? null : own;
    }

    /** The owner's words so far, or all of them. */
    void heard(String text) {
        String own = shown(text);
        if (own == null) { who = Who.NOBODY; words = ""; return; }
        if (own.isEmpty()) return;
        set(Who.OWNER);
        words = own;
    }

    void thinking() { set(Who.THINKING); }

    /** Jarvis says a sentence; to = where in it the voice is, -1 when it doesn't tell. */
    void saying(String text, int to) {
        if (text == null || text.trim().isEmpty()) return;
        set(Who.JARVIS);
        words = "";
        sentence = text;
        said = Math.min(to, text.length());
    }

    private void set(Who w) { who = w; over = false; }

    /** The words to show; "" for none. */
    String line() {
        switch (who) {
            case LISTENING: return LISTENING;
            case OWNER: return big(newest(words));
            case THINKING: return words.isEmpty() ? THINKING : big(newest(words)) + "\n" + THINKING;
            case JARVIS: return page(sentence, Math.max(0, said))[0];
            default: return "";
        }
    }

    /** How much of {@link #line} is said already: the rest is drawn paler. All of it unless Jarvis is speaking. */
    int saidOfLine() {
        String line = line();
        if (who != Who.JARVIS || said < 0) return line.length();
        return Math.max(0, Math.min(line.length(), said - Integer.parseInt(page(sentence, Math.max(0, said))[1])));
    }

    /** How long to keep showing it unless something new comes. */
    long keepMs() {
        if (over) return who == Who.NOBODY ? 0 : OVER_MS;
        switch (who) {
            case LISTENING: return LISTENING_MS;
            case OWNER: return OWNER_MS;
            case THINKING: return THINKING_MS;
            case JARVIS: return 3000 + 100L * (sentence.length() - Math.max(0, said)); // a slow voice says about 10 letters a second
            default: return 0;
        }
    }

    /** The end of a long text: the words being said now are the last ones. */
    private static String newest(String t) {
        if (t.length() <= LONGEST) return t;
        int from = t.indexOf(' ', t.length() - LONGEST);
        return "…" + t.substring(from < 0 ? t.length() - LONGEST : from + 1);
    }

    /** The part of a long sentence that holds the place at, and where that part starts: {part, start}. */
    private static String[] page(String t, int at) {
        int start = 0;
        while (t.length() - start > LONGEST) {
            int end = t.lastIndexOf(' ', start + LONGEST);
            if (end <= start) end = start + LONGEST;
            if (at <= end) return new String[]{t.substring(start, end) + "…", String.valueOf(start)};
            start = t.charAt(end) == ' ' ? end + 1 : end;
        }
        return new String[]{t.substring(start), String.valueOf(start)};
    }

    private static String big(String t) { return t.isEmpty() ? t : t.substring(0, 1).toUpperCase(java.util.Locale.ROOT) + t.substring(1); }
}
