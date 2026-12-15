package com.growthos.jarvis;

import android.content.SharedPreferences;

/** Runs the {@link FunVoice} commands for {@link EverydayJobs}: stopwatch, countdown, "what did I ask last", pick a number. */
final class FunVoiceJobs {
    private FunVoiceJobs() { }

    static final String KEY_SW_START = "fun_stopwatch_start", KEY_SW_STOPPED = "fun_stopwatch_stopped";

    static void run(WakeWordService s, String heard, String target, String message, Runnable done) {
        String what = target.substring(4);
        SharedPreferences p = WakeWordService.prefs(s);
        if (what.startsWith("sw:")) {
            String action = what.substring(3);
            String[] r = FunVoice.stopwatch(action, p.getLong(KEY_SW_START, 0), p.getLong(KEY_SW_STOPPED, 0), System.currentTimeMillis());
            p.edit().putLong(KEY_SW_START, Long.parseLong(r[1])).putLong(KEY_SW_STOPPED, Long.parseLong(r[2])).apply();
            s.remember(heard, "stopwatch " + action);
            s.say(r[0], done);
            return;
        }
        if (what.startsWith("timer:")) { // the Clock app shows the name when it rings
            final int secs = Integer.parseInt(what.substring(6));
            final String label = message;
            TimerLeft.remember(s, heard, "timer " + FunVoice.length(secs)); // same log line as any timer, for "time left"
            s.say("Timer for " + FunVoice.length(secs) + " for " + label + ", Boss.", () -> {
                AppOpener.open(s, PhoneActions.timer(secs).putExtra(android.provider.AlarmClock.EXTRA_MESSAGE, label));
                done.run();
            });
            return;
        }
        if (what.startsWith("countdown:")) {
            int from = Integer.parseInt(what.substring(10));
            s.remember(heard, "countdown from " + from);
            s.say(FunVoice.countdown(from), done);
            return;
        }
        if (what.equals("last_asked")) {
            // What was said before can be private (a message's words): not read out to whoever holds a locked phone.
            if (s.phoneLocked()) { s.remember(heard, "last asked: phone locked"); s.say("Boss, please unlock the phone first and I'll tell you.", done); return; }
            String r = FunVoice.lastAsked(p.getString(WakeWordService.KEY_COMMAND_LOG, ""));
            s.remember(heard, "last asked");
            s.say(r, done);
            return;
        }
        if (what.startsWith("number:")) {
            String r = Quick.play(what, new java.util.Random());
            s.remember(heard, r);
            s.say(r, done);
            return;
        }
        s.say("Sorry Boss, I didn't get that.", done);
    }
}
