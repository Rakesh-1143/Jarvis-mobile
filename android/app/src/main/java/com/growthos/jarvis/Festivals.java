package com.growthos.jarvis;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/**
 * Festivals whose date moves each year: "how many days until Diwali", "when is Holi", "diwali kab hai",
 * "sankranti ki inka enni rojulu". Dates come from India's 2027 holiday lists (some states keep a day either side).
 * Moon-sighted festivals are said as "expected". Past the end of the list Jarvis says it doesn't have the date yet.
 * "When is the next holiday", "is tomorrow a holiday": the same list with India's fixed holidays.
 */
final class Festivals {
    private Festivals() { }

    /** {words heard, spoken name, yyyy-mm-dd, "moon" when the date depends on the moon, else more words about the day}. */
    private static final String[][] LIST = {
            {"sankranti|makar sankranti|sankranthi|pongal|bhogi", "Sankranti", "2027-01-15", ""},
            {"vasant panchami|basant panchami|vasantha panchami|saraswati puja", "Vasant Panchami", "2027-02-11", ""},
            {"maha shivaratri|maha shivratri|mahashivratri|mahashivaratri|shivaratri|shivratri", "Maha Shivaratri", "2027-03-06", ""},
            {"eid|eid ul fitr|eid al fitr|ramzan eid|ramadan eid|ramzan|ramadan", "Eid", "2027-03-10", "moon"},
            {"holi", "Holi", "2027-03-22", " Telangana, Delhi, Maharashtra and many other states keep it on Tuesday, 23 March."},
            {"dhulandi|rangwali holi", "Holi in Telangana and many other states", "2027-03-23", ""},
            {"good friday", "Good Friday", "2027-03-26", ""},
            {"easter|easter sunday", "Easter", "2027-03-28", ""},
            {"ugadi|gudi padwa|yugadi", "Ugadi", "2027-04-07", ""},
            {"ram navami|rama navami|sri rama navami|sri ram navami", "Ram Navami", "2027-04-15", ""},
            {"mahavir jayanti|mahaveer jayanti", "Mahavir Jayanti", "2027-04-19", ""},
            {"bakrid|bakri eid|eid al adha|eid ul adha|bakra eid", "Bakrid", "2027-05-17", "moon"},
            {"buddha purnima|buddha jayanti|vesak", "Buddha Purnima", "2027-05-20", ""},
            {"muharram|moharram|ashura", "Muharram", "2027-06-16", "moon"},
            {"milad un nabi|eid e milad|eid milad|mawlid", "Milad un Nabi", "2027-08-15", "moon"},
            {"raksha bandhan|rakhi|rakshabandhan", "Raksha Bandhan", "2027-08-17", ""},
            {"janmashtami|krishna janmashtami|krishnashtami|gokulashtami", "Janmashtami", "2027-08-25", ""},
            {"ganesh chaturthi|vinayaka chavithi|vinayaka chaturthi|ganesh chathurthi|ganpati", "Ganesh Chaturthi", "2027-09-04", ""},
            {"onam|thiruvonam", "Onam", "2027-09-12", ""},
            {"dussehra|dasara|dussera|vijaya dashami|vijayadashami|dashain", "Dussehra", "2027-10-09", ""},
            {"karva chauth|karwa chauth", "Karva Chauth", "2027-10-18", ""},
            {"diwali|deepavali|deepawali|divali", "Diwali", "2027-10-29", ""},
            {"bhai dooj|bhaiya dooj|bhau beej|bhai duj", "Bhai Dooj", "2027-10-31", ""},
            {"chhath|chhath puja|chath puja", "Chhath Puja", "2027-11-04", ""},
            {"guru nanak jayanti|gurpurab|guru purab", "Guru Nanak Jayanti", "2027-11-14", ""}};

