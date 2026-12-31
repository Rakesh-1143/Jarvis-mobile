package com.growthos.jarvis;

import android.app.AlarmManager;
import android.content.Context;

/** Runs the {@link Daily12} answers for {@link EverydayJobs}: good night, time to the next alarm, examples. Reads only. */
final class Daily12Jobs {
    private Daily12Jobs() { }

    static void run(WakeWordService s, String heard, String target, Runnable done) {
        String what = target.substring(8);
        if (what.equals("here")) { s.say(Daily12.HERE_ANSWER, done); return; }
        if (what.equals("examples")) { s.remember(heard, "examples"); s.say(Daily12.EXAMPLES_ANSWER, done); return; }
        if (what.startsWith("wish:")) { s.remember(heard, "wished back"); s.say(what.substring(5) + " to you too, Boss!", done); return; }
        long at = nextAlarm(s), now = System.currentTimeMillis();
        if (what.equals("night")) { s.remember(heard, "good night"); s.say(Daily12.night(at, now), done); return; }
        if (what.equals("sleep")) { s.remember(heard, "hours of sleep"); s.say(Daily12.sleep(at, now), done); return; }
        if (what.equals("alarm_in")) { s.remember(heard, "next alarm"); s.say(Daily12.alarmIn(at, now), done); return; }
        s.say("Sorry Boss, I didn't get that.", done);
    }

    /** When the clock app's next alarm rings, as Android reports it (no permission needed); 0 when none is set. */
    static long nextAlarm(Context c) {
        try {
            AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
            AlarmManager.AlarmClockInfo a = am == null ? null : am.getNextAlarmClock();
            return a == null ? 0 : a.getTriggerTime();
        } catch (RuntimeException e) {
            ErrorLog.ignored("Daily12Jobs.nextAlarm", e);
            return 0;
        }
    }
}
