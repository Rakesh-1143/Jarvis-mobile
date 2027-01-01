package com.growthos.jarvis;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Two kinds of alarms the bug lists still had open. A second one in case the first is slept through ("wake me up at 6 if not
 * 6 30", "6 ki lepu lekapothe 6 30 ki", "6 ki 7 ki rendu alarms pettu"): both are set. And one for some days only ("an alarm
 * for the next 3 days at 6 am"): the Clock app repeats an alarm without an end, so an alarm on those days of the week is
 * offered ({@link AlarmSpan}), or, for a week or more, a reminder on those days.
 * Plain Java (MoreAlarmsTest).
 */
final class MoreAlarms {
    private MoreAlarms() { }

    private static final String LAGAO = "(?:lagao|laga ?do|laga dena|set karo|set kar ?do|pettu|pettandi|set chey|set cheyyi)";
    private static final String GET_UP = "(?:wake up|wake me up|wake me|(?:nannu )?(?:lepu|lepava|lepandi|leputhava)|(?:mujhe )?(?:jaga(?:o|na| do| dena)|utha(?:o|na| do| dena)))";
    private static final Pattern JOB = Pattern.compile("\\b(?:alarms?|" + GET_UP + ")\\b");
    /** Between the two times: "if not", "or else", "nahi to", "lekapothe", "if I don't wake up then". */
    private static final Pattern ELSE = Pattern.compile(",?\\s+(?:and\\s+)?(?:if (?:not|i (?:don'?t|do not|didn'?t) (?:wake|get) up)(?: then)?|or else|or|otherwise|nahi+n? to(?:h)?|na uthu to|warna|varna|ya(?: phir| fir)?|lekapothe|lekapote|lekunte|leda|levakapothe|levakapote)\\s+(?:(?:set|alarm|wake me up|again|at|for)\\s+)*(?=\\d)");
    private static final Pattern BOTH = Pattern.compile("\\b(?:(?:rendu|dono|both|two|do|2|teen|three|moodu|3) (?=alarms?\\b)|(?:nannu |mujhe )?(?:lepu|lepava|lepandi|leputhava|jaga(?:o|na| do| dena)|utha(?:o|na| do| dena))\\b)");

    /** The alarms said that way, one command for each, or null. t = the sentence in small Latin letters. */
    static List<String> two(String t) {
        if (t.length() > 90 || !JOB.matcher(t).find()) return null;
        String both = ELSE.matcher(t).replaceAll(" and ");
        String said = VoicePatterns.oneSpace(BOTH.matcher(both).replaceAll(" ")).trim();
        if (said.equals(t)) return null;
        if (!Pattern.matches(".*\\b(?:alarms?|wake)\\b.*", said)) said += " alarm pettu"; // "6 ki lepu lekapothe 6 30 ki"
        return TwoJobs.alarms(said);
    }

    // ---------- for some days only ----------

    private static final Pattern NEXT_TWO = Pattern.compile("\\b(?:tomorrow|kal|repu) (?:and|aur|mariyu) (?:the )?(?:day after(?: tomorrow)?|parso|parson|ellundi)\\b");
    private static final Pattern DAYS_ONLY = Pattern.compile("(?<!for )(?<!next )\\b" + LaterDay.COUNT + " (?:rojulu|rojula|din|days)\\b(?! (?:tak|ke|varaku|paatu|patu|later|baad|tarvata|lo|mein))");
    private static final Pattern WORDS = Pattern.compile("^(?:please )?(?:(?:set|put|keep|make) )?(?:me )?(?:(?:an?|the|my) )?alarms? (?:(?:at|for) (?=\\d))?|^(?:please )?wake me(?: up)? (?:at (?=\\d))?|(?:^| )(?:(?:ka|ke|ki) )?alarms? " + LAGAO + "$|(?:^| )" + GET_UP + "$");
    private static final Pattern HALF = Pattern.compile("\\b(?:am|pm|morning|afternoon|evening|night|noon|midnight|subah|savere|dopahar|shaam|sham|raat|udayam|poddunna|madhyahnam|sayantram|saayantram|ratri|raatri)\\b|\\d(?:am|pm)\\b");

    /** "The clock can't end an alarm by itself, Boss. Shall I remind you every day at 6:00 AM until Saturday, 2 January instead?", or null. */
    static AskUnclear.Ask span(String t, LocalDateTime now) {
        if (t.length() > 100 || !JOB.matcher(t).find()) return null;
        String rest = WORDS.matcher(NEXT_TWO.matcher(t).replaceAll("for the next 2 days")).replaceAll(" ").trim();
        rest = DAYS_ONLY.matcher(rest).replaceFirst("$1 din tak"); // "3 rojulu 6 ki alarm pettu"
        if (rest.isEmpty() || JOB.matcher(rest).find()) return null;
        final LocalDate today = now.toLocalDate();
        VoiceCommand v = RepeatSpan.read("remind me " + (Pattern.matches("\\d.*", rest) ? "at " : "") + rest + " to wake up", today, VoiceCommand::parse);
        if (v == null) v = RepeatSpan.read("mujhe " + rest + " uthne ka yaad dilana", today, VoiceCommand::parse); // "kal se 3 din tak subah 6 baje alarm lagao"
        if (v == null || !v.target.matches("daily \\d{2}:\\d{2}")) return null;
        LocalDate[] days = RepeatSpan.days(v.when);
        if (days[1] == null) return null;
        int hour = Integer.parseInt(v.target.substring(6, 8));
        String minute = v.target.substring(9);
        if (hour > 12 && !HALF.matcher(t).find()) hour -= 12; // a bare "6" is the morning for an alarm
        final String at = (hour + 11) % 12 + 1 + ":" + minute + (hour < 12 ? " am" : " pm");
        final String spec = String.format(java.util.Locale.ROOT, "daily %02d:%s", hour, minute), from = days[0] != null && days[0].isAfter(today) ? "from " + said(days[0]) + " " : "";
        final LocalDate last = AlarmSpan.last(rest, days[0], days[1], hour, Integer.parseInt(minute), now); // "the next 3 days": 3 rings
        final String until = said(last);
        AskUnclear.Ask few = AlarmSpan.few(hour, Integer.parseInt(minute), days[0], last, now, "remind me every day at " + at + " " + from + "until " + until + " to wake up");
        if (few != null) return few; // up to 6 days: an alarm on those days of the week
        return new AskUnclear.Ask("The clock can't end an alarm by itself, Boss. Shall I remind you " + Reminders.describe(spec) + " until " + LaterDay.name(last, today) + " instead?") {
            @Override String complete(String answer) { return VoiceCommand.isYes(answer) ? "remind me every day at " + at + " " + from + "until " + until + " to wake up" : null; }
        };
    }

    private static String said(LocalDate d) { return d.getDayOfMonth() + " " + d.getMonth().name().toLowerCase(java.util.Locale.ROOT) + " " + d.getYear(); }
}