    private static final String NAMES;
    static {
        StringBuilder b = new StringBuilder();
        for (String[] f : LIST) b.append(b.length() == 0 ? "" : "|").append(f[0]);
        NAMES = "(" + b + ")";
    }
    /** Days a reminder or a message can be for by name: "on diwali", "republic day ko" ({@link LaterDay}). */
    static final String DAYS = "(?:" + NAMES + "|republic day|independence day|ambedkar jayanti|gandhi jayanti|may day|valentine'?s?(?: day)?)";
    private static final Pattern ASK = Pattern.compile("^(?:how many|how much)\\s+(?:more\\s+)?days\\s+(?:are\\s+)?(?:there\\s+)?(?:left\\s+)?(?:until|till|til|to|for|before|left for|left until)\\s+(?:the\\s+|this\\s+|next\\s+)?" + NAMES + "(?:\\s+festival)?$"
            + "|^(?:when(?:'s|s| is)|what date is|which date is|what day is|on which date is|when do we celebrate|when will be)\\s+(?:the\\s+|this\\s+|this year's\\s+|next\\s+)?" + NAMES + "(?:\\s+(?:festival|this year|in 2027|2027))?$"
            + "|^" + NAMES + "\\s+(?:kab|kitne din mein|kitne din baad|kitne din me|kis din|ki date kya|ki tareekh kya|eppudu|ki inka enni rojulu|ki enni rojulu)\\s*(?:hai|ho|padega|aayega|undi|unnayi)?$"
            + "|^" + NAMES + "\\s+(?:date|kab hai|ki date)$|^(?:days|how long)\\s+(?:left\\s+|is it\\s+)?(?:until|till|to|for)\\s+" + NAMES + "$");

    private static final Pattern NEXT = Pattern.compile("^(?:(?:when(?:'s| is)|what(?:'s| is)|which is) (?:the |our |my )?)?(?:next|upcoming|coming) (?:public |bank |national |government |govt )?(?:holiday|festival)s?(?: in india)?$|^(?:agla|agli) (?:tyohar|tyohaar|chutti|holiday|festival) kab(?: hai)?$|^(?:tarvata|next) (?:pandaga|selavu) (?:eppudu|enti)$"),
            IS_IT = Pattern.compile("^(?:is (today|tomorrow) an? |(?:is there |is it |do we have )?(?:an? |any )?(?=.*(today|tomorrow)$))(?:public |national |government |govt )?(?:holidays?|festivals?)(?: today| tomorrow)?$|^(aaj|kal|ee roju|repu) (?:chutti|holiday|tyohar|selavu|pandaga)(?: hai| aa| undaa)?(?: kya)?$"),
            BANKS = Pattern.compile("^(?:(?:are|is|will) (?:the )?banks? (?:be )?(?:open|closed|shut|working)(?: on)? (today|tomorrow)|is (today|tomorrow) a bank holiday|(?:is there |is it )?(?:an? |any )?bank holidays? (today|tomorrow)|(aaj|kal|ee roju|repu) banks? (?:(?:khula|khule|khuli|band|open|holiday|closed)(?: hai| hain| hoga| rahega| rahenge| aa| untaya| untunda| undaa)?|untunda|undaa)(?: kya)?)$"),
            IN_MONTH = Pattern.compile("^(?:(?:what|which|when)(?: are| is|'s)? |list(?: of)? |tell me |show me |any |how many )?(?:the )?(?:public |bank |national |government |govt )?(?:holidays?|festivals?) (?:are |do we have )?(?:there )?(?:(?:in|for|of) )?(" + String.join("|", Dates.MONTHS) + "|this month|next month)(?: 20\\d\\d)?$");
    /** The same date every year. */
    private static final String[][] FIXED = {{"New Year's Day", "01-01"}, {"Republic Day", "01-26"}, {"Ambedkar Jayanti", "04-14"}, {"May Day", "05-01"}, {"Independence Day", "08-15"}, {"Gandhi Jayanti", "10-02"}, {"Christmas", "12-25"}};

    /** "Boss, next come New Year's Day on Friday, 1 January, and Sankranti on Friday, 15 January." Plain Java (unit-tested). */
    static String next(long now) {
        List<String[]> all = coming(now);
        if (all.isEmpty()) return "Boss, my list of holidays has ended. Update me, and I'll have the new one.";
        StringBuilder b = new StringBuilder("Boss, next come ");
        for (int i = 0; i < all.size() && i < 3; i++) b.append(i == 0 ? "" : i == Math.min(3, all.size()) - 1 ? ", and " : ", ").append(all.get(i)[0]).append(" on ").append(day(all.get(i)[1]));
        return b.append(". Your state or office may have others too.").toString();
    }

