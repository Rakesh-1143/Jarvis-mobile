package com.growthos.jarvis;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Hearing test: the list of everyday commands, and whether what a speech engine heard means the same command.
 * Both the expected words and the heard words go the same way live speech goes: the wake phrase is taken off
 * ({@link WakePhrase#command}), then {@link VoiceCommand#parse} (which tidies the words first with HeardCleanup).
 * A line passes when the command type and its target match. Plain Java (unit-tested); nothing here runs a command.
 */
final class HearingScore {
    private HearingScore() { }

    /** Everyday commands that only look or change a phone setting. Nothing that sends, posts or pays. */
    static final List<String> DEFAULTS = Arrays.asList(
            "hey Jarvis what is the time",
            "hey Jarvis turn on the torch",
            "hey Jarvis volume up",
            "hey Jarvis open YouTube",
            "hey Jarvis what is the date today",
            "hey Jarvis set an alarm for 6 am",
            "hey Jarvis scroll down",
            "hey Jarvis call amma",
            "hey Jarvis turn off the torch",
            "hey Jarvis how much battery is left",
            "hey Jarvis open WhatsApp",
            "hey Jarvis volume down",
            "hey Jarvis go back",
            "hey Jarvis go home",
            "hey Jarvis turn on wifi");

    static final int MAX_LINES = 30, MAX_CHARS = 120;

    /** The owner's edited list: one command per line, blanks dropped, at most {@link #MAX_LINES}. Empty = the defaults. */
    static List<String> lines(String text) {
        List<String> out = new ArrayList<>();
        if (text != null) for (String l : text.split("\\r?\\n")) {
            String t = l.trim().replaceAll("\\s+", " ");
            if (t.isEmpty()) continue;
            out.add(t.length() > MAX_CHARS ? t.substring(0, MAX_CHARS) : t);
            if (out.size() >= MAX_LINES) break;
        }
        return out.isEmpty() ? new ArrayList<>(DEFAULTS) : out;
    }

    /** The command Jarvis would take from these words, the way live speech is read. */
    static VoiceCommand understand(String said) {
        String t = said == null ? "" : said.trim();
        String cmd = WakePhrase.command(t);
        if (cmd != null) t = cmd; // "" when only "Hey Jarvis" was heard
        if (t.isEmpty()) return new VoiceCommand(VoiceCommand.Type.UNKNOWN, "");
        return VoiceCommand.parse(t);
    }

    /** Lower case letters, digits and single spaces only. */
    static String norm(String s) {
        if (s == null) return "";
        return s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
    }

    /** One line of the test. */
    static final class Verdict {
        final boolean pass;
        final String expected, heard, why;
        Verdict(boolean pass, String expected, String heard, String why) { this.pass = pass; this.expected = expected; this.heard = heard; this.why = why; }
    }

    static String describe(VoiceCommand c) {
        return c.type == VoiceCommand.Type.UNKNOWN ? "not understood" : c.type.name().toLowerCase(Locale.ROOT) + (c.target == null || c.target.isEmpty() ? "" : " " + c.target);
    }

    /**
     * Does heard mean the same command as expected? Same type and same target. A line Jarvis itself can't read
     * (expected parses as UNKNOWN) passes only when the words match.
     */
    static Verdict score(String expected, String heard) {
        if (heard == null || heard.trim().isEmpty()) return new Verdict(false, expected, "", "nothing heard");
        VoiceCommand want = understand(expected), got = understand(heard);
        if (want.type == VoiceCommand.Type.UNKNOWN) {
            String a = norm(afterWake(expected)), b = norm(afterWake(heard));
            boolean same = !a.isEmpty() && a.equals(b);
            return new Verdict(same, expected, heard, same ? "same words (Jarvis has no command for them)" : "Jarvis has no command for this line");
        }
        boolean pass = want.type == got.type && norm(want.target).equals(norm(got.target));
        return new Verdict(pass, expected, heard, pass ? describe(got) : "wanted " + describe(want) + ", got " + describe(got));
    }

    /** The words after the wake phrase (the whole text when there is none). */
    static String afterWake(String s) { String c = WakePhrase.command(s == null ? "" : s); return c == null ? (s == null ? "" : s) : c; }

    static String summary(int passed, int total) { return passed + " of " + total + " understood"; }

    /** The one logcat line scripts/hearing-test.sh waits for. extra may be "" (e.g. " engine=speaker"). */
    static String logLine(int passed, int total, String mode, String extra) {
        return "JARVIS_HEARING passed=" + passed + " total=" + total + " mode=" + mode + (extra == null ? "" : extra);
    }

    /** "rec_01.wav" for line 1. */
    static String fileName(int index) { return String.format(Locale.ROOT, "rec_%02d.wav", index + 1); }
}
