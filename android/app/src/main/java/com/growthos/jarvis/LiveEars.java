package com.growthos.jarvis;

import android.content.Context;
import android.os.SystemClock;
import java.util.ArrayList;
import java.util.List;

/**
 * "Live listening": hearing commands with Google's real-time speech service and the owner's own Gemini key (it is part of
 * the key's free tier). The words come back while the owner speaks, English, Hindi and Telugu mixed, and the command is
 * over within a second. {@link LiveHearing} says what is sent and when.
 *
 * It is never used for the spoken unlock password, in a call, without internet, or when the owner turned it off or chose
 * fast listening for every command in Jarvis setup. When it can't be used, everything works as without it.
 */
final class LiveEars {
    private LiveEars() { }

    static final String KEY_ON = "live_ears_on";
    /** Words to expect at most (Google: best with up to 100). */
    static final int MAX_NAMES = 80;

    private static final LiveRest rest = new LiveRest();
    /** Which of {@link LiveLine#MODELS} this key can use, and whether the service refused the extra settings. */
    private static volatile int model;
    private static volatile boolean plain;
    /** The key, its fingerprint, and what it was read from, so it isn't decrypted again for every command. In memory only. */
    private static String seen = "", key = "", print = "";

    static boolean on(Context c) { return WakeWordService.prefs(c).getBoolean(KEY_ON, true); }

    static void setOn(Context c, boolean on) { WakeWordService.prefs(c).edit().putBoolean(KEY_ON, on).apply(); }

    /** The owner's Gemini key, whichever AI answers questions, or "". */
    static synchronized String key(Context c) {
        boolean inUse = AiProvider.currentProvider(c) == AiProvider.GEMINI && GeminiClient.hasKey(c);
        String now = inUse ? GeminiClient.getKey(c) : GeminiClient.sealedKeyFor(c, AiProvider.GEMINI);
        if (now.equals(seen)) return key;
        key = inUse ? now : NextKey.key(c, AiProvider.GEMINI);
        if (!AiKeys.looksValid(key)) key = ""; // other letters can't be sent, and an error about them would show the key
        seen = now;
        print = AiKeys.fingerprint(key);
        return key;
    }

    /** That key's fingerprint, for {@link LiveRest}. */
    static synchronized String print(Context c) {
        key(c);
        return print;
    }

    /** True when live listening is switched on, has a Gemini key that works, and sound may leave the phone. */
    static boolean usable(Context c) { return on(c) && !phoneOnly(c) && !key(c).isEmpty() && rest.resting(print, SystemClock.elapsedRealtime()) == null; }

    /** True when live listening can hear a command now. */
    static boolean ready(Context c) { return usable(c) && GeminiClient.online(c); }

    private static boolean warm;

    /** Gets the key and the connection code ready in the background, once, so the first command doesn't wait for them. */
    static synchronized void warmUp(Context c) {
        if (warm || !on(c) || !GeminiClient.hasKey(c)) return;
        warm = true;
        final Context app = c.getApplicationContext();
        Speed.AI.execute(() -> { if (!key(app).isEmpty()) LiveSocket.warmUp(); });
    }

    /** The ears for one command. Audio thread. */
    static LiveHearing open(WakeWordService s, VoiceLevel level, LiveHearing.For what) { return new LiveHearing(service(s), level, what, SystemClock::elapsedRealtime); }

    /** The ears for live typing. Audio thread. */
    static TypingEars typing(WakeWordService s, VoiceLevel level, TypingEars.Page page) { return new TypingEars(() -> service(s), level, page, SystemClock::elapsedRealtime); }

    /** Google's service, for one command or sentence. */
    private static LiveHearing.Exchange service(WakeWordService s) {
        final String k = key(s), p = print;
        final List<String> names = names(s.launcherApps());
        return new LiveHearing.Exchange() {
            private boolean again;
            @Override public LiveHearing.Line open() { return new LiveLine(k, LiveLine.MODELS[model], plain ? null : names); }
            @Override public boolean failed(LiveHearing.Why why, boolean more) {
                if (more && why == LiveHearing.Why.NOT_SERVED && model + 1 < LiveLine.MODELS.length) { model++; return true; }
                if (more && why == LiveHearing.Why.REFUSED && !plain) { plain = true; return true; }
                if (more && !again && (why == LiveHearing.Why.DROPPED || why == LiveHearing.Why.NO_CONNECTION)) { again = true; return true; }
                rest.failed(why, p, SystemClock.elapsedRealtime());
                return false;
            }
            @Override public void worked() { rest.worked(); }
        };
    }

    /** Words the service should expect: the name and the apps on this phone, never a bank's or a person's name. */
    static List<String> names(List<AppMatcher.App> apps) {
        List<String> out = new ArrayList<>();
        out.add("Jarvis");
        out.add("Hey Jarvis");
        for (AppMatcher.App a : apps) if (out.size() < MAX_NAMES && a.label != null && !a.label.trim().isEmpty() && !WhatsAppSender.blocked(a.packageName) && !out.contains(a.label.trim())) out.add(a.label.trim());
        return out;
    }

    /** The owner chose "Use fast listening for every command": no sound leaves the phone. */
    static boolean phoneOnly(Context c) { return FastEars.on(c) && WakeWordService.prefs(c).getBoolean(EarsChoice.KEY_ALWAYS_FAST, false); }

    /** For Jarvis setup: how live listening is doing now. */
    static String status(Context c) {
        if (!on(c)) return "Off";
        if (phoneOnly(c)) return "Not used, as fast listening hears everything on the phone";
        if (key(c).isEmpty()) return "Needs a Gemini key (free, under \"AI service and key\")";
        LiveHearing.Why why = rest.resting(print, SystemClock.elapsedRealtime());
        return why == null ? "On" + (GeminiClient.online(c) ? "" : " · no internet now, so your phone's own speech engine hears you") : "Resting: " + reason(why) + ". Until then your phone's own speech engine hears you";
    }

    /** Why it can't be used, for people. */
    static String reason(LiveHearing.Why why) {
        switch (why) {
            case BAD_KEY: return "Google refused the Gemini key";
            case UNVERIFIED: return AiKeys.VERIFY;
            case LIMIT: return "the free limit of the Gemini key is used up for now";
            case NOT_SERVED: return "Google doesn't offer it for this Gemini key";
            case REFUSED: return "Google didn't accept the request";
            case SLOW: return "the internet is too slow";
            case NO_SPEAKER: return "the phone has no speaker free for it";
            case SILENT: return "Google hears you but sends no translation";
            default: return "no connection to Google";
        }
    }
}
