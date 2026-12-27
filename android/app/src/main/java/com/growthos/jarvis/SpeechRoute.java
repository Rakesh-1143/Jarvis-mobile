package com.growthos.jarvis;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.SystemClock;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Which of the phone's two speech engines hears the next command: Google's online one, or the one on the phone itself. With
 * internet it is the online one. On a moto g31 it got whole sentences word for word, while the other one made "one is the date
 * today" of "what is the date today" and "now" of "volume up". When the online one comes back empty, the owner says the command
 * again and the one on the phone hears it that once. Only after several misses in a row right after "Hey Jarvis" is it used for
 * longer, a few minutes at most. Its words don't count as a success, since wrong ones can't be told from right ones.
 * Without internet, and for the spoken unlock password, it is always the one on the phone.
 * The last listens are kept for Jarvis setup and the report: engine, result and time, never the words.
 */
final class SpeechRoute {
    private SpeechRoute() { }

    static final String KEY_LISTENS = "listen_log";
    static final int MAX_LISTENS = 30;

    /** After a network error of the online engine the next listens don't try it again for this long. */
    static final long NO_NETWORK_MS = 60_000;
    private static volatile long noNetworkUntil;
    private static final Online online = new Online();

    /** What a listen is for. */
    enum For {
        /** A command right after "Hey Jarvis", or an answer to Jarvis. */ COMMAND,
        /** The same command, said again because the last listen came back empty. */ AGAIN,
        /** An open listen without "Hey Jarvis": the sounds of the room come back empty there with any engine. */ FOLLOW_UP,
        /** The microphone on Jarvis's page: tapped again after an empty listen, or listening on by itself in its voice chat. */ PAGE,
        /** The spoken unlock password: it never leaves the phone. */ SECRET
    }

    /** One listen: its engine, the app that runs it, and when it began. */
    static final class Listen {
        final boolean onPhone; final For what; final String app; final long at = SystemClock.elapsedRealtime();
        Listen(boolean onPhone, For what, String app) { this.onPhone = onPhone; this.what = what; this.app = app; }

        String engine() { return onPhone ? "on the phone" : "online"; }
        long ms() { return SystemClock.elapsedRealtime() - at; }
    }

    /** Picks the engine for the next listen and asks for it. */
    static Listen start(Context c, Intent i, ComponentName app, For what) {
        long now = SystemClock.elapsedRealtime();
        boolean onPhone = what == For.SECRET || !GeminiClient.online(c) || now < noNetworkUntil || online.rests(what, now);
        i.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, onPhone);
        return new Listen(onPhone, what, app == null ? "default" : app.getPackageName());
    }

    /** Words came. b = the engine's answer, which may say how sure it is of them. */
    static void words(Context c, Listen l, String words, Bundle b) {
        int n = words.trim().split("\\s+").length;
        float[] sure = b == null ? null : b.getFloatArray(SpeechRecognizer.CONFIDENCE_SCORES);
        ended(c, l, true, n + (n == 1 ? " word" : " words") + (sure == null || sure.length == 0 || sure[0] <= 0 ? "" : " (" + Math.round(sure[0] * 100) + "% sure)"));
    }

    /** No words. voice = the engine heard somebody talk: then it is the engine's fault, a quiet room isn't. */
    static void nothing(Context c, Listen l, boolean voice, String why) { ended(c, l, voice ? Boolean.FALSE : null, "nothing (" + why + (voice ? ", heard a voice)" : ")")); }

    /** A command heard live ({@link LiveEars}): only how many words and how fast. */
    static void live(Context c, String words, String how) {
        int n = words.isEmpty() ? 0 : words.trim().split("\\s+").length;
        note(c, "live: " + n + (n == 1 ? " word, " : " words, ") + how);
    }

    /** The online engine has no connection: true when the one on the phone should hear this command instead, now and for a minute. */
    static boolean noNetwork(Listen l) {
        if (l.onPhone) return false;
        noNetworkUntil = SystemClock.elapsedRealtime() + NO_NETWORK_MS;
        return true;
    }

    private static synchronized void ended(Context c, Listen l, Boolean heard, String result) {
        note(c, l.engine() + ": " + result + String.format(Locale.ROOT, " in %.1f s, ", l.ms() / 1000f) + l.app);
        if (heard != null) online.result(l.onPhone, heard, l.what, SystemClock.elapsedRealtime());
    }

    private static synchronized void note(Context c, String listen) {
        SharedPreferences p = WakeWordService.prefs(c);
        String line = new SimpleDateFormat("HH:mm:ss", Locale.ROOT).format(new Date()) + " " + listen;
        p.edit().putString(KEY_LISTENS, CommandLog.push(p.getString(KEY_LISTENS, ""), line, MAX_LISTENS)).apply();
        CommandLog.logcat("listen " + line);
    }

    // ---- Plain Java (SpeechRouteTest) ----

    /** How the online engine did on the last listens. Nothing of it is saved: it always gets a new chance. */
    static final class Online {
        /** This many misses in a row right after "Hey Jarvis", and the engine on the phone is used for a few minutes. */
        static final int MISSES = 3;
        static final long REST_MS = 3 * 60_000;
        private int misses;
        private long restsUntil;
        private boolean missed;

        /** The next listen is for the engine on the phone. */
        synchronized boolean rests(For next, long now) { return now < restsUntil || (next == For.AGAIN || next == For.PAGE) && missed; }

        synchronized void result(boolean onPhone, boolean words, For what, long now) {
            if (what == For.SECRET) return;
            missed = !onPhone && !words;
            if (onPhone) { if (!words) restsUntil = 0; } // it hears nothing either: back to the online one
            else if (words) { misses = 0; restsUntil = 0; }
            else if ((what == For.COMMAND || what == For.AGAIN) && ++misses >= MISSES) restsUntil = now + REST_MS;
        }
    }

    /** "live 9 heard, online 12 of 14 heard, on the phone 0 of 5", from the kept listens; quiet rooms don't count. Null when there are none. */
    static String summary(String listens) {
        int[] heard = new int[2], all = new int[2];
        int live = 0;
        for (String l : listens.split("\n")) {
            if (l.contains(" live: ")) live++;
            int e = l.contains(" online: ") ? 0 : l.contains(" on the phone: ") ? 1 : -1;
            boolean words = l.matches(".*: \\d+ words? (?:\\(\\d+% sure\\) )?in .*");
            if (e < 0 || !words && !l.contains("heard a voice")) continue;
            all[e]++;
            if (words) heard[e]++;
        }
        if (all[0] + all[1] + live == 0) return null;
        String online = all[0] == 0 ? "" : "online " + heard[0] + " of " + all[0] + " heard", phone = all[1] == 0 ? "" : "on the phone " + heard[1] + " of " + all[1] + " heard";
        java.util.StringJoiner out = new java.util.StringJoiner(", ");
        if (live > 0) out.add("live " + live + " heard");
        if (!online.isEmpty()) out.add(online);
        if (!phone.isEmpty()) out.add(phone);
        return out.toString();
    }
}
