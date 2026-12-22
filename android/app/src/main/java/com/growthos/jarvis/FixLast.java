package com.growthos.jarvis;

import android.content.Context;
import android.media.AudioManager;
import android.os.SystemClock;
import android.provider.Settings;
import java.util.Collections;
import java.util.List;

/**
 * The phone side of {@link Refer}: follow-ups about what Jarvis just did ("not clock, Claude", "no, call Rahul Sharma
 * not Rahul Kumar", "wapas karo", "thoda aur", "also message Priya", "the other one"). Called from
 * {@link Conversation#handleCommand} before the words go anywhere else; also keeps the level a volume or brightness
 * had before Jarvis set it (for "undo"), the last "which one" answer, and the contact the owner said they meant.
 * Every call or message still goes through the usual "Call X, Boss?" / "Send it, Boss?"; a call in progress is never
 * ended without asking.
 */
final class FixLast {
    private final WakeWordService s;

    FixLast(WakeWordService s) { this.s = s; }

    private static final String KEY_NAMES = "followup_names";

    // The last "which one" question (contacts or apps) and the answer, for "the other one".
    private static List<String> offered;
    private static int picked = -1;
    private static long offeredAt;

    /** Notes the choices of a "which one" question and which was picked. */
    static synchronized void chose(List<String> labels, int pick) {
        offered = labels == null ? null : new java.util.ArrayList<>(labels);
        picked = pick;
        offeredAt = SystemClock.elapsedRealtime();
    }

    // The level before the last VOLUME_SET / BRIGHTNESS change, for "undo".
    private static VoiceCommand levelFor;
    private static String levelBefore;

