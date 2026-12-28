package com.growthos.jarvis;

import java.util.Calendar;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * "When is the next full moon", "amavasya kab hai", "pournami eppudu", "is it a full moon tonight": worked out on the
 * phone, to a few minutes (Jean Meeus, Astronomical Algorithms, chapter 49). Plain Java (MoonTest).
 */
final class Moon {
    private Moon() { }

    private static final String FULL = "full moon|fullmoon|purnima|poornima|pournami|purnami|punnami", DARK = "new moon|newmoon|no moon|amavasya|amavasai|amavasa|amaavasya";
    private static final Pattern NEXT = Pattern.compile("^(?:(?:when(?:'s|s| is| will be)?|what(?:'s| is)|on which (?:day|date) is|tell me|which day is) )?(?:the |a )?(?:date of (?:the )?)?(?:next |coming |upcoming |this month's )?(?:(" + FULL + ")|(" + DARK + "))(?: day| night| date)?(?: (?:this month|kab|eppudu|kis din|hai|undi|vastundi|ki date|in india|when))*$");
    private static final Pattern TODAY = Pattern.compile("^is (?:it |there |today |tonight )?(?:a |the )?(?:(" + FULL + ")|(" + DARK + "))(?: day| night)?(?: today| tonight| now)?$|^(?:aaj|ee roju|ivala) (?:(" + FULL + ")|(" + DARK + "))(?: hai| aa| undaa)?(?: kya)?$");

    /** {"INFO", "moto14:moon", "full" or "new", with " today" when only today is asked}, or null. */
    static String[] parse(String t) {
        if (t == null || t.length() > 60) return null;
        Matcher m = NEXT.matcher(t);
        if (m.matches()) return new String[]{"INFO", "moto14:moon", m.group(1) != null ? "full" : "new"};
        m = TODAY.matcher(t);
        if (!m.matches()) return null;
        return new String[]{"INFO", "moto14:moon", (m.group(1) != null || m.group(3) != null ? "full" : "new") + " today"};
    }

    /** "Boss, the next full moon is on Monday, 22 March, at 4:14 PM." */
    static String words(String what, long now) {
        boolean full = what.startsWith("full");
        String name = full ? "full moon" : "new moon";
        Calendar day = Calendar.getInstance();
        day.setTimeInMillis(now);
        Calendar midnight = (Calendar) day.clone();
        midnight.set(Calendar.HOUR_OF_DAY, 0); midnight.set(Calendar.MINUTE, 0); midnight.set(Calendar.SECOND, 0); midnight.set(Calendar.MILLISECOND, 0);
        long at = next(full, midnight.getTimeInMillis());
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(at);
        boolean today = c.get(Calendar.YEAR) == day.get(Calendar.YEAR) && c.get(Calendar.DAY_OF_YEAR) == day.get(Calendar.DAY_OF_YEAR);
        int h = c.get(Calendar.HOUR);
        String time = (h == 0 ? 12 : h) + ":" + (c.get(Calendar.MINUTE) < 10 ? "0" : "") + c.get(Calendar.MINUTE) + (c.get(Calendar.AM_PM) == Calendar.AM ? " AM" : " PM");
        if (today) return (what.endsWith("today") ? "Yes Boss, the " : "Boss, the ") + name + " is today, at " + time + ".";
        String on = "on " + cap(Reminders.DAYS[(c.get(Calendar.DAY_OF_WEEK) + 5) % 7]) + ", " + c.get(Calendar.DAY_OF_MONTH) + " " + cap(Dates.MONTHS[c.get(Calendar.MONTH)]) + ", at " + time + ".";
        return (what.endsWith("today") ? "No Boss, not today. The next " : "Boss, the next ") + name + " is " + on + (c.get(Calendar.HOUR_OF_DAY) < 6 ? " The calendar counts it to the day before." : "");
    }

    private static String cap(String w) { return Character.toUpperCase(w.charAt(0)) + w.substring(1); }

    /** The first full or new moon from this moment on, in milliseconds. */
    static long next(boolean full, long from) {
        double days = from / 86_400_000.0 + 2440587.5; // Julian day
        double k = Math.floor((days - 2451550.09766) / 29.530588861) - 1 + (full ? 0.5 : 0);
        while (true) {
            long at = at(k, full);
            if (at >= from) return at;
            k++;
        }
    }

    private static double sin(double degrees) { return Math.sin(Math.toRadians(degrees)); }

    private static long at(double k, boolean full) {
        double t = k / 1236.85, e = 1 - 0.002516 * t - 0.0000074 * t * t;
        double s = 2.5534 + 29.10535670 * k - 0.0000014 * t * t; // the sun's place on its way
        double m = 201.5643 + 385.81693528 * k + 0.0107582 * t * t + 0.00001238 * t * t * t; // the moon's
        double f = 160.7108 + 390.67050284 * k - 0.0016118 * t * t - 0.00000227 * t * t * t;
        double node = 124.7746 - 1.56375588 * k + 0.0020672 * t * t;
        double d = 2451550.09766 + 29.530588861 * k + 0.00015437 * t * t;
        d += (full ? -0.40614 : -0.40720) * sin(m) + (full ? 0.17302 : 0.17241) * e * sin(s) + (full ? 0.01614 : 0.01608) * sin(2 * m) + (full ? 0.01043 : 0.01039) * sin(2 * f)
                + (full ? 0.00734 : 0.00739) * e * sin(m - s) - (full ? 0.00515 : 0.00514) * e * sin(m + s) + (full ? 0.00209 : 0.00208) * e * e * sin(2 * s) - 0.00111 * sin(m - 2 * f)
                - 0.00057 * sin(m + 2 * f) + 0.00056 * e * sin(2 * m + s) - 0.00042 * sin(3 * m) + 0.00042 * e * sin(s + 2 * f) + 0.00038 * e * sin(s - 2 * f) - 0.00024 * e * sin(2 * m - s) - 0.00017 * sin(node);
        return Math.round((d - 2440587.5) * 86_400_000.0) - 69_000; // the clocks run 69 seconds behind the even time of the formula
    }
}
