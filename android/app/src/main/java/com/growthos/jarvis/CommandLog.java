package com.growthos.jarvis;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * The last {@link #MAX} commands and what Jarvis did, newest first: {@code 10:32 "heard" -> result}. A command that failed also
 * says why and which app was on screen ("… [FAILED: the screen step didn't work; on com.whatsapp]"). It stays on the phone:
 * Jarvis setup shows it, "Copy report" copies it, and "clear history" empties it.
 * What the microphone did (nothing heard, an error of the speech recognizer) has a short list of its own, so it never pushes a
 * command out. logcat ("adb logcat -s Jarvis") gets only the reasons, never the words: they can be a private message.
 */
final class CommandLog {
    private CommandLog() { }

    static final int MAX = 50, MAX_EVENTS = 12, MAX_LINE = 400;
    /** The events list, and today's count of listens that heard nothing ("2026-12-26 14"). */
    static final String KEY_EVENTS = "event_log", KEY_UNHEARD = "unheard_today";
    private static final String FAILED = " [FAILED: ";

    /** heard = the words (already without a spoken password), "" for an event that is no command. */
    static synchronized void add(Context c, String heard, String result) {
        SharedPreferences p = WakeWordService.prefs(c);
        Date now = new Date();
        String time = new SimpleDateFormat("HH:mm", Locale.ROOT).format(now);
        if (heard == null || heard.isEmpty()) {
            SharedPreferences.Editor e = p.edit().putString(KEY_EVENTS, push(p.getString(KEY_EVENTS, ""), line(time, "(nothing)", result, ""), MAX_EVENTS));
            if (unheard(result)) e.putString(KEY_UNHEARD, count(p.getString(KEY_UNHEARD, ""), new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(now)));
            e.apply();
            return;
        }
        String why = why(result), app = why == null ? null : WhatsAppSender.foregroundApp();
        String note = why == null ? "" : FAILED + why + (app == null ? "" : "; on " + app) + "]";
        p.edit().putString(WakeWordService.KEY_LAST_COMMAND, heard).putString(WakeWordService.KEY_COMMAND_LOG, push(p.getString(WakeWordService.KEY_COMMAND_LOG, ""), line(time, heard, result, note), MAX)).apply();
        if (why != null) logcat("command failed: " + why + (app == null ? "" : "; on " + app));
    }

    static void logcat(String what) {
        try { Log.i(ErrorLog.TAG, what); } catch (Throwable stubOnly) { /* JVM unit tests: android.util.Log is not available */ }
    }

    static synchronized void clear(Context c) {
        WakeWordService.prefs(c).edit().remove(WakeWordService.KEY_COMMAND_LOG).remove(WakeWordService.KEY_LAST_COMMAND).remove(KEY_EVENTS).remove(SpeechRoute.KEY_LISTENS).apply();
    }

    // ---- Plain Java (CommandLogTest) ----

    /** One line; the note is never cut off, a long result is. */
    static String line(String time, String heard, String result, String note) {
        String r = result == null ? "" : result, l = time + " \"" + heard + "\" -> " + r;
        l = l.replaceAll("[\\r\\n]+", " ");
        int room = MAX_LINE - note.length();
        return (l.length() > room ? l.substring(0, room - 1) + "…" : l) + note;
    }

    /** The list with the line in front, at most max long. */
    static String push(String log, String line, int max) {
        StringBuilder b = new StringBuilder(line);
        String[] old = log == null || log.isEmpty() ? new String[0] : log.split("\n");
        for (int i = 0; i < Math.min(max - 1, old.length); i++) b.append('\n').append(old[i]);
        return b.toString();
    }

    /** The newest n lines. */
    static String newest(String log, int n) {
        String[] l = log.split("\n");
        return l.length <= n ? log : String.join("\n", java.util.Arrays.copyOf(l, n));
    }

    /** The commands that failed, newest first. */
    static List<String> failed(String log) {
        List<String> out = new ArrayList<>();
        if (log != null) for (String l : log.split("\n")) if (l.contains(FAILED)) out.add(l);
        return out;
    }

    private static final Pattern UNHEARD = Pattern.compile("speech miss|heard nothing|no answer from speech recognizer");

    static boolean unheard(String result) { return result != null && UNHEARD.matcher(result).find(); }

    /** "2026-12-26 14" with one more; another day starts from one. */
    static String count(String was, String today) {
        int n = 0;
        if (was != null && was.startsWith(today + " ")) try { n = Integer.parseInt(was.substring(today.length() + 1)); } catch (NumberFormatException e) { n = 0; }
        return today + " " + (n + 1);
    }

    /** How many listens heard nothing today, from {@link #KEY_UNHEARD}. */
    static int countToday(String kept) {
        String today = new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(new Date());
        return kept == null || !kept.startsWith(today + " ") ? 0 : Integer.parseInt(kept.substring(today.length() + 1));
    }

    /** What failed, from the start or a known part of the result; the first that fits counts. */
    private static final String[][] WHY = {
            {"control (?:is )?off\\b", "Jarvis control is off"},
            {"^brain unavailable", "the AI didn't answer"},
            {"\\boffline\\b|no internet", "no internet"},
            {"^not a known command \\(no ai key", "not a known command, and no AI key is saved"},
            {"^not a known command|^not understood|^nothing understood|^brain gave invalid step|^still unclear|^missing part not given|^no clear answer", "not understood"},
            {"^app not |^no app called|not installed|\\bno (?:food |grocery )?app\\b", "app not found"},
            {"^contact n|\\bno contact\\b|^chat not found|^no whatsapp chat|^not found", "person or chat not found"},
            {"^not on screen", "not found on the screen"},
            {"^ignored", "ignored"},
            {"phone (?:is )?locked|lock screen", "the phone is locked"},
            {"not allowed|needs access|access off|reading is off|permission", "not allowed on this phone"},
            {"\\bcould ?n[o']t\\b|\\bcould not\\b|can't scroll|(?:did ?n[o']t|did not) (?:move|open|come)|^nothing called|^no item|not tapped|not found\\b|\\bfailed\\b|too slow", "the step didn't work"}};
    private static final Pattern[] WHY_P = new Pattern[WHY.length];
    static { for (int i = 0; i < WHY.length; i++) WHY_P[i] = Pattern.compile(WHY[i][0]); }

    /** Why a command failed, or null when it worked or the owner said no to it. */
    static String why(String result) {
        String r = result == null ? "" : result.toLowerCase(Locale.ROOT);
        if (r.startsWith("understood as ")) return null; // the plan with the owner's own words in it; what came of it has its own line
        for (int i = 0; i < WHY.length; i++) if (WHY_P[i].matcher(r).find()) return WHY[i][1];
        return null;
    }
}