    /** Before a volume or brightness is set: keeps the level it had, so "undo" / "wapas karo" can put it back. */
    static synchronized void before(Context c, VoiceCommand cmd) {
        if (cmd == null) return;
        try {
            if (cmd.type == VoiceCommand.Type.VOLUME_SET) {
                AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
                if (am == null) return;
                int max = Math.max(1, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
                levelBefore = String.valueOf(Math.round(am.getStreamVolume(AudioManager.STREAM_MUSIC) * 100f / max));
                levelFor = cmd;
            } else if (cmd.type == VoiceCommand.Type.BRIGHTNESS && cmd.target.startsWith("set:")) {
                android.content.ContentResolver cr = c.getContentResolver();
                boolean auto = Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, 0) == Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC;
                levelBefore = auto ? "auto:on" : "set:" + DeviceControl.brightnessPercent(Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS, 128));
                levelFor = cmd;
            }
        } catch (Exception ex) { ErrorLog.ignored("FixLast.before", ex); } // no level kept: "undo" then says it can't
    }

    /** What "undo" does after {@code last}: its opposite, or the level from before; null when it can't be undone. */
    static synchronized VoiceCommand undo(VoiceCommand last) { return Refer.undo(last, levelFor, levelBefore); }

    /** "call rahul" after the owner corrected "rahul" to Rahul Sharma: Rahul Sharma (still asked first), else the words as said. */
    static String preferredName(Context c, String who) {
        String saved = WakeWordService.prefs(c).getString(KEY_NAMES, "");
        String label = saved.isEmpty() ? null : Refer.nameFor(saved, who);
        if (label == null || !Contacts.allowed(c)) return who;
        for (AppMatcher.App p : Contacts.withNumbers(c)) if (p.label.equals(label)) return label;
        return who;
    }

    /** "Forget what you learned": the contacts the owner said they meant go too (kept apart from Learning). */
    static void forgetNames(Context c) { WakeWordService.prefs(c).edit().remove(KEY_NAMES).apply(); }

    static VoiceCommand preferred(Context c, VoiceCommand m) {
        String who = preferredName(c, m.target);
        return who.equals(m.target) ? m : new VoiceCommand(m.type, who, m.message);
    }

    /** True when the words were a follow-up about the last action and were handled. */
    boolean handle(String text, VoiceCommand c, List<String> guesses) {
        if (c == null) return false; // Refer says which parsed commands can still be a follow-up
        long now = SystemClock.elapsedRealtime();
        VoiceCommand last = now - s.lastActionAt < WakeWordService.LAST_ACTION_MS ? s.lastAction : null;
        if (last == null) return false;
        List<String> choices;
        int pick;
        long sinceOffer;
        synchronized (FixLast.class) { choices = offered; pick = picked; sinceOffer = now - offeredAt; }
        Refer.Fix f = Refer.read(text, c.type, last, now - s.lastActionAt, !s.sessionListen, s.lastOpenSpoken, now - s.lastOpenAt,
                choices, pick, sinceOffer, s.recentPerson());
        if (f == null) return false;
        // Loose words heard without "Hey Jarvis" ("nahi bhai", "and priya") may be people talking: left alone.
        if (f.loose && s.sessionListen && !Refer.clearCorrection(text)) return false;
        switch (f.kind) {
            case APP: {
                if (f.loose && AppMatcher.match(f.words, s.launcherApps()) == null) return false;
                boolean teach = Refer.teachesApp(f, text); // a loose "no, open YouTube" only opens it: nothing learned
                s.remember(text, (teach ? "correction of the app just opened" : "opened after a no") + (f.words.isEmpty() ? "" : ": " + f.words));
                s.session.touch(now);
                s.commands.execute(text, new VoiceCommand(teach ? VoiceCommand.Type.CORRECT : VoiceCommand.Type.OPEN_APP, f.words), Collections.singletonList(text), null, false);
                return true;
            }
            case PERSON: return person(text, last, f.words, f.loose);
            default: {
                VoiceCommand run = f.run;
                if (Refer.needsContact(f, s.sessionListen) && !isContact(run.target)) return false;
                s.remember(text, "about the last " + last.type + ": " + run.type + " " + run.target);
                s.session.touch(now);
                s.commands.execute(text, run, Collections.singletonList(text), null, true);
                return true;
            }
        }
    }

    private boolean isContact(String who) {
        return Contacts.allowed(s) && AppMatcher.matchName(who, Contacts.withNumbers(s)) != null;
    }

    /** "no, call Rahul Sharma not Rahul Kumar": the right person (asked first as always), remembered for the words said. */
    private boolean person(String text, VoiceCommand last, String words, boolean loose) {
        if (!Contacts.allowed(s)) return false;
        List<AppMatcher.App> people = Contacts.withNumbers(s);
        if (words.isEmpty()) {
            s.remember(text, "wrong person: asking who");
            s.session.touch(SystemClock.elapsedRealtime());
            s.say("Sorry Boss. Who did you mean?", () -> s.listen(r -> {
                String w = r.isEmpty() || r.get(0) == null ? "" : r.get(0).trim().replaceFirst("(?i)^(?:call|message|i meant|i said)\\s+", "");
                if (w.isEmpty() || VoiceCommand.isNo(w) || VoiceCommand.parse(w).type == VoiceCommand.Type.CANCEL) { s.remember(text, "correction cancelled"); s.say("Okay Boss.", s::endInteraction); return; }
                if (!person(text, last, w, false)) { s.remember(text, "no contact " + w); s.say("Boss, I couldn't find " + w + " in your contacts.", s::endInteraction); }
            }));
            return true;
        }
        AppMatcher.App right = AppMatcher.matchName(words, people);
        if (right == null) {
            if (loose) return false;
            s.remember(text, "correction: no contact " + words);
            s.say("Boss, I couldn't find " + words + " in your contacts.", s::endInteraction);
            return true;
        }
        AppMatcher.App wrong = AppMatcher.matchName(last.target, people);
        if (wrong != null && wrong.packageName.equals(right.packageName) && wrong.label.equals(right.label)) return false; // the same person
        boolean learned = (!loose || Refer.clearCorrection(text)) && Refer.learnable(last.target, wrong == null ? null : wrong.label, right.label);
        if (learned) {
            android.content.SharedPreferences p = WakeWordService.prefs(s);
            p.edit().putString(KEY_NAMES, Refer.withName(p.getString(KEY_NAMES, ""), last.target, right.label)).apply();
        }
        s.remember(text, "wrong person: " + last.target + " -> " + right.label + (learned ? " (remembered)" : ""));
        s.session.touch(SystemClock.elapsedRealtime());
        final VoiceCommand next = Refer.withTarget(last, right.label);
        final boolean call = last.type != VoiceCommand.Type.SEND_MESSAGE;
        Runnable go = () -> s.commands.execute(text, next, Collections.singletonList(text), null, true);
        if (call && ListenPolicy.inCall(s.audioMode())) {
            // Never hang up by itself: the call may already be going, so the owner decides.
            s.say("Should I end this call, Boss?", () -> s.listen(r -> {
                if (!Recipients.saidYes(r)) { s.remember(text, "call left on"); s.say("Okay Boss, I'll leave the call on.", s::endInteraction); return; }
                String ended = PhoneActions.callControl(s, "end");
                s.remember(text, ended == null ? "call ended for the correction" : "could not end the call: " + ended);
                if (ended != null) { s.say(ended, s::endInteraction); return; }
                s.main.postDelayed(go, 1200);
            }));
            return true;
        }
        s.say("Sorry Boss.", go);
        return true;
    }
}
