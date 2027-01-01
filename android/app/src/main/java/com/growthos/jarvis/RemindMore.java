package com.growthos.jarvis;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * More reminder wordings understood on the phone, without the AI:
 * <ul>
 * <li>"remind me on 5 and 10 January to pay rent", "5 aur 10 january ko rent bharna yaad dilana": one reminder for each date,
 * and one answer for all of them ("Okay Boss, two reminders: 5 January and 10 January at 9:00 AM, pay rent."). They were
 * set one by one, each with its own answer, and the sentence read alone had the second date in the task;</li>
 * <li>"add milk to my list and remind me at 6 to buy it": "it" is the milk ({@link #listed});</li>
 * <li>"every monday and thursday at 8 remind me to go to the gym": the days said first;</li>
 * <li>"kal subah 7 baje yaad dilao", "5 january ko yaad dilana": a Hindi-English reminder without a task was set for 7 PM
 * with the task "am", or for 5 o'clock. Now it is 7 AM tomorrow (or 5 January at 9 AM, the time a day without one always
 * gets), and Jarvis asks what to remind.</li>
 * </ul>
 * The parsing and the words are plain Java (RemindMoreTest); {@link #run} saves the reminders.
 */
final class RemindMore {
    private RemindMore() { }

    /** The INFO target of several dated reminders; the payload is "spec;spec|1 when no time was said|task". */
    static final String JOB = "moto14:remdates";

    private static final String DAY = "(?:monday|tuesday|wednesday|thursday|friday|saturday|sunday)";
    private static final String MONTH = "(january|february|march|april|may|june|july|august|september|october|november|december|jan|feb|mar|apr|jun|jul|aug|sep|sept|oct|nov|dec)";
    private static final String ME = "(?:(?:mujhe|muje|mereko|humein|hume)\\s+)?";
    private static final String YAAD = "(?:yaad\\s+(?:dilana|dilaana|dilao|dila\\s*do|dila\\s*dena|karana|karwana|kara\\s*dena)|remind\\s+(?:karna|karo|kar\\s*do|kar\\s*dena))";
    private static final String PART = "(?:(subah|savere|dopahar|shaam|sham|raat)\\s+(?:ko\\s+|mein\\s+|me\\s+)?)?";
    private static final String CLOCK = PART + "(\\d{1,2})(?:[: ](\\d{2}))?\\s*(am|pm)?";
    /** "kal subah 7 baje yaad dilao", "mujhe kal 7 baje yaad dilana": a time and nothing to be reminded of. */
    private static final Pattern BARE_TIME = Pattern.compile("^" + ME + "(?:(kal|aaj|parson|parso)\\s+)?" + CLOCK + "(?:\\s+baje)?\\s+(?:ko\\s+)?" + ME + YAAD + "$");
    /** "5 january ko yaad dilana", "5 tarikh ko shaam 6 baje yaad dilana". */
    private static final Pattern BARE_DATE = Pattern.compile("^" + ME + "(\\d{1,2})(?:st|nd|rd|th)?\\s+(?:" + MONTH + "|tarikh|tareekh|tarik)\\s+(?:ko\\s+)?(?:" + CLOCK + "\\s+baje\\s+(?:ko\\s+)?)?" + ME + YAAD + "$");
    /** "every monday and thursday at 8 remind me to go to the gym". */
    private static final Pattern DAYS_FIRST = Pattern.compile("^((?:every|each|on)\\s+" + DAY + "s?(?:\\s+(?:and\\s+|&\\s+)?" + DAY + "s?)+(?:\\s+(?:at\\s+)?\\d{1,2}(?:[: ]\\d{2})?\\s*(?:am|pm)?)?)\\s+remind\\s+me\\s+(.+)$");
    /** A time in the words: without one, a dated reminder rings at 9 AM ({@link Reminders#parseWhen}). */
    private static final Pattern TIMED = Pattern.compile("\\b(?:at|by|around)\\s+\\d|\\d\\s*(?:am|pm|baje|o'?clock)\\b|\\b(?:morning|afternoon|evening|night|tonight|noon|midnight|subah|savere|dopahar|shaam|sham|raat)\\b");
    private static final Pattern KI = Pattern.compile("^(.+?\\s+\\S+)\\s+(?:ki|ka|ke)$");
    /** What "it" stands for after a list: "remind me at 6 to buy it", "… to pick them up". */
    private static final Pattern IT = Pattern.compile("\\b(?:it|them|those|these)\\b"), DO_IT = Pattern.compile("\\b(?:do|finish|complete)\\s+(?:it|them|that)\\b");

    /** The command for these words when it is one of the wordings above, else {@code c} itself. */
    static VoiceCommand fix(String text, VoiceCommand c) {
        if (text == null || c == null || text.length() > 200) return c;
        String low = text.toLowerCase(Locale.ROOT);
        if (low.indexOf("remind") < 0 && low.indexOf("yaad") < 0) return c;
        String t = clean(text);
        VoiceCommand bare = bare(t);
        if (bare != null) return bare;
        if (c.type == VoiceCommand.Type.UNKNOWN) { VoiceCommand first = daysFirst(t); if (first != null) return first; }
        VoiceCommand many = dates(withCommas(text)); // "on 5, 10 and 15 january"
        if (many == null) many = dates(t);
        if (many != null) return many;
        // "add call the bank to my to do list and remind me at 5 to do it" is two jobs, never one calendar event.
        if (c.type != VoiceCommand.Type.UNKNOWN && low.matches("(?s).*\\blist\\b.*") && listThenRemind(t, new ArrayList<>()).size() == 2) return new VoiceCommand(VoiceCommand.Type.UNKNOWN, t);
        return withoutKi(low, c);
    }

    /** As the parser reads it: small letters, no marks, no "hey jarvis" or "please" in front. */
    static String clean(String text) {
        String t = VoicePatterns.WAKE_START.matcher(HeardCleanup.tidy(text)).replaceFirst("");
        return VoicePatterns.stripRepeated(t, VoiceCommand.POLITE_START).trim();
    }

    /** As {@link #clean}, with the commas kept. */
    private static String withCommas(String text) {
        String t = Pattern.replaceAll(text.toLowerCase(Locale.ROOT), "[.!?]+", " ", "\\s*,\\s*", ", ", "\\s+", " ").trim();
        t = Pattern.replaceFirst(t, "^(?:hey\\s+|ok\\s+|okay\\s+)?(?:jarvis|kalki)\\s*,?\\s+", "");
        return VoicePatterns.stripRepeated(t, VoiceCommand.POLITE_START).trim();
    }

    /** "kal subah 7 baje yaad dilao": the English the reminder rules read, as a command; null for other words. */
    static VoiceCommand bare(String t) {
        String english = null;
        Matcher m = BARE_TIME.matcher(t);
        if (m.matches()) {
            String day = m.group(1) == null ? "" : m.group(1).equals("kal") ? "tomorrow " : m.group(1).startsWith("parso") ? "day after tomorrow " : "";
            english = "remind me " + day + at(m.group(2), m.group(3), m.group(4), m.group(5));
        } else if ((m = BARE_DATE.matcher(t)).matches()) {
            int d = Integer.parseInt(m.group(1));
            if (d < 1 || d > 31) return null;
            english = "remind me on " + (m.group(2) == null ? "the " + ReminderDates.nth(d) : d + " " + m.group(2)) + (m.group(4) == null ? " at 9 am" : " " + at(m.group(3), m.group(4), m.group(5), m.group(6))); // a day without a time: 9 in the morning, as always
        }
        if (english == null) return null;
        VoiceCommand v = VoiceCommand.parse(english);
        return v.type == VoiceCommand.Type.REMINDER || v.type == VoiceCommand.Type.REMINDER_PLAN ? v : null;
    }

    /** "at 7 am" for "subah 7", "at 6 pm" for "shaam 6"; a bare hour stays bare (the reminder rules pick its half of the day). */
    private static String at(String part, String h, String mm, String ap) {
        int hour = Integer.parseInt(h);
        if (ap == null && part != null) {
            if (part.equals("subah") || part.equals("savere")) ap = "am";
            else if (part.equals("raat") && (hour == 12 || hour < 4)) ap = "am";
            else ap = "pm";
        }
        return "at " + hour + (mm == null ? "" : ":" + mm) + (ap == null ? "" : " " + ap);
    }

    /** "every monday and thursday at 8 remind me to go to the gym" read as "remind me every monday and thursday at 8 to go to the gym". */
    static VoiceCommand daysFirst(String t) {
        Matcher m = DAYS_FIRST.matcher(t);
        if (!m.matches()) return null;
        VoiceCommand v = VoiceCommand.parse("remind me " + m.group(1) + " " + m.group(2));
        return v.type == VoiceCommand.Type.REMINDER_PLAN && !Pattern.of("\\b" + DAY + "s?\\b").matcher(v.message).find() ? v : null;
    }

    /** Two to six dated reminders with the same task, as one {@link #JOB}; null when the words are not that. */
    static VoiceCommand dates(String t) {
        // "the 2nd and 4th saturday of every month" is one monthly plan, not two dates.
        if (java.util.regex.Pattern.compile("\\d{1,2}(?:st|nd|rd|th)?\\s+(?:and|&|aur)\\s+\\d{1,2}(?:st|nd|rd|th)?\\s+" + DAY).matcher(t).find()) return null;
        List<String> parts = ReminderDates.of(t);
        if (parts == null) { String n = Spoken.numbers(t); if (!n.equals(t)) parts = ReminderDates.of(n); }
        // "remind me on 5 and 10 january": no time and no task; at 9 in the morning, and Jarvis asks what about ({@link #run}).
        if (parts == null && t.startsWith("remind me ") && !TIMED.matcher(t).find()) parts = ReminderDates.of(t + " at 9 am");
        if (parts == null || parts.size() < 2 || parts.size() > MultiTask.MAX) return null;
        List<String> specs = new ArrayList<>();
        List<Long> rings = new ArrayList<>();
        String task = null;
        long now = System.currentTimeMillis();
        for (String p : parts) {
            VoiceCommand v = VoiceCommand.parse(p);
            String spec = v.type == VoiceCommand.Type.REMINDER ? today(v, now) : v.type == VoiceCommand.Type.REMINDER_PLAN && v.when.isEmpty() ? v.target : null;
            // One "in 10 minutes", one for a number of days ("for 5 days"), or anything else goes on as before: each one alone.
            if (spec == null || v.message.trim().isEmpty() || spec.indexOf(';') >= 0 || spec.indexOf('|') >= 0) return null;
            if (task == null) task = v.message.trim();
            else if (!task.equals(v.message.trim())) return null;
            long at = RepeatSpan.first(spec, null, now, TimeZone.getDefault());
            if (rings.contains(at)) return null;
            rings.add(at);
            specs.add(spec);
        }
        return new VoiceCommand(VoiceCommand.Type.INFO, JOB, String.join(";", specs) + "|" + (TIMED.matcher(t).find() ? "" : "1") + "|" + task);
    }

    /** "date:01-01 21:00" for a reminder later today at a clock time ("today at 9 pm"); null for "in 10 minutes" and the like. */
    private static String today(VoiceCommand v, long now) {
        if (v.target == null || !v.target.matches("\\d{2}:\\d{2}") || !v.when.isEmpty() && !"12h".equals(v.when)) return null;
        long at = Reminders.todayAt(v.target, v.when, now);
        if (at <= now) return null;
        java.time.LocalDateTime d = java.time.LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(at), TimeZone.getDefault().toZoneId());
        return String.format(Locale.ROOT, "date:%02d-%02d %02d:%02d", d.getMonthValue(), d.getDayOfMonth(), d.getHour(), d.getMinute());
    }

    /** "mujhe … rent bharne ki yaad dilana": the task is "rent bharne", without the "ki". */
    private static VoiceCommand withoutKi(String low, VoiceCommand c) {
        if (c.type != VoiceCommand.Type.REMINDER && c.type != VoiceCommand.Type.REMINDER_PLAN || c.message == null || low.indexOf("yaad") < 0) return c;
        Matcher m = KI.matcher(c.message.trim());
        return m.matches() ? VoiceCommand.withMessage(c, m.group(1)) : c;
    }

    /** True for the command of several dated reminders: {@link MultiTask} leaves it whole. */
    static boolean many(VoiceCommand c) { return c != null && c.type == VoiceCommand.Type.INFO && JOB.equals(c.target); }

    // ---------- a list, then a reminder about it ----------

    /** The jobs of a sentence, with "it" in a reminder after "add milk to my list" filled in: "remind me at 6 to buy milk". */
    static List<String> listed(String text, List<String> parts) {
        if (parts == null) return null;
        if (parts.isEmpty() && text != null && text.toLowerCase(Locale.ROOT).matches("(?s).*\\blist\\b.*\\bremind me\\b.*")) return listThenRemind(clean(text), parts);
        if (parts.size() < 2) return parts;
        List<String> out = new ArrayList<>(parts);
        boolean changed = false;
        for (int i = 1; i < out.size(); i++) {
            String part = out.get(i).trim();
            if (!part.startsWith("remind me")) continue;
            VoiceCommand list = VoiceCommand.parse(out.get(i - 1));
            if (list.type != VoiceCommand.Type.LIST_ADD || list.message.trim().isEmpty()) continue;
            String filled = filled(part, list);
            if (filled != null) { out.set(i, filled); changed = true; }
        }
        return changed ? out : parts;
    }

    private static final Pattern LIST_THEN = Pattern.compile("^(add\\s+.+?\\s+(?:to|in|on|into)\\s+(?:my\\s+|the\\s+)?(?:[a-z-]+\\s+){0,2}list)\\s+(?:and|then|and then|aur)\\s+(?:also\\s+)?(remind\\s+me\\b.+)$");

    /** "add milk and eggs to my list and remind me at 6 to buy them": the "and" in the list kept it one job; now it is two. */
    private static List<String> listThenRemind(String t, List<String> none) {
        Matcher m = LIST_THEN.matcher(t);
        if (!m.matches()) return none;
        VoiceCommand list = VoiceCommand.parse(m.group(1)), r = VoiceCommand.parse(m.group(2));
        if (list.type != VoiceCommand.Type.LIST_ADD || r.type != VoiceCommand.Type.REMINDER && r.type != VoiceCommand.Type.REMINDER_PLAN) return none;
        List<String> two = new ArrayList<>();
        two.add(m.group(1));
        two.add(m.group(2));
        return listed(null, two);
    }

    /** The reminder's words with the list's items for "it" (or as its task when it has none); null when they don't fit. */
    static String filled(String part, VoiceCommand list) {
        VoiceCommand r = VoiceCommand.parse(part);
        if (r.type != VoiceCommand.Type.REMINDER && r.type != VoiceCommand.Type.REMINDER_PLAN) return null;
        List<String> things = new ArrayList<>(Arrays.asList(list.message.split("\\s*\\|\\s*")));
        things.removeIf(String::isEmpty);
        if (things.isEmpty() || things.size() > 5) return null;
        String items = joined(things), out;
        if (Reminders.NO_TASK.equals(r.message)) out = part + " to " + (list.target.startsWith("to") ? "" : "buy ") + items;
        else {
            Matcher m = IT.matcher(r.message);
            if (!m.find()) return null;
            int start = -1, end = -1;
            for (Matcher w = (list.target.startsWith("to") ? DO_IT : IT).matcher(part); w.find(); ) { start = w.start(); end = w.end(); }
            if (start < 0) for (Matcher w = IT.matcher(part); w.find(); ) { start = w.start(); end = w.end(); }
            out = part.substring(0, start) + items + part.substring(end);
        }
        VoiceCommand again = VoiceCommand.parse(out);
        return again.type == r.type && again.message.contains(things.get(0)) ? out : null;
    }

    // ---------- saying and saving ----------

    private static final String[] COUNT = {"", "one", "two", "three", "four", "five", "six"};

    /** "a", "a and b", "a, b and c". */
    static String joined(List<String> words) {
        if (words.size() == 1) return words.get(0);
        return String.join(", ", words.subList(0, words.size() - 1)) + " and " + words.get(words.size() - 1);
    }

    /** "Okay Boss, two reminders: 5 January and 10 January at 9:00 AM, pay rent." (and that 9 AM is the usual time when none was said). */
    static String words(String[] specs, String task, boolean untimed, long now) {
        List<String> days = new ArrayList<>();
        String at = null;
        boolean same = true;
        for (String spec : specs) {
            String d = day(spec, now);
            int cut = d.lastIndexOf(" at ");
            String time = cut < 0 ? "" : d.substring(cut);
            if (at == null) at = time;
            else if (!at.equals(time)) same = false;
            days.add(d);
        }
        if (same) for (int i = 0; i < days.size(); i++) { int cut = days.get(i).lastIndexOf(" at "); if (cut >= 0) days.set(i, days.get(i).substring(0, cut)); }
        String count = specs.length < COUNT.length ? COUNT[specs.length] : String.valueOf(specs.length);
        return "Okay Boss, " + count + " reminders: " + joined(days) + (same ? at : "") + ", " + task + "."
                + (untimed ? " You didn't say a time, so I set 9 in the morning, as usual." : "");
    }

    /** "5 January at 9:00 AM", "the 5th of every month at 9:00 AM"; a date that is today or tomorrow is said so. */
    static String day(String spec, long now) {
        String d = Reminders.describe(spec, now).replaceFirst("^on ", "");
        if (!spec.startsWith("date:")) return d;
        TimeZone tz = TimeZone.getDefault();
        java.time.LocalDate at = ReminderSkip.date(Reminders.next(spec, now)[0], tz), today = ReminderSkip.date(now, tz);
        String name = at.equals(today) ? "today" : at.equals(today.plusDays(1)) ? "tomorrow" : null;
        int cut = d.lastIndexOf(" at ");
        return name == null || cut < 0 ? d : name + d.substring(cut);
    }

    /** One saved reminder for a spec ("date:01-05 09:00"); null when it would never ring. Plain Java. */
    static JSONObject reminder(String spec, String task, long now, int i, TimeZone tz) throws JSONException {
        long at = RepeatSpan.first(spec, null, now, tz);
        if (at <= now) return null;
        return new JSONObject().put("id", "voice-" + now + "-" + i).put("text", task).put("at", at).put("repeat", Reminders.repeatOf(spec)).put("createdAt", now);
    }

    private static final Pattern NOTHING = Pattern.compile("^(?:cancel|nothing|no|never ?mind|leave it|kuch nahi|rehne do|vaddu|emi ledu)$");

    /** "remind me on 5 and 10 january": what about is asked once; with no answer they are set as plain reminders, as one would be. */
    private static void ask(WakeWordService s, String heard, String[] p, String[] specs, Runnable done) {
        long now = System.currentTimeMillis();
        List<String> days = new ArrayList<>();
        for (String spec : specs) { String d = day(spec, now); int cut = d.lastIndexOf(" at "); days.add(cut < 0 ? d : d.substring(0, cut)); }
        s.say("What should I remind you about on " + joined(days) + ", Boss?", () -> s.listen(r -> {
            String said = r == null || r.isEmpty() || r.get(0) == null ? "" : answer(r.get(0));
            if (NOTHING.matcher(said).matches()) { s.remember(heard, "reminders not set"); s.say("Okay Boss, I set nothing.", done); return; }
            save(s, heard, new String[]{p[0], p[1], said.isEmpty() ? Reminders.NO_TASK : said}, done);
        }));
    }

    /** "to pay rent" → "pay rent": the answer to "what should I remind you about". */
    static String answer(String said) {
        return Pattern.replaceFirst(VoicePatterns.plain(said), "^(?:remind me\\s+)?(?:to|about|that)\\s+", "", "\\s+(?:please|boss)$", "").trim();
    }

    /** Saves each of the reminders of a {@link #JOB} and says them in one sentence. Main thread. */
    static void run(WakeWordService s, String heard, String payload, Runnable done) {
        String[] p = payload == null ? new String[0] : payload.split("\\|", 3);
        if (p.length < 3 || p[0].isEmpty() || p[2].trim().isEmpty()) { s.say("Boss, I couldn't set those reminders.", done); return; }
        if (Reminders.NO_TASK.equals(p[2].trim())) ask(s, heard, p, p[0].split(";"), done);
        else save(s, heard, p, done);
    }

    private static void save(WakeWordService s, String heard, String[] p, Runnable done) {
        String[] specs = p[0].split(";");
        long now = System.currentTimeMillis();
        boolean late = false;
        List<String> set = new ArrayList<>();
        try {
            for (int i = 0; i < specs.length; i++) {
                JSONObject r = reminder(specs[i], p[2].trim(), now, i, TimeZone.getDefault());
                if (r == null) continue;
                late |= SaveReminder.save(s, r, "").endsWith(SaveReminder.LATE);
                set.add(specs[i]);
            }
        } catch (JSONException | RuntimeException e) {
            ErrorLog.ignored("RemindMore.save", e);
            s.remember(heard, "reminders not saved: " + e);
            s.say("Boss, I couldn't set those reminders.", done);
            return;
        }
        if (set.isEmpty()) { s.remember(heard, "reminders: all dates over"); s.say("Boss, those days are over, so I set nothing.", done); return; }
        s.remember(heard, set.size() + " reminders " + String.join(", ", set) + ": " + p[2]);
        String said = set.size() == 1 ? "Okay Boss, I'll remind you " + Reminders.about(p[2]) + " " + Reminders.describe(set.get(0), now) + "."
                : words(set.toArray(new String[0]), p[2].trim(), "1".equals(p[1]), now);
        s.say(said + (late ? SaveReminder.LATE : ""), done);
    }
}
