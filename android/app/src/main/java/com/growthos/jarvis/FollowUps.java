package com.growthos.jarvis;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Short follow-ups that change what Jarvis just did, worked out on the phone without the AI:
 * "make it 7" after an alarm at 6 moves the alarm (the 6 o'clock one is turned off, a 7 o'clock one is set),
 * "change it to 7:30 pm", "actually 50" after setting the volume, "make it 20 minutes" after a reminder,
 * "7 baje kar do", "7 ki marchu". Plain Java, unit-tested.
 */
final class FollowUps {
    private FollowUps() { }

    /** Commands that are told to the AI's conversation when understood on the phone (no message text, nothing private). */
    private static final Set<VoiceCommand.Type> SHARE = EnumSet.of(VoiceCommand.Type.ALARM, VoiceCommand.Type.TIMER, VoiceCommand.Type.CALL,
            VoiceCommand.Type.WHATSAPP_CALL, VoiceCommand.Type.OPEN_APP, VoiceCommand.Type.SEARCH, VoiceCommand.Type.TORCH, VoiceCommand.Type.TOGGLE,
            VoiceCommand.Type.DND, VoiceCommand.Type.VOLUME, VoiceCommand.Type.VOLUME_SET, VoiceCommand.Type.BRIGHTNESS, VoiceCommand.Type.WEATHER,
            VoiceCommand.Type.NAVIGATE, VoiceCommand.Type.MAP_SEARCH, VoiceCommand.Type.WORLD_TIME, VoiceCommand.Type.RINGER, VoiceCommand.Type.MEDIA,
            VoiceCommand.Type.DAILY_BRIEFING, VoiceCommand.Type.TIME, VoiceCommand.Type.DATE, VoiceCommand.Type.BATTERY, VoiceCommand.Type.NEWS);

    static boolean shareWithAi(VoiceCommand.Type t) { return t != null && SHARE.contains(t); }

    /** The words before the new value: "make it", "change it to", "no, 7", "actually 7:30", "I meant 8". */
    private static final Pattern LEAD = Pattern.compile("^(?:(?:no|nahi|nahin|kaadu|vaddu|sorry|wait|oh|actually|oops)\\s+)*"
            + "(?:(?:make|change|set|move|put|shift|update|switch|postpone|push|delay|reschedule|prepone|bring)\\s+(?:it|that|this|the (?:alarm|reminder|time|volume|brightness))\\s+(?:to\\s+|for\\s+|at\\s+)?"
            + "|(?:i\\s+)?(?:meant|mean|said)\\s+(?:at\\s+|for\\s+)?|instead\\s+(?:at\\s+|for\\s+)?|(?:at\\s+|for\\s+)(?=\\d))"
            + "(.+?)(?:\\s+instead)?$");
    /** Hindi / Telugu: "7 baje kar do", "7 kar do", "7 ki marchu", "7 ki pettu". */
    private static final Pattern LEAD_IN = Pattern.compile("^(?:(?:nahi|nahin|kaadu|vaddu)\\s+)?(.+?)\\s+(?:kar do|karo|kardo|rakho|rakh do|ki marchu|ku marchu|ki maarchu|ki change cheyyi|ki pettu|ku pettu|marchu|maarchu)$");
    /** Only the leading "no/actually" with a bare value: "no 7", "actually 7:30 pm". */
    private static final Pattern BARE = Pattern.compile("^(?:no|nahi|nahin|kaadu|actually|sorry|oops)\\s+(?:i meant\\s+|at\\s+|for\\s+)?(.+)$");
    /** A bare value with "instead" after it: "7 instead", "7:30 pm instead", "20 minutes instead", "at 8 instead". */
    private static final Pattern INSTEAD = Pattern.compile("^(?:at\\s+|for\\s+)?(.+?)\\s+instead$");

    private static final Pattern CLOCK = Pattern.compile("^(\\d{1,2})(?:[:. ](\\d{2}))?\\s*(am|pm|a m|p m)?$");
    private static final Pattern LENGTH = Pattern.compile("^(\\d{1,4})\\s*(seconds?|secs?|minutes?|mins?|hours?|hrs?)$");
    private static final Pattern PERCENT = Pattern.compile("^(\\d{1,3})\\s*(?:%|percent|per cent)?$");

