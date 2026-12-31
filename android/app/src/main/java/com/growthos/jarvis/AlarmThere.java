package com.growthos.jarvis;

import android.content.SharedPreferences;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.function.BooleanSupplier;

/**
 * Sets an alarm and sees to it that it is there. The Clock app takes one request at a time: while it was still busy with the
 * one before (it takes seconds when it has to start first), a new alarm was lost without a word, although Jarvis had said that
 * it was set. Android names only the phone's next alarm, but that is enough: when none is set, or the next one rings later than
 * the new one should, the new one is missing. Then it is set once more, and if that doesn't help either, Jarvis says so.
 */
final class AlarmThere {
    private AlarmThere() { }

    /** How long the Clock app gets each time. */
    private static final long WAIT_MS = 5000;
    /** 1: this phone's Clock app tells Android its alarms, so a missing one is really missing; -1: it didn't show the one alarm that was set; 0: not known yet. */
    private static final String KEY_TELLS = "clock_tells";

    /** Says words and sets an alarm for hhmm, once or on the days of repeat ({@link AlarmDays}); the turn ends when it is there. */
    static void set(WakeWordService s, String words, String hhmm, String repeat) {
        LocalDateTime at = rings(hhmm, AlarmDays.of(repeat), LocalDateTime.now());
        tells(s);
        Runnable set = () -> AppOpener.open(s, PhoneActions.alarm(at.getHour(), at.getMinute(), repeat));
        QuickAct.act(s, words, set, () -> check(s, at, set, s::endInteraction));
    }

    /** Then runs done: at once when the new alarm is there, else after it was set again. */
    static void check(WakeWordService s, LocalDateTime at, Runnable setAgain, Runnable done) {
        BooleanSupplier there = () -> !missing(Extras.nextAlarmAt(s), at, LocalDateTime.now());
        if (tells(s) < 0 || there.getAsBoolean()) { done.run(); return; }
        int turn = s.turn;
        WaitUntil.then(s.main, WAIT_MS, there, () -> {
            if (turn != s.turn) return; // something else was asked meanwhile, "cancel it" perhaps
            int known = tells(s);
            if (there.getAsBoolean()) { done.run(); return; }
            if (known == 0) { WakeWordService.prefs(s).edit().putInt(KEY_TELLS, -1).apply(); done.run(); return; }
            setAgain.run();
            WaitUntil.then(s.main, WAIT_MS, there, () -> {
                if (turn != s.turn) return;
                if (there.getAsBoolean()) { done.run(); return; }
                s.lastResult = "alarm not taken by the Clock app";
                AppOpener.open(s, new android.content.Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS));
                s.say("Boss, the Clock app didn't take the " + DailyBriefing.spokenTime(at.getHour(), at.getMinute()) + " alarm. I've opened it, please set it there.", done);
            });
        });
    }

    /** What is known about {@link #KEY_TELLS}. Also asked before a change, as no alarm may be left after it. */
    static int tells(WakeWordService s) {
        SharedPreferences p = WakeWordService.prefs(s);
        int known = p.getInt(KEY_TELLS, 0);
        if (known != 1 && Extras.nextAlarmAt(s) != null) p.edit().putInt(KEY_TELLS, known = 1).apply();
        return known;
    }

    /** Is the alarm that rings at this time not set? next: the phone's next alarm, or null. Once it has rung there is nothing to look for. Plain Java (unit-tested). */
    static boolean missing(LocalDateTime next, LocalDateTime at, LocalDateTime now) { return now.isBefore(at) && (next == null || next.isAfter(at)); }

    /** When an alarm for this time rings first, on these days of the clock app (1 = Sunday; null: any day). Plain Java (unit-tested). */
    static LocalDateTime rings(String hhmm, int[] days, LocalDateTime now) {
        LocalDateTime at = now.toLocalDate().atTime(LocalTime.parse(hhmm));
        while (!at.isAfter(now) || days != null && !on(days, at.getDayOfWeek().getValue() % 7 + 1)) at = at.plusDays(1);
        return at;
    }

    private static boolean on(int[] days, int day) {
        for (int d : days) if (d == day) return true;
        return false;
    }
}
