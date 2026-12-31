package com.growthos.jarvis;

import java.time.LocalTime;
import java.util.Arrays;
import java.util.List;

/**
 * A switch for a while: "torch on for 5 minutes", "turn off wifi for 10 minutes", "5 minute ke liye hotspot on karo" is on (or
 * off) now and the other way again then. "Silent the phone from 10 pm to 6 am", "raat 10 se subah 6 tak phone silent karo" is
 * done at both times. Each part is a sentence Jarvis knows already. "Silent for an hour" is one job of its own ({@link Quiet}).
 * Plain Java (ForAWhileTest).
 */
final class ForAWhile {
    private ForAWhile() { }

    private static final String THING = "(torch(?: light)?|flash ?light|wi-?fi|bluetooth|(?:mobile |wifi )?hotspot|(?:mobile |cellular )?data|(?:airplane|aeroplane|flight) mode|battery saver|power saving(?: mode)?|auto ?rotate|location|gps|night light|dark mode)";
    private static final String UNIT = "(minutes?|mins?|minat|hours?|hrs?|ghante?|ghanta|ghanton|gantalu|gantala|ganta|nimishalu|nimishala|nimisham)";
    private static final String LENGTH = LaterDay.COUNT + "\\s*" + UNIT, KE_LIYE = "(?:ke liye|tak|paatu|patu|kosam|varaku|sepu)";
    private static final String DO = "(?:karo|kar ?do|kar dena|kardena|chey|cheyi|cheyyi|cheyandi|cheyyandi|rakho|rakh do|pettu|pettandi|unchu)", STATE = "(on|off|chalu|chaalu|band|bandh|start|stop|aapu|aapey|veyyi|vey|jalao|jala do)";
    private static final Pattern VERB_FIRST = Pattern.compile("(?:please )?(turn on|switch on|put on|start|enable|activate|turn off|switch off|put off|stop|disable) (?:the |my )?" + THING + " for (?:the )?(?:next |about )?" + LENGTH);
    private static final Pattern THING_FIRST = Pattern.compile("(?:please )?(?:(?:turn|switch|put|keep|leave) )?(?:the |my )?" + THING + " (on|off) for (?:the )?(?:next |about )?" + LENGTH);
    private static final Pattern LENGTH_FIRST = Pattern.compile("(?:sirf |kevalam )?" + LENGTH + " " + KE_LIYE + " " + THING + "(?: ko| ni)? " + STATE + "(?: " + DO + ")?");
    private static final Pattern LENGTH_IN = Pattern.compile(THING + "(?: ko| ni)? (?:sirf )?" + LENGTH + "(?: " + KE_LIYE + ")? " + STATE + "(?: " + DO + ")?");
    private static final Pattern LENGTH_LAST = Pattern.compile(THING + "(?: ko| ni)? " + STATE + "(?: " + DO + ")? (?:sirf )?" + LENGTH + " " + KE_LIYE);

    /** The two jobs, or null when it is something else. t = the sentence in small Latin letters. */
    static List<String> of(String t) { return of(t, LocalTime.now()); }

    static List<String> of(String t, LocalTime now) {
        if (t.length() > 100) return null;
        Matcher m;
        String thing, state, n, unit;
        if ((m = VERB_FIRST.matcher(t)).matches()) { state = m.group(1); thing = m.group(2); n = m.group(3); unit = m.group(4); }
        else if ((m = THING_FIRST.matcher(t)).matches()) { thing = m.group(1); state = m.group(2); n = m.group(3); unit = m.group(4); }
        else if ((m = LENGTH_FIRST.matcher(t)).matches()) { n = m.group(1); unit = m.group(2); thing = m.group(3); state = m.group(4); }
        else if ((m = LENGTH_IN.matcher(t)).matches()) { thing = m.group(1); n = m.group(2); unit = m.group(3); state = m.group(4); }
        else if ((m = LENGTH_LAST.matcher(t)).matches()) { thing = m.group(1); state = m.group(2); n = m.group(3); unit = m.group(4); }
        else return between(t, now);
        boolean off = Pattern.matches(".*\\boff|band|bandh|stop|disable|aapu|aapey", state);
        int count = LaterDay.count(n);
        String first = "turn " + (off ? "off " : "on ") + thing, then = "turn " + (off ? "on " : "off ") + thing + " in " + count + (hours(unit) ? " hours" : " minutes");
        return count > 0 && VoiceCommand.parse(first).type != VoiceCommand.Type.UNKNOWN && VoiceCommand.parse(then).type == VoiceCommand.Type.AUTOMATION_SAVE ? Arrays.asList(first, then) : null;
    }

    private static boolean hours(String unit) { return Pattern.matches("h.*|gh.*|gan.*", unit); }

    // ---------- from one time to another ----------