    /**
     * The commands that change {@code last} as the words ask ("make it 7"), or null when the words are not such a
     * follow-up or {@code last} can't be changed that way (the AI then reads them).
     */
    static List<VoiceCommand> adjust(VoiceCommand last, String text) {
        if (last == null || text == null) return null;
        String value = value(text);
        if (value == null) return null;
        List<VoiceCommand> out = new ArrayList<>();
        switch (last.type) {
            case ALARM: {
                String to = clock(value, last.target);
                if (to == null || to.equals(last.target)) return null;
                out.add(new VoiceCommand(VoiceCommand.Type.ALARM_CONTROL, "cancel:" + last.target));
                out.add(new VoiceCommand(VoiceCommand.Type.ALARM, to, last.message == null ? "" : last.message)); // on the same days
                return out;
            }
            case DAILY_BRIEFING: {
                if (!last.target.matches("\\d{2}:\\d{2}")) return null;
                String to = clock(value, last.target);
                if (to == null || to.equals(last.target)) return null;
                out.add(new VoiceCommand(VoiceCommand.Type.DAILY_BRIEFING, to));
                return out;
            }
            case REMINDER: {
                String target;
                int secs = seconds(value);
                if (secs > 0) target = "+" + secs;
                else target = last.target.matches("\\d{2}:\\d{2}") ? clock(value, last.target) : clock(value, null);
                if (target == null || target.equals(last.target)) return null;
                out.add(new VoiceCommand(VoiceCommand.Type.REMINDER_DELETE, last.message, ThenThat.NEWEST));
                VoiceCommand moved = new VoiceCommand(VoiceCommand.Type.REMINDER, target, last.message);
                // "remind me at 3" then "make it 4": still the next 4 o'clock (flag "12h"), not 4 AM; "make it 4 pm" is 4 PM.
                Matcher said = CLOCK.matcher(value);
                if (secs <= 0 && said.matches() && said.group(3) == null) moved.when = last.when;
                out.add(moved);
                return out;
            }
            case VOLUME_SET: {
                int p = percent(value);
                if (p < 0 || String.valueOf(p).equals(last.target)) return null;
                out.add(new VoiceCommand(VoiceCommand.Type.VOLUME_SET, String.valueOf(p)));
                return out;
            }
            case BRIGHTNESS: {
                int p = percent(value);
                if (p < 0 || !last.target.startsWith("set:")) return null;
                out.add(new VoiceCommand(VoiceCommand.Type.BRIGHTNESS, "set:" + p));
                return out;
            }
            case STREAM_VOLUME: {
                int p = percent(value), colon = last.target.indexOf(':');
                if (p < 0 || colon < 0) return null;
                out.add(new VoiceCommand(VoiceCommand.Type.STREAM_VOLUME, last.target.substring(0, colon) + ":" + p));
                return out;
            }
            case SCREEN_TIMEOUT: {
                int secs = seconds(value);
                if (secs < 15 || secs > 1800) return null;
                out.add(new VoiceCommand(VoiceCommand.Type.SCREEN_TIMEOUT, String.valueOf(secs)));
                return out;
            }
            case BATTERY_ALERT: {
                int p = percent(value), colon = last.target.indexOf(':');
                if (p < 1 || colon < 0) return null;
                out.add(new VoiceCommand(VoiceCommand.Type.BATTERY_ALERT, last.target.substring(0, colon) + ":" + p));
                return out;
            }
            default:
                return null;
        }
    }

    /** The new value in a follow-up ("7", "7:30 pm", "20 minutes", "50 percent"), or null when the words are no follow-up. */
    static String value(String text) {
        String t = Pattern.replaceFirst(Pattern.replaceAll(text.toLowerCase(Locale.ROOT), "[!?,]+", " ", "\\s+", " ").trim(),
                "^(?:hey\\s+)?(?:jarvis|kalki)\\s+", "", "\\s+(?:please|boss|jarvis)$", "");
        t = Hinglish.times(Spoken.numbers(t));
        Matcher m = LEAD.matcher(t);
        String v = m.matches() ? m.group(1) : null;
        if (v == null && (m = LEAD_IN.matcher(t)).matches()) v = m.group(1);
        if (v == null && (m = BARE.matcher(t)).matches()) v = m.group(1);
        if (v == null && (m = INSTEAD.matcher(t)).matches()) v = m.group(1);
        if (v == null) return null;
        v = v.replaceFirst("\\s+instead$", "").replaceFirst("\\s+(?:o'clock|oclock|baje)$", "").trim();
        return CLOCK.matcher(v).matches() || LENGTH.matcher(v).matches() || PERCENT.matcher(v).matches() ? v : null;
    }

    /**
     * "7" → "07:00" or "19:00": with no am/pm the new hour keeps the half of the day of the old time (an evening alarm
     * stays in the evening). "12" alone is unclear and gives null. With no old time, a bare hour is unclear too.
     */
    static String clock(String value, String oldHhmm) {
        Matcher m = CLOCK.matcher(value);
        if (!m.matches()) return null;
        int h = Integer.parseInt(m.group(1)), mi = m.group(2) == null ? 0 : Integer.parseInt(m.group(2));
        if (h > 23 || mi > 59) return null;
        String half = m.group(3) == null ? null : m.group(3).replace(" ", "");
        if (half != null) {
            if (h == 0 || h > 12) return null;
            h = half.equals("am") ? h % 12 : h % 12 + 12;
        } else if (h <= 12) {
            if (oldHhmm == null || !oldHhmm.matches("\\d{2}:\\d{2}") || h == 12) return null;
            boolean pm = Integer.parseInt(oldHhmm.substring(0, 2)) >= 12;
            h = pm ? h % 12 + 12 : h % 12;
        }
        return String.format(Locale.ROOT, "%02d:%02d", h, mi);
    }

    /**
     * "make it 10 minutes" right after starting a timer: the new length in seconds, or -1. Android gives apps no way
     * to stop a running timer, so Jarvis says so and only starts a second one after a yes.
     */
    static int newTimer(VoiceCommand last, String text) {
        if (last == null || last.type != VoiceCommand.Type.TIMER || text == null) return -1;
        String v = value(text);
        int secs = v == null ? -1 : seconds(v);
        return secs >= 1 && secs <= 86400 && !String.valueOf(secs).equals(last.target) ? secs : -1;
    }

    static int seconds(String value) {
        Matcher m = LENGTH.matcher(value);
        if (!m.matches()) return -1;
        int n = Integer.parseInt(m.group(1));
        String u = m.group(2);
        return n * (u.startsWith("s") ? 1 : u.startsWith("m") ? 60 : 3600);
    }

    static int percent(String value) {
        Matcher m = PERCENT.matcher(value);
        if (!m.matches()) return -1;
        int p = Integer.parseInt(m.group(1));
        return p <= 100 ? p : -1;
    }
}
