package com.growthos.jarvis;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * An alarm on several days of the week: "alarm for 6 am every monday and wednesday", "wake me up at 6 from monday to friday",
 * "har somvar aur budhvar subah 6 baje alarm lagao", "wake me up every day at 6 except sunday". The days are read as for
 * reminders ({@link MoreRepeats#weekDays}) and what is left as an alarm for one time. The clock app repeats an alarm every
 * week, and the answer says so. The days go along as "daily", "weekdays", "weekends" or "weekly:24" (1 = Sunday, as in the
 * clock app; Monday comes first): see {@link PhoneActions#alarm}.
 */
final class AlarmDays {
    private AlarmDays() { }

    private static final Pattern ALARM = Pattern.compile("\\b(?:alarms?|alaram|alarmni|alarmnu|wake (?:me|us)|(?:wake|get)(?: me)? up|lepu|leputhava|lepandi|jaga(?:na| dena| do| dijiye)|utha(?:na| dena| do| dijiye))\\b");
    /** Said shorter or another way: "mon wed fri", "all days", "on office days", "only on weekdays". */
    private static final String[] SAID = {"\\bmon\\b", "monday", "\\btues?\\b", "tuesday", "\\bwed\\b", "wednesday", "\\bthu(?:rs?)?\\b", "thursday", "\\bfri\\b", "friday", "\\bsat\\b", "saturday", "\\bsun\\b", "sunday",
            "\\ball (?:the )?days\\b", "every day", "\\b(?:on |every )?(?:office|school|college|work) days?\\b", "on weekdays", "\\b(?:only|just)\\b", "", "\\bwake us\\b", "wake me", "\\s+", " "};
    private static final String[] NAMES = {"Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday"};

    /** ALARM "06:00" with its days, or null when it isn't an alarm on days of the week. */
    static VoiceCommand parse(String t) {
        if (t == null || t.length() > 100 || !ALARM.matcher(t).find()) return null;
        String[] days = MoreRepeats.weekDays(Pattern.replaceAll(t, SAID));
        if (days == null) return null;
        VoiceCommand once = VoiceCommand.parse(days[1]);
        boolean plain = once.type == VoiceCommand.Type.ALARM && (once.message.isEmpty() || once.message.equals("daily")); // "a repeating alarm for 6 am": the days say when
        return plain ? new VoiceCommand(VoiceCommand.Type.ALARM, once.target, repeat(days[0])) : null;
    }

    private static final Pattern AND = Pattern.compile("(?:,| and| aur| also)+ (?:(?:at|for|by) )?(?=\\d)");

    /** "wake me up at 6 on weekdays and at 8 on weekends": an alarm for each time and its days, or null. */
    static List<String> two(String t) {
        if (!ALARM.matcher(t).find()) return null;
        for (Matcher m = AND.matcher(t); m.find(); ) {
            String first = t.substring(0, m.start()), second = "alarm at " + t.substring(m.end());
            if (parse(first) != null && parse(second) != null) return Arrays.asList(first, second);
        }
        return null;
    }

    /** The days the AI names: "daily", "weekdays", "weekends" or "monday wednesday"; "" for once. */
    static String named(String days) {
        String[] d = MoreRepeats.weekDays(Pattern.replaceAll("every " + days.toLowerCase(Locale.ROOT).replace("every ", ""), SAID));
        return d == null ? "" : repeat(d[0]);
    }

    /** "weekly:24" for "13" (1 = Monday). */
    private static String repeat(String days) {
        switch (days) {
            case "1234567": return "daily";
            case "12345": return "weekdays";
            case "67": return "weekends";
            default:
        }
        StringBuilder b = new StringBuilder("weekly:");
        for (char c : days.toCharArray()) b.append((c - '0') % 7 + 1);
        return b.toString();
    }

    /** The clock app's days (1 = Sunday) of a repeat, or null for an alarm that rings once. */
    static int[] of(String repeat) {
        String d = repeat == null ? "" : repeat.equals("daily") ? "1234567" : repeat.equals("weekdays") ? "23456" : repeat.equals("weekends") ? "71" : Pattern.matches("weekly:[1-7]{1,6}", repeat) ? repeat.substring(7) : "";
        return d.isEmpty() ? null : d.chars().map(c -> c - '0').toArray();
    }

    /** " every day", " on weekdays", " on weekends", " every Monday and Wednesday", " every day but Sunday", or "" for once. */
    static String words(String repeat) {
        int[] days = of(repeat);
        if (days == null) return "";
        if (!repeat.startsWith("weekly:")) return repeat.equals("daily") ? " every day" : " on " + repeat;
        List<String> on = new ArrayList<>(), off = new ArrayList<>(Arrays.asList(NAMES));
        for (int d : days) { on.add(NAMES[d - 1]); off.remove(NAMES[d - 1]); }
        return off.size() == 1 ? " every day but " + off.get(0) : " every " + Lists.join(on);
    }
}
