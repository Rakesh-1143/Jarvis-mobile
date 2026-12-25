package com.growthos.jarvis;

import android.content.Context;
import java.io.IOException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * "I changed the gas cylinder" is noted with the day, and "when did I last change the gas cylinder" says how long ago that
 * was. The same notes answer "how many times did I go to the gym this month" and "what's my gym streak". Hindi and Telugu
 * wordings are kept under the same English verb, so a note made in one language is found in another. Only the chores and
 * routines listed here are noted: other sentences starting with "I" are conversation. Jarvis only repeats what it was
 * told. Kept on the phone. Plain Java (unit-tested) except {@link #answer}.
 */
final class LastTime {
    private LastTime() { }

    static final String FILE = "last_time.json";
    static final int MAX = 600;

    /** {verb as asked, as told, other English forms, Hindi and Telugu forms that end the sentence}. "do" also covers going. */
    private static final String[][] VERBS = {
            {"change", "changed", "replace|replaced|swap|swapped", "badla|badli|badle|badal diya|badal di|badal liya|change kiya|change ki|change kar diya|change karaya|marchanu|marcha|marchesanu|change chesanu"},
            {"service", "serviced", "", "service kiya|service ki|service karaya|service karayi|service karwaya|service karwayi|servicing karayi|service cheyinchanu|service chesanu|servicing cheyinchanu"},
            {"clean", "cleaned", "", "saaf kiya|saaf ki|saaf kiye|saaf kar diya|clean kiya|clean ki|clean chesanu|shubhram chesanu"},
            {"wash", "washed", "", "dhoya|dhoyi|dhoye|dho diya|dho di|dho liya|wash kiya|wash ki|kadiganu|wash chesanu|uthikanu"},
            {"water", "watered", "", ""},
            {"pay", "paid", "", "bhara|bhari|bhar diya|bhar di|pay kiya|pay ki|pay kar diya|kattanu|kattesanu|pay chesanu"},
            {"renew", "renewed", "", "renew kiya|renew karaya|renew karwaya|renew chesanu|renew cheyinchanu"},
            {"recharge", "recharged", "", "recharge kiya|recharge karaya|recharge kar diya|recharge chesanu|recharge cheyinchanu"},
            {"refill", "refilled", "fill|filled", ""},
            {"repair", "repaired", "fix|fixed", "theek karaya|theek karwaya|repair karaya|repair karwaya|repair kiya|repair cheyinchanu"},
            {"donate", "donated", "", "donate kiya|donate chesanu"},
            {"do", "did", "went to|went for|go to|go for|gone to|visit|visited|get|got|gotten|cut|trim|trimmed|finish|finished|complete|completed|done", "kaate|kate|katwaya|katwaye|kiya|ki|kar liya|kar li|gaya|gayi|gaya tha|karaya|karwaya|chesanu|chesa|vellanu|vella|velli vachanu|cheyinchanu|cheyinchukunnanu"}};

    /** "do", "go to", "get" say little by themselves, so they are noted only with one of these. */
    private static final Pattern ROUTINE = Pattern.compile("\\b(?:gym|workout|work out|exercise|yoga|meditation|dhyanam|pranayama|cardio|push ?ups|swimming|walk|walking|run|running|jog|jogging|cycling|temple|mandir|gudi|church|mosque|masjid|gurudwara|pooja|puja|namaz|prayer"
            + "|doctor|dentist|hospital|check ?up|blood test|eye test|sugar test|bp test|vaccine|vaccination|injection|physiotherapy|haircut|hair cut|hair|nails|beard|grass|lawn|shave|facial|salon|saloon|parlou?r|barber|massage|laundry|homework|dishes|cleaning|backup|back up|servicing|service|oil change|puncture|pest control|fast|fasting|upvas|upavasam)\\b");
    /** The rest of a sentence that is talk, not a chore: feelings, reasons, other people's news, a day this can't keep. */
    private static final Pattern NOT_A_THING = Pattern.compile("\\b(?:it|that|this|them|him|her|you|your|mind|plan|plans|subject|topic|name|attention|nothing|something|anything|everything|mistake|wrong|because|but|if|so|why|how|what|who|when|then|want|think|feel|about|i|not|never|nahi|ledu"
            + "|tomorrow|week|month|year|monday|tuesday|wednesday|thursday|friday|saturday|sunday|january|february|march|april|june|july|august|september|october|november|december|ago|before|after|every|always|will|should|password|pin|otp|kab|kitni|kitna|eppudu|enni|kya)\\b|\\d");

    private static final String WHEN = "(?: (today|just now|now|this morning|this evening|yesterday|last night|day before yesterday|the day before yesterday|(\\d{1,3}) days? ago|a week ago|aaj|kal|ninna|ivala|eeroju))?";
    private static final Pattern LOG = Pattern.compile("^(?:(?:log|note) that )?(?:(today|yesterday) )?i(?: have|'ve)?(?: just| already| finally)? (" + forms(1) + ") (.+?)" + WHEN + "$");
    private static final String I = "(?:maine|mainne|main|mai|nenu)", DAY = "(aaj|kal|parso|ivala|ivvala|eeroju|ee roju|ninna|monna)";
    private static final Pattern LOG_HI = Pattern.compile("^(?:" + DAY + " )?" + I + " (?:" + DAY + " )?(.+?) (" + forms(3) + ")(?: hai| tha| thi)?$");

    private static final Pattern LAST = Pattern.compile("^(?:when did i|when(?:'s| is| was) the last time (?:that )?i|how long (?:has it been |is it |ago )?(?:since i|did i)|how many days (?:has it been |is it )?since i|do you remember when i)(?: last)?(?: have)? (" + forms(1) + ") (.+?)(?: last| last time)?$");
    private static final Pattern LAST_HI = Pattern.compile("^(?:" + I + " )?(?:last time |pichli baar |aakhri baar |chivari sari )?(?:" + I + " )?(.+?) (?:kab|eppudu|last time kab|chivariga eppudu) (" + forms(3) + ")(?: tha| thi| the| hai)?$");
    private static final String SPAN = "(?: (today|this week|this month|last month|this year|so far))?";
    private static final Pattern COUNT = Pattern.compile("^how many (?:times|days) (?:did i|have i|i)(?: have)? (" + forms(1) + ") (.+?)" + SPAN + "$");
    private static final Pattern COUNT_HI = Pattern.compile("^(?:" + I + " )?(?:(is hafte|is mahine|pichle mahine|is saal|ee varam|ee nela|gata nela|ee samvatsaram) )?(?:" + I + " )?(.+?) (?:kitni baar|kitne din|enni sarlu|ennisarlu|enni rojulu) (" + forms(3) + ")(?: hai| tha)?$");
    private static final Pattern STREAK = Pattern.compile("^(?:what(?:'s| is) |how long is |tell me |show (?:me )?|check )?(?:my|mera|meri|naa) (.+?) streak(?: kya hai| kitna hai| kitni hai| batao| entha| cheppu| now)?$");
    private static final Pattern UNDO = Pattern.compile("^(?:delete|remove|undo) (?:the |my )?last log(?: entry)?$");
    private static final Pattern MAYBE = Pattern.compile("\\bi\\b|\\bi'|main|mai |nenu| kab | eppudu |kitn| enni|streak|last log");

    private static String forms(int from) {
        List<String> all = new ArrayList<>();
        for (String[] v : VERBS) {
            if (from == 1) { all.add(v[0]); all.add(v[1]); }
            for (String f : v[from == 1 ? 2 : 3].split("\\|")) if (!f.isEmpty()) all.add(f);
        }
        all.sort((a, b) -> b.length() - a.length()); // "went to" before "went"
        return String.join("|", all);
    }

    private static int verb(String said) {
        for (int i = 0; i < VERBS.length; i++) {
            if (VERBS[i][0].equals(said) || VERBS[i][1].equals(said)) return i;
            for (int f = 2; f < 4; f++) if (Arrays.asList(VERBS[i][f].split("\\|")).contains(said)) return i;
        }
        throw new IllegalArgumentException(said);
    }

    /** Payload "last|did|DAYS AGO|VERB|THING", "last|when||VERB|THING", "last|count|SPAN|VERB|THING", "last|streak|||THING" or "last|undo|||". */
    static String[] parse(String t) {
        if (!MAYBE.matcher(t).find()) return null;
        if (UNDO.matcher(t).matches()) return LifeLog.info("last|undo|||");
        Matcher m = STREAK.matcher(t);
        if (m.matches()) return LifeLog.info("last|streak|||" + thing(m.group(1)));
        if ((m = LAST.matcher(t)).matches()) return made("when", "", m.group(1), m.group(2));
        if ((m = COUNT.matcher(t)).matches()) return made("count", span(m.group(3)), m.group(1), m.group(2));
        if ((m = LAST_HI.matcher(t)).matches()) return made("when", "", m.group(2), m.group(1));
        if ((m = COUNT_HI.matcher(t)).matches()) return made("count", span(m.group(1)), m.group(3), m.group(2));
        if ((m = LOG.matcher(t)).matches()) return made("did", ago(m.group(4) != null ? m.group(4) : m.group(1), m.group(5)), m.group(2), m.group(3));
        if ((m = LOG_HI.matcher(t)).matches()) return made("did", ago(m.group(1) != null ? m.group(1) : m.group(2), null), m.group(4), m.group(3));
        return null;
    }

    private static String[] made(String kind, String extra, String said, String object) {
        String o = thing(object);
        int v = verb(said);
        if (o.isEmpty() || o.split(" ").length > 5 || NOT_A_THING.matcher(o).find()) return null;
        if (VERBS[v][0].equals("do") && !ROUTINE.matcher(o).find()) return null;
        return LifeLog.info("last|" + kind + "|" + extra + "|" + VERBS[v][0] + "|" + o);
    }

    private static String span(String said) {
        if (said == null || said.equals("so far")) return "";
        return said.matches("is hafte|ee varam") ? "this week" : said.matches("is mahine|ee nela") ? "this month" : said.matches("pichle mahine|gata nela") ? "last month" : said.matches("is saal|ee samvatsaram") ? "this year" : said;
    }

    private static String ago(String when, String days) {
        if (days != null) return days;
        if (when == null) return "0";
        return when.equals("a week ago") ? "7" : when.matches("(?:the )?day before yesterday|parso|monna") ? "2" : when.matches("yesterday|last night|kal|ninna") ? "1" : "0";
    }

    /** "my gas cylinder" → "gas cylinder"; "bijli ka bill" → "electricity bill". */
    private static String thing(String o) {
        return o.trim().replaceFirst("^(?:the|my|our|a|an|some|mera|meri|mere|apna|apni|apne|naa|na|maa) ", "").replaceFirst(" (?:ko|ki|ku|ka|ni|lo|mein|me|again)$", "")
                .replaceAll("\\b(?:bijli|current|karentu)(?: ka| ki)? bill\\b", "electricity bill").replaceAll("\\bpani ka bill\\b", "water bill").replaceAll("\\b(?:gaadi|gadi|gaari)\\b", "car")
                .replaceAll("\\bhair cut\\b", "haircut").replaceAll("\\b(?:mandir|gudi|gudiki)\\b", "temple").replaceAll("\\bgymki\\b", "gym").trim();
    }

    private static final Set<String> SMALL = new HashSet<>(Arrays.asList("the", "my", "a", "an", "of", "for", "to", "in", "at", "ka", "ki", "ke", "ko", "and", "some", "today"));

    private static Set<String> words(String o) {
        Set<String> out = new HashSet<>();
        for (String w : o.split(" ")) if (!SMALL.contains(w)) out.add(w.length() > 3 && w.endsWith("s") && !w.endsWith("ss") ? w.substring(0, w.length() - 1) : w);
        return out;
    }

    /** Every word asked about is in the note: "gym" finds "morning gym", but "bike" never finds "car". */
    private static boolean same(JSONObject o, String verb, String thing) throws JSONException {
        return (verb.isEmpty() || verb.equals(o.getString("verb"))) && words(o.getString("what")).containsAll(words(thing));
    }

    private static LocalDate day(JSONObject o) throws JSONException { return LocalDate.parse(o.getString("day")); }

    /** "changed the gas cylinder"; "did" fits none of gym, temple and haircut, so those are said without a verb (""). */
    private static String told(String verb, String thing) {
        for (String[] v : VERBS) if (v[0].equals(verb) && !verb.equals("do")) return "you " + v[1] + " the " + thing;
        return "";
    }

    /** Applies one job to the list (changed in place) and gives the words to say. Plain Java, unit-tested. */
    static String apply(JSONArray a, String payload, LocalDate today) throws JSONException {
        String[] p = payload.split("\\|", -1);
        String kind = p[0], verb = p[2], thing = p[3];
        if (kind.equals("undo")) {
            if (a.length() == 0) return "Boss, there's nothing in the log to delete.";
            JSONObject last = (JSONObject) a.remove(a.length() - 1);
            return "Deleted the note about " + last.getString("what") + ", Boss.";
        }
        JSONObject latest = null;
        TreeSet<LocalDate> days = new TreeSet<>();
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.getJSONObject(i);
            if (!same(o, verb, thing)) continue;
            days.add(day(o));
            if (latest == null || !day(o).isBefore(day(latest))) latest = o;
        }
        String told = told(verb, thing);
        if (kind.equals("did")) {
            LocalDate on = today.minusDays(Integer.parseInt(p[1]));
            LocalDate before = days.lower(on);
            a.put(new JSONObject().put("day", on.toString()).put("verb", verb).put("what", thing));
            while (a.length() > MAX) a.remove(0);
            days.add(on);
            int run = streak(days, today);
            return "Noted, Boss. " + LifeLog.cap(told.isEmpty() ? thing + " done" : told) + " " + when(on, today) + "."
                    + (run > 1 ? " That's " + run + " days in a row." : before != null ? " The time before was " + when(before, on.equals(today) ? today : null) + "." : "");
        }
        if (latest == null) return "Boss, you haven't told me about that yet. When it's done, just say: " + example(verb, thing) + ".";
        if (kind.equals("when")) {
            LocalDate on = day(latest);
            return "Boss, " + (told.isEmpty() ? "your last " + thing + " that you told me about was " : "you told me " + told + " ") + when(on, today) + ".";
        }
        if (kind.equals("streak")) {
            int run = streak(days, today);
            if (run == 0) return "Boss, there's no " + thing + " streak right now. The last one was " + when(days.last(), today) + ".";
            return "Boss, your " + thing + " streak is " + run + (run == 1 ? " day" : " days") + "." + (days.contains(today) ? "" : " You haven't told me about today yet.");
        }
        LocalDate from = LocalDate.MIN, to = today;
        switch (p[1]) {
            case "today": from = today; break;
            case "this week": from = today.with(java.time.DayOfWeek.MONDAY); break;
            case "this month": from = today.withDayOfMonth(1); break;
            case "last month": to = today.withDayOfMonth(1).minusDays(1); from = to.withDayOfMonth(1); break;
            case "this year": from = today.withDayOfYear(1); break;
            default:
        }
        int n = 0;
        for (int i = 0; i < a.length(); i++) { JSONObject o = a.getJSONObject(i); if (same(o, verb, thing) && !day(o).isBefore(from) && !day(o).isAfter(to)) n++; }
        return "Boss, you told me about " + thing + " " + (n == 1 ? "once" : n + " times") + (p[1].isEmpty() ? " so far" : " " + p[1]) + ". The last was " + when(days.last(), today) + ".";
    }

    private static String example(String verb, String thing) {
        for (String[] v : VERBS) if (v[0].equals(verb) && !verb.equals("do")) return "I " + v[1] + " the " + thing;
        return "I did " + thing;
    }

    /** Days in a row up to today, or up to yesterday while today isn't over. */
    static int streak(TreeSet<LocalDate> days, LocalDate today) {
        LocalDate d = days.contains(today) ? today : today.minusDays(1);
        int n = 0;
        while (days.contains(d)) { n++; d = d.minusDays(1); }
        return n;
    }

    /** "today", "yesterday", "34 days ago, on 19 November"; with no today, only the date. */
    private static String when(LocalDate d, LocalDate today) {
        String date = "on " + d.format(DateTimeFormatter.ofPattern(today != null && d.getYear() != today.getYear() ? "d MMMM yyyy" : "d MMMM", Locale.ENGLISH));
        if (today == null) return date;
        long n = ChronoUnit.DAYS.between(d, today);
        return n == 0 ? "today" : n == 1 ? "yesterday" : n + " days ago, " + date;
    }

    static synchronized String answer(Context c, String payload, long now) throws IOException, JSONException {
        JSONArray a = LifeLog.load(c, FILE);
        String before = a.toString(), words = apply(a, payload, Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate());
        if (!a.toString().equals(before)) LifeLog.save(c, FILE, a);
        return words;
    }
}
