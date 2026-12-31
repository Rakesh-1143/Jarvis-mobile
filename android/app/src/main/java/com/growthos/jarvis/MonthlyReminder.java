package com.growthos.jarvis;

import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Reminders that come back every month or every year: "remind me on the 5th of every month to pay rent", "remind me every
 * year on 12 March to renew the insurance", "har mahine 5 tarikh ko rent bharna yaad dilana", "prati nela 5 na rent
 * kattali ani gurthu cheyyi". They are ordinary reminders with the spec "monthly:5 09:00" or "yearly:03-12 09:00", and
 * are saved with repeat "monthly:5" or "yearly:03-12". A month without that day uses its last day, so a bill on the 31st
 * is never skipped. Without a day Jarvis asks which one. Plain Java (unit-tested) apart from {@link #run}.
 */
final class MonthlyReminder {
    private MonthlyReminder() { }

    private static final Pattern EVERY_MONTH = Pattern.compile("\\b(?:of |in )?(?:every|each) month\\b|\\bmonthly\\b|\\b(?:har|hr|prati) (?:mahine|mahina|maheene|mahinay)(?: (?:ki|ke|mein|me))?\\b|\\bprati nela(?:lo)?\\b|\\bnela nela\\b");
    private static final Pattern EVERY_YEAR = Pattern.compile("\\b(?:of |in )?(?:every|each) year\\b|\\byearly\\b|\\bannually\\b|\\bhar saal\\b|\\bprati (?:samvatsaram|yedadi|edadi)\\b");
    /** "every 5th" alone is every month too; "every 5th day" is not. */
    private static final Pattern EVERY_NTH = Pattern.compile("\\bevery (\\d{1,2})(?:st|nd|rd|th)\\b(?! (?:day|week|month|year|hour|minute|monday|tuesday|wednesday|thursday|friday|saturday|sunday))");
    private static final Pattern ASKED = Pattern.compile("^(?:please )?(?:remind me|(?:set|create|add|make)(?: me)?(?: an?)? (?:monthly |yearly )?reminder|(?:monthly |yearly )reminder)\\b");
    private static final Pattern ASKED_HI = Pattern.compile("\\b(?:mujhe |muje )?yaad (?:dilana|dilaana|dilao|dila dena|dila do|dila dijiye)\\b(?: ki| ke)?|\\breminder (?:laga do|lagao|laga dena|set karo|set kar do)\\b");
    private static final Pattern ASKED_TE = Pattern.compile("(?:\\b(?:ani|ani naaku|ani naku) )?\\bgurth?u (?:cheyi|cheyyi|chey|cheyandi|cheyyandi)\\b");

    private static final String[] MONTHS = {"jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec"};
    private static final String[] MONTH_NAMES = {"January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December"};
    private static final String MONTH = "(jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|june?|july?|aug(?:ust)?|sept?(?:ember)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)";
    private static final String TAIL = "(?: (?:va )?" + LaterDay.DATE_WORD + ")?(?: (?:ko|na|ki|ku|nadu))?";
    private static final Pattern DAY_MONTH = Pattern.compile("\\b(?:on )?(?:the )?(\\d{1,2})(?:st|nd|rd|th)? (?:of )?" + MONTH + "\\b(?: (?:ko|na|ki|ku))?");
    private static final Pattern MONTH_DAY = Pattern.compile("\\b(?:on )?" + MONTH + " (?:the )?(\\d{1,2})(?:st|nd|rd|th)?\\b" + TAIL);
    private static final Pattern LAST_DAY = Pattern.compile("\\b(?:on |at )?(?:the )?(?:last day|month end|end)(?: of)?\\b(?: the month)?|\\b(?:aakhri|akhri|last) (?:din|tarikh|roju)(?: (?:ko|na))?\\b|\\bchivari roju(?: na)?\\b");
    /** Surest wording first: "on the 5th", "5 tarikh", "on 5", "5 na". A number in the task ("flat 12 rent") is none of these. */
    private static final Pattern[] DAY = {
            Pattern.compile("\\bon (?:the )?(\\d{1,2})(?:st|nd|rd|th)\\b"),
            Pattern.compile("\\b(\\d{1,2}) (?:va )?" + LaterDay.DATE_WORD + "\\b(?: (?:ko|na|ki|ku|nadu))?"),
            Pattern.compile("\\b(?:the )?(\\d{1,2})(?:st|nd|rd|th)\\b(?: (?:ko|na|ki|ku))?"),
            Pattern.compile("\\bon (?:the |date )?(\\d{1,2})\\b"),
            Pattern.compile("\\b(\\d{1,2}) (?:ko|na|nadu)\\b")};
    private static final Pattern TIME = Pattern.compile("\\b(?:at|by|around) (\\d{1,2})(?:[:. ](\\d{2}))? ?(am|pm|a\\.m\\.?|p\\.m\\.?|in the morning|in the afternoon|in the evening|at night|o'? ?clock)?(?= |$)|\\b(\\d{1,2})(?:[:. ](\\d{2}))? ?(am|pm)\\b(?: (?:gantalaku|gantalaki|baje)\\b)?"
            + "|\\b(?:(subah|savere|dopahar|shaam|sham|raat|udayam|poddunna|madhyahnam|sayantram|saayantram|ratri|raatri) )?(\\d{1,2})(?:[:. ](\\d{2}))? (?:baje|gantalaku|gantalaki|ganta?laku)\\b(?: ko)?");
    private static final Pattern PART = Pattern.compile("(?<!\\bgood )\\b(?:in the )?(morning|afternoon|evening|night)\\b");
    private static final Pattern TWO_DAYS = Pattern.compile("\\b\\d{1,2}(?:st|nd|rd|th)? ?(?:,|and|aur|mariyu|&) ?(?:on )?(?:the )?\\d{1,2}(?:st|nd|rd|th)\\b|\\b\\d{1,2} (?:aur|mariyu|and) \\d{1,2} (?:tarikh|tareekh|taarikh|na|ko)\\b");
    private static final Pattern MAYBE = Pattern.compile("month|year|annual|mahin|maheen|prati|nela|saal|every \\d");

    /**
     * {"REMINDER_PLAN", "monthly:5 09:00", "pay rent"} when it is all there, {"INFO", "moto14:monthly", "monthly|09:00|pay rent"}
     * when the day is missing (Jarvis asks), or null for any other sentence.
     */
    static String[] parse(String t) {
        if (t == null || t.length() > 140 || !MAYBE.matcher(t).find()) return null;
        String s = " " + Pattern.replaceAll(Spoken.numbers(t.trim()).trim(), "\\s+", " ") + " ";
        Matcher m = ASKED.matcher(s.trim());
        if (m.find()) {
            String verb = m.group();
            s = s.replaceFirst(Pattern.quote(verb), (verb.contains("monthly") ? "monthly" : verb.contains("yearly") ? "yearly" : "") + " ");
        } else if ((m = ASKED_HI.matcher(s)).find() || (m = ASKED_TE.matcher(s)).find()) s = cut(s, m);
        else return null;

        boolean yearly = false;
        String day = null;
        if ((m = EVERY_YEAR.matcher(s)).find()) { yearly = true; s = cut(s, m); }
        else if ((m = EVERY_MONTH.matcher(s)).find()) s = cut(s, m);
        else if ((m = EVERY_NTH.matcher(s)).find()) { day = m.group(1); s = cut(s, m); }
        else return null;

        String clock = "09:00";
        if ((m = TIME.matcher(s)).find()) { clock = clock(m); if (clock == null) return null; s = cut(s, m); }
        String on = null;
        if (yearly) {
            boolean dm = (m = DAY_MONTH.matcher(s)).find();
            if (dm || (m = MONTH_DAY.matcher(s)).find()) { on = date(m.group(dm ? 2 : 1), m.group(dm ? 1 : 2)); if (on == null) return null; s = cut(s, m); }
        } else {
            if (day == null && (m = LAST_DAY.matcher(s)).find()) { day = "31"; s = cut(s, m); }
            for (int i = 0; day == null && i < DAY.length; i++) if ((m = DAY[i].matcher(s)).find()) { day = m.group(1); s = cut(s, m); }
            if (day != null) { int d = Integer.parseInt(day); if (d < 1 || d > 31) return null; on = String.valueOf(d); }
        }
        // "on the 15th and 30th of every month": the 30th was lost in the words. Two days are two reminders.
        if (!yearly && TWO_DAYS.matcher(t).find()) return new String[]{"INFO", "moto14:monthly", "two|" + clock + "|"};
        String task = task(s);
        if (task.isEmpty()) task = Reminders.NO_TASK;
        String kind = yearly ? "yearly" : "monthly";
        return on == null ? new String[]{"INFO", "moto14:monthly", kind + "|" + clock + "|" + task}
                : new String[]{"REMINDER_PLAN", kind + ":" + on + " " + clock, task};
    }

    private static String task(String s) {
        return Pattern.replaceFirst(s.trim(), "^(?:mujhe|muje|naaku|naku) ", "", "^(?:for|and) (?=to )", "", "^(?:to|about|that|for|ki|ke) ", "",
                "(?: (?:please|boss|jarvis|mujhe|ani|ki))+$", "", "^(?:to|about) ", "").trim();
    }

    /** The words of a reminder without the asking ("remind me", "yaad dilana", "gurthu cheyyi"), with a space at each end; null when it isn't one. */
    static String asked(String t) {
        String s = " " + Pattern.replaceAll(Spoken.numbers(t.trim()).trim(), "\\s+", " ") + " ";
        Matcher m = ASKED.matcher(s.trim());
        if (m.find()) return " " + s.trim().substring(m.end()).trim() + " ";
        return (m = ASKED_HI.matcher(s)).find() || (m = ASKED_TE.matcher(s)).find() ? cut(s, m) : null;
    }

    /** {"18:00", "go to the gym"} from what is left once the repeat is cut out; 9 AM without a time, null for a time that isn't one. */
    static String[] clockAndTask(String s) {
        String clock = "09:00";
        Matcher m = TIME.matcher(s), part = PART.matcher(s);
        String when = part.find() ? part.group(1) : null;
        if (m.find()) {
            clock = clock(m);
            if (clock == null) return null;
            if (clock.matches("1[6-9]:.*") && !Pattern.matches(".*(?:[ap]\\.?m\\b|evening|1[6-9]).*", m.group()) && when == null && Reminders.WAKES.matcher(s).find()) clock = "0" + (Integer.parseInt(clock.substring(0, 2)) - 12) + clock.substring(2); // "every weekday at 6 to wake up"
            s = cut(s, m);
        } else if (when != null) clock = when.equals("morning") ? "08:00" : when.equals("afternoon") ? "14:00" : when.equals("evening") ? "18:00" : "21:00";
        if (when != null && (part = PART.matcher(s)).find()) s = cut(s, part);
        String task = task(s);
        return new String[]{clock, task.isEmpty() ? Reminders.NO_TASK : task};
    }

    static String cut(String s, Matcher m) { return Pattern.replaceAll(s.substring(0, m.start()) + " " + s.substring(m.end()), "\\s+", " "); }

    /** "17:00" from a {@link #TIME} match, or null. An hour of 1 to 7 without a part of the day is the afternoon, as in {@link Reminders}. */
    private static String clock(Matcher m) {
        int at = m.group(1) != null ? 1 : m.group(4) != null ? 4 : 8;
        int h = Integer.parseInt(m.group(at)), mi = m.group(at + 1) == null ? 0 : Integer.parseInt(m.group(at + 1));
        String part = at == 8 ? m.group(7) : m.group(at + 2);
        if (part == null || part.startsWith("o")) { if (h >= 1 && h <= 7) h += 12; }
        else if (part.matches("a.*|.*morning|subah|savere|udayam|poddunna")) { if (h == 12) h = 0; }
        else if (h < 12 && !(h < 4 && part.matches("raat|ratri|raatri"))) h += 12;
        return h > 23 || mi > 59 ? null : String.format(Locale.ROOT, "%02d:%02d", h, mi);
    }

    /** "03-12" for a day that month can have, or null. */
    private static String date(String month, String day) {
        int mo = java.util.Arrays.asList(MONTHS).indexOf(month.substring(0, 3)) + 1, d = Integer.parseInt(day);
        return mo < 1 || d < 1 || d > java.time.YearMonth.of(2024, mo).lengthOfMonth() ? null : String.format(Locale.ROOT, "%02d-%02d", mo, d);
    }

    // ---------- the repeat ("monthly:5", "yearly:03-12") ----------

    private static final Pattern REPEAT = Pattern.compile("monthly:(?:[1-9]|[12]\\d|3[01])|yearly:(?:0[1-9]|1[0-2])-(?:0[1-9]|[12]\\d|3[01])");

    static boolean is(String repeat) { return repeat != null && REPEAT.matcher(repeat).matches(); }

    /** The first time after {@code after} that the day comes round at this clock time; a shorter month uses its last day. */
    static long next(String repeat, String clock, long after, TimeZone tz) {
        boolean yearly = repeat.startsWith("yearly:");
        String on = repeat.substring(repeat.indexOf(':') + 1);
        int day = Integer.parseInt(yearly ? on.substring(3) : on);
        Calendar now = Calendar.getInstance(tz);
        now.setTimeInMillis(after);
        for (int i = 0; ; i++) {
            Calendar c = Calendar.getInstance(tz);
            c.clear();
            c.set(now.get(Calendar.YEAR) + (yearly ? i : 0), yearly ? Integer.parseInt(on.substring(0, 2)) - 1 : now.get(Calendar.MONTH) + i, 1,
                    Integer.parseInt(clock.substring(0, 2)), Integer.parseInt(clock.substring(3)), 0);
            c.getTimeInMillis(); // settles month 12 into the next January before its length is read
            c.set(Calendar.DAY_OF_MONTH, Math.min(day, c.getActualMaximum(Calendar.DAY_OF_MONTH)));
            if (c.getTimeInMillis() > after) return c.getTimeInMillis();
        }
    }

    /** "on the 5th of every month", "on the last day of every month", "every year on 12 March". */
    static String name(String repeat) {
        String on = repeat.substring(repeat.indexOf(':') + 1);
        if (repeat.startsWith("yearly:")) return "every year on " + Integer.parseInt(on.substring(3)) + " " + MONTH_NAMES[Integer.parseInt(on.substring(0, 2)) - 1];
        return on.equals("31") ? "on the last day of every month" : "on the " + on + suffix(Integer.parseInt(on)) + " of every month";
    }

    private static String suffix(int d) {
        if (d >= 11 && d <= 13) return "th";
        switch (d % 10) { case 1: return "st"; case 2: return "nd"; case 3: return "rd"; default: return "th"; }
    }

    // ---------- the day was not said ----------

    static String question(String payload) { return payload.startsWith("yearly|") ? "On which date every year, Boss?" : "On which day of the month, Boss?"; }

    /** The spec once the day is answered ("the 5th", "5 tarikh", "last day", "12 march"), or null. Plain Java (unit-tested). */
    static String complete(String payload, String answer) {
        if (answer == null) return null;
        String[] p = payload.split("\\|", 3);
        String a = answer.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9: ]", " ").trim();
        if (p[0].equals("monthly") && Spoken.numbers(a).trim().matches("\\d{1,2}")) a = "on " + a;
        String[] r = parse("remind me every " + (p[0].equals("yearly") ? "year " : "month ") + a);
        if (r == null || !r[0].equals("REMINDER_PLAN") || !r[2].equals(Reminders.NO_TASK)) return null; // other words in it: not a day
        return r[1].substring(0, r[1].indexOf(' ') + 1) + (r[1].endsWith(" 09:00") ? p[1] : r[1].substring(r[1].indexOf(' ') + 1));
    }

    static void run(WakeWordService s, String heard, String payload, Runnable done) {
        if (payload.startsWith("two|")) {
            s.remember(heard, "repeating reminder: two days in one");
            s.say("Boss, I can set one day of the month at a time, so I set nothing. Say it once for each day, like: remind me on the 15th of every month to pay rent.", done);
            return;
        }
        s.say(question(payload), () -> s.listen(said -> {
            String spec = null;
            if (said != null) for (String g : (List<String>) said) if ((spec = complete(payload, g)) != null) break;
            if (spec == null) { s.remember(heard, "repeating reminder: no day"); s.say("Boss, I didn't catch the day, so I set nothing. Say it in one go, like: remind me on the 5th of every month to pay rent.", done); return; }
            Nag.save(s, heard, spec, "", payload.split("\\|", 3)[2], 0, done);
        }));
    }
}
