package com.growthos.jarvis;

import java.util.Calendar;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Quiet time that ends by itself: "silent for 2 hours", "don't disturb me until 6 pm", "meeting mode for 1 hour",
 * "vibrate till 5:30". The phone goes quiet now, and a saved KALKI alarm (id {@link #ID}) turns the sound back on.
 * Parsing and times are plain Java (unit-tested).
 */
final class Quiet {
    static final String ID = "quiet-end", KIND = "quiet_end";
    private Quiet() { }

    private static final String MODE = "(do not disturb|don't disturb|dont disturb|dnd|silent|vibrate|vibration|meeting)";
    private static final String HOW_LONG = "(?:for|till|until|til|upto|up to)\\s+(.+)";
    private static final Pattern[] FORMS = {
            Pattern.compile("^(?:turn on|put on|switch on|enable|start|keep)?\\s*(?:the\\s+)?" + MODE + "(?:\\s+mode)?\\s+" + HOW_LONG + "$"),
            Pattern.compile("^(?:put|keep|make|set|turn)\\s+(?:my\\s+|the\\s+)?(?:phone|mobile)\\s+(?:on|in|to|into)\\s+" + MODE + "(?:\\s+mode)?\\s+" + HOW_LONG + "$"),
            Pattern.compile("^(?:please\\s+)?(don't disturb|dont disturb|do not disturb) me\\s+" + HOW_LONG + "$"),
            Pattern.compile("^(?:i'm|im|i am)\\s+(?:in a |in )(meeting|class|exam)\\s+" + HOW_LONG + "$"),
            Pattern.compile("^(?:mute|silence)\\s+(?:my\\s+|the\\s+)?(?:phone|notifications|calls)\\s+" + HOW_LONG + "$")};
    private static final Pattern DURATION = Pattern.compile("^(?:the\\s+next\\s+|next\\s+)?(\\d+(?:\\.5)?)\\s*(minutes?|mins?|hours?|hrs?)$");
    private static final Pattern UNTIL = Pattern.compile("^(\\d{1,2})(?:[:. ](\\d{2}))?\\s*(am|pm|a m|p m|in the morning|in the evening|at night|tonight)?$");

    /** {mode ("dnd", "silent", "vibrate"), spec ("+90" minutes, or "18:30")}, or null. */
    static String[] parse(String t) {
        if (t == null) return null;
        String s = Spoken.numbers(t);
        for (int i = 0; i < FORMS.length; i++) {
            Matcher m = FORMS[i].matcher(s);
            if (!m.matches()) continue;
            String mode = i == 4 ? "silent" : mode(m.group(1));
            String spec = when(m.group(i == 4 ? 1 : 2).trim());
            return spec == null ? null : new String[]{mode, spec};
        }
        return null;
    }

    private static String mode(String w) {
        if (w.startsWith("silent")) return "silent";
        if (w.startsWith("vibrat")) return "vibrate";
        return "dnd"; // do not disturb, meeting, class, exam
    }

    /** "2 hours" → "+120", "half an hour" (already "30 minutes") → "+30", "6 pm" → "18:00", or null. */
    static String when(String w) {
        Matcher m = DURATION.matcher(w);
        if (m.matches()) {
            double n = Double.parseDouble(m.group(1));
            long min = Math.round(m.group(2).startsWith("h") ? n * 60 : n);
            return min >= 1 && min <= 24 * 60 ? "+" + min : null;
        }
        m = UNTIL.matcher(w.replaceFirst("^(?:about|around)\\s+", ""));
        if (m.matches()) return VoiceCommand.clock(m.group(1), m.group(2), m.group(3) == null ? "" : m.group(3));
        return null;
    }

    /** When the quiet time ends: minutes from now, or the next time the clock shows HH:MM. */
    static long endAt(String spec, long now) {
        if (spec.startsWith("+")) return now + Long.parseLong(spec.substring(1)) * 60_000L;
        String[] hm = spec.split(":");
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(now);
        c.set(Calendar.HOUR_OF_DAY, Integer.parseInt(hm[0])); c.set(Calendar.MINUTE, Integer.parseInt(hm[1]));
        c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0);
        if (c.getTimeInMillis() <= now) c.add(Calendar.DAY_OF_YEAR, 1);
        return c.getTimeInMillis();
    }

    /** "for 2 hours, until 4:15 PM" or "until 6:00 PM". */
    static String describe(String spec, long end) {
        Calendar c = Calendar.getInstance(); c.setTimeInMillis(end);
        String until = "until " + DailyBriefing.spokenTime(c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE));
        if (!spec.startsWith("+")) return until;
        long min = Long.parseLong(spec.substring(1));
        long h = min / 60, mm = min % 60;
        String hours = h + (h == 1 ? " hour" : " hours");
        String len = mm == 0 ? hours : h == 0 ? mm + (mm == 1 ? " minute" : " minutes") : String.format(Locale.ROOT, "%s %d minutes", hours, mm);
        return "for " + len + ", " + until;
    }

    static String modeWords(String mode) {
        return mode.equals("dnd") ? "Do Not Disturb is on" : mode.equals("silent") ? "Phone is on silent" : "Phone is on vibrate";
    }
}
