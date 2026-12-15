package com.growthos.jarvis;

import java.time.LocalDateTime;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * "What time will it be in 3 hours", "what time is it after 45 minutes", "time after 2 and a half hours": the clock time
 * then, worked out on the phone. Plain Java (unit-tested).
 */
final class TimeLater {
    private TimeLater() { }

    private static final Pattern ASK = Pattern.compile("^(?:what(?:'s| is)? (?:the )?time (?:will it be|would it be|it will be|is it)|what time will it be|time) (?:in|after) (\\d{1,3}|an?|one)( and a half)? (hours?|hrs?|minutes?|mins?)(?: from now)?$"
            + "|^(\\d{1,2}) ghante (?:baad|ke baad) kitne baje (?:honge|hoga)$");

    /** {"INFO", "moto14:later", minutes}, or null. */
    static String[] parse(String t) {
        if (t == null || t.length() > 60) return null;
        Matcher m = ASK.matcher(t);
        if (!m.matches()) return null;
        int mins;
        if (m.group(4) != null) mins = Integer.parseInt(m.group(4)) * 60;
        else {
            String n = m.group(1);
            int k = n.matches("\\d+") ? Integer.parseInt(n) : 1;
            boolean hours = m.group(3).startsWith("h");
            if (!hours && m.group(2) != null) return null; // "5 and a half minutes": not a clock question
            mins = hours ? k * 60 + (m.group(2) != null ? 30 : 0) : k;
        }
        if (mins <= 0 || mins > 48 * 60) return null;
        return new String[]{"INFO", "moto14:later", String.valueOf(mins)};
    }

    static String words(int mins, LocalDateTime now) {
        LocalDateTime then = now.plusMinutes(mins);
        String time = DailyBriefing.spokenTime(then.getHour(), then.getMinute());
        long days = java.time.temporal.ChronoUnit.DAYS.between(now.toLocalDate(), then.toLocalDate());
        String day = days == 0 ? "" : days == 1 ? " tomorrow" : " on " + then.getDayOfWeek().getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.ENGLISH);
        return "It'll be " + time + day + ", Boss.";
    }
}