    /** "Is tomorrow a holiday". Plain Java (unit-tested). */
    static String isHoliday(boolean tomorrow, long now) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(now);
        if (tomorrow) c.add(Calendar.DAY_OF_MONTH, 1);
        String day = key(c), when = tomorrow ? "Tomorrow" : "Today";
        for (String[] f : coming(now)) if (f[1].equals(day)) return "Yes Boss. " + when + " is " + f[0] + ".";
        boolean sunday = c.get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY;
        return (sunday ? when + " is a Sunday, Boss, but no festival or national holiday on my list." : when + " isn't on my list of holidays, Boss.") + " " + next(now).replaceFirst("^Boss, next come", "Next come");
    }

    /** "Are banks open tomorrow": all banks of India close on Sundays, on the second and fourth Saturday, and on the three national days. Plain Java (unit-tested). */
    static String banks(boolean tomorrow, long now) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(now);
        if (tomorrow) c.add(Calendar.DAY_OF_MONTH, 1);
        String day = key(c), when = tomorrow ? "tomorrow" : "today", closed = "Banks are closed " + when + ", Boss. It's ", name = "";
        int nth = (c.get(Calendar.DAY_OF_MONTH) + 6) / 7;
        for (String[] f : coming(now)) if (f[1].equals(day) && !name.matches("Republic Day|Independence Day|Gandhi Jayanti")) name = f[0];
        if (c.get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY) return closed + "a Sunday.";
        if (c.get(Calendar.DAY_OF_WEEK) == Calendar.SATURDAY && nth % 2 == 0) return closed + "the " + (nth == 2 ? "second" : "fourth") + " Saturday of the month.";
        if (name.matches("Republic Day|Independence Day|Gandhi Jayanti")) return closed + name + ".";
        if (!name.isEmpty()) return "Boss, " + when + " is " + name + ". Banks are closed for it in many states, so ask your branch.";
        return "Banks should be open " + when + ", Boss. Your state may have a holiday that isn't on my list.";
    }

    /** "Holidays in January": the ones on the list in the next month of that name (1 to 12). Plain Java (unit-tested). */
    static String inMonth(int month, long now) {
        List<String> found = new ArrayList<>();
        String year = "", in = cap(Dates.MONTHS[month - 1]);
        for (String[] f : coming(now)) {
            if (Integer.parseInt(f[1].substring(5, 7)) != month || !year.isEmpty() && !f[1].startsWith(year)) continue;
            year = f[1].substring(0, 4);
            found.add(f[0] + " on " + day(f[1]).replace(" " + in, ""));
        }
        if (found.isEmpty()) return "Boss, my list has no festival or national holiday in " + in + ". Your state or office may have one.";
        String last = found.remove(found.size() - 1);
        return "Boss, in " + in + " " + year + " there's " + (found.isEmpty() ? "" : String.join(", ", found) + " and ") + last + ". Your state or office may have others too.";
    }

    /** {name, yyyy-mm-dd} from today on, the first one first. */
    private static List<String[]> coming(long now) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(now);
        String today = key(c);
        List<String[]> all = new ArrayList<>();
        for (String[] f : LIST) if (f[2].compareTo(today) >= 0) all.add(new String[]{f[1], f[2]});
        for (int y = c.get(Calendar.YEAR); y <= c.get(Calendar.YEAR) + 1; y++) for (String[] f : FIXED) if ((y + "-" + f[1]).compareTo(today) >= 0) all.add(new String[]{f[0], y + "-" + f[1]});
        all.sort((a, b) -> a[1].compareTo(b[1]));
        return all;
    }

    private static String key(Calendar c) { return String.format(Locale.ROOT, "%04d-%02d-%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH)); }

    /** "Friday, 1 January" */
    private static String day(String date) {
        String[] p = date.split("-");
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(Integer.parseInt(p[0]), Integer.parseInt(p[1]) - 1, Integer.parseInt(p[2]));
        return cap(Reminders.DAYS[(c.get(Calendar.DAY_OF_WEEK) + 5) % 7]) + ", " + c.get(Calendar.DAY_OF_MONTH) + " " + cap(Dates.MONTHS[c.get(Calendar.MONTH)]);
    }

    /** {"INFO", "moto14:fest", spoken name}, or null. Plain Java (unit-tested). */
    static String[] parse(String t) {
        if (t == null || t.length() > 70) return null;
        if (NEXT.matcher(t).matches()) return new String[]{"INFO", "moto14:fest", "next"};
        Matcher is = IS_IT.matcher(t);
        if (is.matches()) return new String[]{"INFO", "moto14:fest", first(is).matches("tomorrow|kal|repu") ? "tomorrow" : "today"};
        if ((is = BANKS.matcher(t)).matches()) return new String[]{"INFO", "moto14:fest", first(is).matches("tomorrow|kal|repu") ? "banks tomorrow" : "banks today"};
        if ((is = IN_MONTH.matcher(t)).matches()) return new String[]{"INFO", "moto14:fest", "in " + is.group(1)};
        Matcher m = ASK.matcher(t);
        if (!m.matches()) return null;
        String heard = first(m);
        for (String[] f : LIST) if (heard.matches("(?:" + f[0] + ")")) return new String[]{"INFO", "moto14:fest", f[1]};
        return null;
    }

    /** The next date of a day in {@link #DAYS}, with the words around it ("on diwali", "republic day ko"); null past the end of the list. */
    static LocalDate on(String said, LocalDate today) {
        String name = Pattern.replaceAll(said.trim(), "^on\\s+|\\s+(?:ko|roju|naadu|nadu|ke din)$", "");
        for (String[] f : LIST) if (name.matches("(?:" + f[0] + ")") && f[2].compareTo(today.toString()) >= 0) return LocalDate.parse(f[2]);
        String day = name.startsWith("valentine") ? "02-14" : null;
        for (String[] f : FIXED) if (f[0].equalsIgnoreCase(name)) day = f[1];
        if (day == null) return null;
        LocalDate d = LocalDate.parse(today.getYear() + "-" + day);
        return d.isBefore(today) ? d.plusYears(1) : d;
    }

    /** The first group that matched. */
    private static String first(Matcher m) {
        for (int i = 1; i <= m.groupCount(); i++) if (m.group(i) != null) return m.group(i);
        return "";
    }

    /** "Boss, Diwali is in 318 days, on Friday, 29 October 2027." Plain Java (unit-tested). */
    static String words(String name, long now) {
        if (name.equals("next")) return next(now);
        if (name.equals("today") || name.equals("tomorrow")) return isHoliday(name.equals("tomorrow"), now);
        if (name.startsWith("banks ")) return banks(name.endsWith("tomorrow"), now);
        if (name.startsWith("in ")) {
            Calendar c = Calendar.getInstance();
            c.setTimeInMillis(now);
            if (name.equals("in next month")) c.add(Calendar.MONTH, 1);
            int named = java.util.Arrays.asList(Dates.MONTHS).indexOf(name.substring(3));
            return inMonth(named < 0 ? c.get(Calendar.MONTH) + 1 : named + 1, now);
        }
        Calendar today = Calendar.getInstance();
        today.setTimeInMillis(now);
        String todayKey = String.format(Locale.ROOT, "%04d-%02d-%02d", today.get(Calendar.YEAR), today.get(Calendar.MONTH) + 1, today.get(Calendar.DAY_OF_MONTH));
        for (String[] f : LIST) {
            if (!f[1].equals(name) || f[2].compareTo(todayKey) < 0) continue;
            String[] p = f[2].split("-");
            Calendar c = Calendar.getInstance();
            c.clear();
            c.set(Integer.parseInt(p[0]), Integer.parseInt(p[1]) - 1, Integer.parseInt(p[2]));
            Calendar t0 = Calendar.getInstance();
            t0.clear();
            t0.set(today.get(Calendar.YEAR), today.get(Calendar.MONTH), today.get(Calendar.DAY_OF_MONTH));
            long days = Math.round((c.getTimeInMillis() - t0.getTimeInMillis()) / 86_400_000.0);
            String on = cap(Reminders.DAYS[(c.get(Calendar.DAY_OF_WEEK) + 5) % 7]) + ", " + c.get(Calendar.DAY_OF_MONTH) + " "
                    + cap(Dates.MONTHS[c.get(Calendar.MONTH)]) + " " + c.get(Calendar.YEAR);
            boolean sighted = f[3].equals("moon");
            String moon = sighted ? " It depends on the moon, so it can move by a day." : f[3];
            // Muharram and Good Friday are days of mourning: nobody is wished a happy one.
            if (days == 0) return "Boss, " + name + " is today" + (name.matches("Muharram|Good Friday") ? "." : "! Happy " + name.replaceFirst(" in .*", "") + "!") + moon;
            if (days == 1) return "Boss, " + name + " is tomorrow, " + on + "." + moon;
            return "Boss, " + name + (sighted ? " is expected in " : " is in ") + days + " days, on " + on + "." + moon;
        }
        return "Boss, I don't have the date for the next " + name + " yet. Ask me with a search, like: search when is " + name + ".";
    }

    private static String cap(String w) { return Character.toUpperCase(w.charAt(0)) + w.substring(1); }
}