    private static final String MODE = "(silent|dnd|do not disturb|don'?t disturb|vibrate)(?: mode)?", PHONE = "(?:(?:my |the |mera |naa? )?(?:phone|mobile)(?: ko| ni| nu)? )?";
    private static final String CLOCK = "(?:at )?(?:(morning|evening|night|subah|savere|dopahar|shaam|sham|raat|udayam|poddunna|sayantram|saayantram|ratri|raatri) )?(\\d{1,2})(?:[:. ]([0-5]\\d))? ?(am|pm)?(?: (?:baje|gantala|gantalaku|gantalaki|ki|ku))?";
    private static final String OFTEN = "(?: (every ?day|daily|every night|each day|roz|roju))?";
    private static final Pattern EN = Pattern.compile("(?:please )?(?:(?:put|keep|set|make|turn|switch) )?(?:on )?" + PHONE + "(?:(?:on|in|to|into) )?" + MODE + "(?: (?:the |my )?(?:phone|mobile))?(?: on)? (?:from|between) " + CLOCK + " (?:to|till|until|and) " + CLOCK + OFTEN);
    private static final Pattern IN = Pattern.compile("(?:(roz|roju|har roz|prathi roju) )?" + PHONE + CLOCK + " (?:se|nunchi|nundi) " + CLOCK + " (?:tak|varaku|daka) " + PHONE + MODE + "(?: (?:pe|par|lo))?(?: (?:on|rakho))?(?: " + DO + ")?");

    private static List<String> between(String t, LocalTime now) {
        Matcher m = EN.matcher(t);
        boolean en = m.matches();
        if (!en && !(m = IN.matcher(t)).matches()) return null;
        int g = 2;
        String mode = en ? m.group(1) : m.group(10), often = en ? m.group(10) : m.group(1);
        LocalTime[] at = span(m.group(g), m.group(g + 1), m.group(g + 2), m.group(g + 3), m.group(g + 4), m.group(g + 5), m.group(g + 6), m.group(g + 7));
        if (at == null) return null;
        boolean dnd = mode.startsWith("d"), each = often != null;
        String on = dnd ? "turn on do not disturb" : "put my phone on " + mode, off = dnd ? "turn off do not disturb" : "turn off " + mode + " mode", day = each ? "every day " : "";
        boolean inside = at[0].isBefore(at[1]) ? !now.isBefore(at[0]) && now.isBefore(at[1]) : !now.isBefore(at[0]) || now.isBefore(at[1]);
        String first = inside && !each ? on : day + "at " + said(at[0]) + " " + on, then = day + "at " + said(at[1]) + " " + off;
        return VoiceCommand.parse(first).type != VoiceCommand.Type.UNKNOWN && VoiceCommand.parse(then).type == VoiceCommand.Type.AUTOMATION_SAVE ? Arrays.asList(first, then) : null;
    }

    /** Both times of a span. One without am or pm is the one that makes it shorter than half a day: "10 to 6 am" starts at 10 pm. */
    private static LocalTime[] span(String part1, String h1, String m1, String half1, String part2, String h2, String m2, String half2) {
        String a = half(part1, half1, h1), b = half(part2, half2, h2);
        if (a.isEmpty() && b.isEmpty()) return null;
        LocalTime from = time(h1, m1, a.isEmpty() ? "am" : a), to = time(h2, m2, b.isEmpty() ? "am" : b);
        if (from == null || to == null) return null;
        if (a.isEmpty() && hours(from, to) >= 12) from = from.plusHours(12);
        if (b.isEmpty() && hours(from, to) >= 12) to = to.plusHours(12);
        return from.equals(to) ? null : new LocalTime[]{from, to};
    }

    private static int hours(LocalTime from, LocalTime to) { return Math.floorMod(to.toSecondOfDay() - from.toSecondOfDay(), 24 * 3600) / 3600; }

    private static String half(String part, String half, String hour) {
        if (half != null) return half;
        int h = Integer.parseInt(hour);
        return part == null ? h > 12 ? "24" : "" : Pattern.matches("morning|subah|savere|udayam|poddunna", part) || Pattern.matches("night|raat|ratri|raatri", part) && (h < 5 || h == 12) ? "am" : "pm";
    }

    private static LocalTime time(String h, String m, String half) {
        int hour = Integer.parseInt(h);
        if (hour > 23 || !half.equals("24") && (hour > 12 || hour == 0)) return null;
        return LocalTime.of(half.equals("24") ? hour : hour % 12 + (half.equals("pm") ? 12 : 0), m == null ? 0 : Integer.parseInt(m));
    }

    private static String said(LocalTime t) { return (t.getHour() + 11) % 12 + 1 + (t.getMinute() == 0 ? "" : String.format(java.util.Locale.ROOT, ":%02d", t.getMinute())) + (t.getHour() < 12 ? " am" : " pm"); }

    // ---------- silent for a while, said in Hindi or Telugu ----------

    private static final Pattern QUIET_IN = Pattern.compile("(?:mera |naa? |my )?(?:phone|mobile)(?: ko| ni| nu)? " + LENGTH + "(?: " + KE_LIYE + ")? " + MODE + "(?: (?:pe|par|lo))?(?: on)?(?: " + DO + ")?"),
            QUIET_LAST = Pattern.compile("(?:mera |naa? |my )?(?:phone|mobile)(?: ko| ni| nu)? " + MODE + "(?: (?:pe|par|lo))?(?: on)?(?: " + DO + ")? " + LENGTH + " " + KE_LIYE);

    /** "phone 1 ghante ke liye silent karo", "phone ni oka ganta silent lo pettu" → "put my phone on silent for 1 hours", or null. */
    static String quiet(String t) {
        Matcher m = QUIET_IN.matcher(t);
        boolean in = m.matches();
        if (!in && !(m = QUIET_LAST.matcher(t)).matches()) return null;
        int n = LaterDay.count(m.group(in ? 1 : 2));
        return n < 1 ? null : "put my phone on " + m.group(in ? 3 : 1) + " for " + n + (hours(m.group(in ? 2 : 3)) ? " hours" : " minutes");
    }
}
