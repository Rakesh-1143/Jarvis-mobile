package com.growthos.jarvis;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.speech.RecognizerIntent;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Which of the phone's two speech engines hears the next command: Google's online one, or the one on the phone itself. On a
 * moto g31 each of them came back empty again and again although a voice was heard: first the online one, later the one on the
 * phone (nine sentences of nine, while Google's own search heard them). So neither is fixed. With internet the online one is
 * asked first; the one that comes back empty makes way for the other, and the one that gives words is kept. Without internet,
 * and for the spoken unlock password, it is always the one on the phone.
 * The last listens are kept for Jarvis setup and the report: engine, result and time, never the words.
 */
final class SpeechRoute {
    private SpeechRoute() { }

    static final String KEY_SCORE = "speech_engines", KEY_LISTENS = "listen_log";
    static final int MAX_LISTENS = 30;

    /** After a network error of the online engine the next listens don't try it again for this long. */
    static final long NO_NETWORK_MS = 60_000;
    private static volatile long noNetworkUntil;

    /** One listen: its engine, the app that runs it, and when it began. */
    static final class Listen {
        final boolean onPhone, secret; final String app; final long at = SystemClock.elapsedRealtime();
        Listen(boolean onPhone, boolean secret, String app) { this.onPhone = onPhone; this.secret = secret; this.app = app; }

        String engine() { return onPhone ? "on the phone" : "online"; }
        long ms() { return SystemClock.elapsedRealtime() - at; }
    }

    /** Picks the engine for the next listen and asks for it. secret = the spoken password: it stays on the phone. */
    static Listen start(Context c, Intent i, ComponentName app, boolean secret) {
        boolean onPhone = secret || !GeminiClient.online(c) || SystemClock.elapsedRealtime() < noNetworkUntil || Score.read(WakeWordService.prefs(c).getString(KEY_SCORE, "")).phoneNext();
        i.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, onPhone);
        return new Listen(onPhone, secret, app == null ? "default" : app.getPackageName());
    }

    /** Words came. */
    static void words(Context c, Listen l, String words) {
        int n = words.trim().split("\\s+").length;
        ended(c, l, true, n + (n == 1 ? " word" : " words"));
    }

    /** No words. voice = the engine heard somebody talk: then it is the engine's fault, a quiet room isn't. */
    static void nothing(Context c, Listen l, boolean voice, String why) { ended(c, l, voice ? Boolean.FALSE : null, "nothing (" + why + (voice ? ", heard a voice)" : ")")); }

    /** The online engine has no connection: true when the one on the phone should hear this command instead, now and for a minute. */
    static boolean noNetwork(Listen l) {
        if (l.onPhone) return false;
        noNetworkUntil = SystemClock.elapsedRealtime() + NO_NETWORK_MS;
        return true;
    }

    private static synchronized void ended(Context c, Listen l, Boolean heard, String result) {
        SharedPreferences p = WakeWordService.prefs(c);
        String line = new SimpleDateFormat("HH:mm:ss", Locale.ROOT).format(new Date()) + " " + l.engine() + ": " + result + String.format(Locale.ROOT, " in %.1f s, ", l.ms() / 1000f) + l.app;
        SharedPreferences.Editor e = p.edit().putString(KEY_LISTENS, CommandLog.push(p.getString(KEY_LISTENS, ""), line, MAX_LISTENS));
        if (heard != null && !l.secret) {
            Score s = Score.read(p.getString(KEY_SCORE, ""));
            s.result(l.onPhone, heard);
            e.putString(KEY_SCORE, s.keep());
        }
        e.apply();
        CommandLog.logcat("listen " + line);
    }

    // ---- Plain Java (SpeechRouteTest) ----

    /**
     * How often each engine gave words lately, from 0 to 1, the newest listens counting most. An engine nothing is known about
     * gets the benefit of the doubt, the online one a little more. So one empty result makes the next listen use the other
     * engine, unless that one is already known to be worse.
     */
    static final class Score {
        static final float LEAST = 0.05f, NEWEST = 0.3f;
        float online = 0.75f, phone = 0.6f;
        /** The last listen was on the phone. */
        boolean last;

        /** The next listen is better done on the phone. Equally bad: in turns. */
        boolean phoneNext() { return phone == online ? !last : phone > online; }

        void result(boolean onPhone, boolean words) {
            float now = Math.max(LEAST, (onPhone ? phone : online) * (1 - NEWEST) + (words ? NEWEST : 0));
            if (onPhone) phone = now; else online = now;
            last = onPhone;
        }

        String keep() { return online + " " + phone + " " + last; }

        static Score read(String kept) {
            Score s = new Score();
            String[] f = kept == null ? new String[0] : kept.split(" ");
            if (f.length != 3) return s;
            try { s.online = Float.parseFloat(f[0]); s.phone = Float.parseFloat(f[1]); s.last = Boolean.parseBoolean(f[2]); } catch (NumberFormatException e) { return new Score(); }
            return s;
        }
    }

    /** "online 12 of 14 heard, on the phone 0 of 5", from the kept listens; quiet rooms don't count. Null when there are none. */
    static String summary(String listens) {
        int[] heard = new int[2], all = new int[2];
        for (String l : listens.split("\n")) {
            int e = l.contains(" online: ") ? 0 : l.contains(" on the phone: ") ? 1 : -1;
            boolean words = l.matches(".*: \\d+ words? in .*");
            if (e < 0 || !words && !l.contains("heard a voice")) continue;
            all[e]++;
            if (words) heard[e]++;
        }
        if (all[0] + all[1] == 0) return null;
        String online = all[0] == 0 ? "" : "online " + heard[0] + " of " + all[0] + " heard", phone = all[1] == 0 ? "" : "on the phone " + heard[1] + " of " + all[1] + " heard";
        return online + (online.isEmpty() || phone.isEmpty() ? "" : ", ") + phone;
    }
}
