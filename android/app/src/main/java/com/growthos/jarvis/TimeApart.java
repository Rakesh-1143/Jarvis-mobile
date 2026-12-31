package com.growthos.jarvis;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Two clocks at once: "what's the time difference between india and london", "how far behind is london", "when it's 5 pm here
 * what time is it in new york", "5 pm est in ist", "india mein 5 baje to london mein kitne baje"; and "is it night in new york",
 * "what day is it in tokyo", "which time zone is london in". The places and the time are found wherever they stand; every other
 * word must belong to such a question, else the sentence is about something else. From the phone's own time zones. Plain Java (unit-tested).
 */
final class TimeApart {
    private TimeApart() { }

    static final String JOB = "moto14:zones";

    private static final Map<String, String> ALSO = new HashMap<>(), CITY = new HashMap<>();
    static {
        for (String x : ("indian=india;american=america;british=uk;australian=australia;japanese=japan;chinese=china;german=germany;canadian=canada;korean=korea;"
                + "here=;yahan=;yaha=;ikkada=;mana=;hamara=;hamare=;my=;our=;local=").split(";")) ALSO.put(x.substring(0, x.indexOf('=')), x.substring(x.indexOf('=') + 1));
        for (String x : ("america=New York;usa=New York;us=New York;united states=New York;est=New York;edt=New York;eastern time=New York;east coast=New York;nyc=New York;pst=Los Angeles;pdt=Los Angeles;pacific time=Los Angeles;"
                + "west coast=Los Angeles;la=Los Angeles;cst=Chicago;cdt=Chicago;central time=Chicago;mst=Denver;mountain time=Denver;ist=India;bst=London;cet=Berlin;cest=Berlin;jst=Tokyo;sgt=Singapore;aest=Sydney;aedt=Sydney;"
                + "australia=Sydney;canada=Toronto;russia=Moscow;brazil=Sao Paulo;indonesia=Jakarta;mexico=Mexico City;uk=the UK;united kingdom=the UK;uae=the UAE;emirates=the UAE;utc=UTC;gmt=GMT;saudi=Saudi Arabia").split(";")) CITY.put(x.substring(0, x.indexOf('=')), x.substring(x.indexOf('=') + 1));
    }

    private static Set<String> set(String words) { return new HashSet<>(Arrays.asList(words.split(" "))); }
    /** Words of a question about the time somewhere, in English, Hindi and Telugu. */
    private static final Set<String> NOW = set("what what's whats is are it it's its the a time times timing current currently now right at of in and also tell show give me please can could you do does will be clock which there "
            + "mein me main mai ka ki ke ko kya hai hain h ho hua kitna kitne kitni baje abhi aur batao bolo bata samay waqt lo la ku mariyu enta entha enti ippudu cheppu cheppandi undi ayindi ayyindi avutundi samayam gantala gantalu");
    private static final Set<String> MORE = set("to from when while if then with between into on for convert change translate how many much far hours hour behind ahead difference diff gap same as than compared run runs would so "
            + "hota hoti hote hoga hogi honge bajte bajenge se jab toh tab tho agar kab fark phark antar aage peeche ghante ghanta ti madhya ayithe aythe ayte aite ante appudu akkada wahan teda tedaa bheda bhedam mundu venaka venakala unnadi untundi avuthundi avtundi avutadi enni gantalaki gantalaku");
    private static final Set<String> PARTS = set("day daytime night nighttime morning evening afternoon dark late still already or ya din raat subah shaam dopahar pagalu pagala ratri ratra raatri udayam udayama sayantram saayantram leda na");
    private static final Set<String> DAY = set("day date today today's todays tareekh tarikh roju din aaj ivala kaunsa kaunsi kaun konsa si sa"), ZONE = set("zone timezone zones am i we use uses have has follow kaunsa kaunsi konsa");

    private static final Pattern ABOUT = Pattern.compile("\\b(?:behind|ahead|time|times|timing|timezone|hours?|clock|samay|waqt|samayam|ghante|gantalu|baje|day|date|night|morning|evening|afternoon|daytime|dark|late|raat|din|subah|shaam|ratri|udayam|pagalu|pagala|[epcm][sd]t|ist|gmt|utc)\\b");
    private static final Pattern AT = Pattern.compile("\\b(?:(\\d{1,2})(?:[.:]([0-5]\\d))?(?![\\d:])(?:\\s*([ap])\\.?\\s?m\\b\\.?)?(?:\\s*(?:o'?\\s?clock|baje|gantalaki|gantalaku|gantalu|gantala))?(?!\\s*(?:hours?|hrs?|ghante|ghanta|minutes?|and a half|\\.))|(noon|midnight))(?![a-z])");
    private static final Pattern APART = Pattern.compile("\\b(?:difference|diff|gap|fark|phark|antar|teda|tedaa|bheda|bhedam)\\b"), SIDE = Pattern.compile("\\b(?:ahead|behind|aage|peeche|mundu|venaka|venakala)\\b"), CLOCK = Pattern.compile("\\b(?:time|hours?|clock|samay|waqt|samayam|ghante|ghanta|gantalu|gantala)\\b");
    private static final Pattern BEFORE = Pattern.compile("(?<!in )@(\\d)(?: (?:time|mein|me|main|mai|lo|la|ka|ki|ke))?(?: (?:is|has|ka time|time))? #"), AFTER = Pattern.compile("# (in |at |on |ka |ki |ke )?@(\\d)"), INTO = Pattern.compile("# (?:to|into) @(\\d)");

    /** {@link #JOB} with "gap|a|b", "at|17:00|from|to", "part|place|night", "day|place" or "zone|place" (no name: here), WORLD_TIME for one more way to ask it, or null. */
    static VoiceCommand parse(String heard, VoiceCommand.Type read) {
        if (heard == null || heard.length() > 110 || !ABOUT.matcher(heard).find()) return null;
        String t = AlarmChange.numbers(Pattern.replaceAll(heard, "[?,]", " ", "\\s+", " ").trim());
        Matcher at = AT.matcher(t);
        String time = null;
        if (at.find()) {
            time = at.group(4) != null ? at.group(4).equals("noon") ? "12:00" : "00:00" : clock(Integer.parseInt(at.group(1)), at.group(2) == null ? 0 : Integer.parseInt(at.group(2)), at.group(3));
            if (time == null) return null;
            t = Pattern.replaceAll(t.substring(0, at.start()) + "# " + t.substring(at.end()), "\\s+", " ").trim();
        }
        List<String> places = new ArrayList<>();
        String s = marked(t.split(" "), places);
        boolean zone = Pattern.matches(".*\\btime ?zones?\\b.*", s);
        int far = 0;
        for (String p : places) if (!p.isEmpty()) far++;
        if (zone) return time == null && places.size() <= 1 && (far == 1 || s.matches(".*\\b(?:my|our|am i|are we|here|mera|naa)\\b.*|.*@1.*")) && own(s, NOW, ZONE) ? job("zone", far == 1 ? places.get(0) : "") : null;
        if (far == 0 || places.size() > 3) return null;
        if (CLOCK.matcher(s).find() && APART.matcher(s).find() || SIDE.matcher(s).find() && s.matches(".*\\b(?:time|hours?|clock|far|much|samay|ghante|gantalu)\\b.*")) {
            if (places.size() > 2 || time != null || !own(s.replaceAll("\\b\\d{1,2}(?:\\.5)?(?: and a half)?(?= (?:hours?|ghante|gantalu)\\b)", " "), NOW, MORE)) return null;
            return places.size() == 2 ? job("gap", places.get(0), places.get(1)) : job("gap", places.get(0), "");
        }
        if (time != null) {
            if (places.size() > 2 || !own(s, NOW, MORE)) return null;
            boolean asks = places.size() == 2 || s.matches(".*\\b(?:time|what|what's|whats|convert|change|kitne|kitna|entha|enta|enni|kya|samay|samayam)\\b.*") || heard.matches(".*\\b(?:[epcm][sd]t|gmt|utc)\\b.*");
            if (!asks) return null;
            int from = -1;
            Matcher m = BEFORE.matcher(s);
            if (m.find() && (places.size() == 2 || !m.group().matches("@\\d time #"))) from = Integer.parseInt(m.group(1));
            else if ((m = AFTER.matcher(s)).find() && (places.size() == 2 || m.group(1) == null)) from = Integer.parseInt(m.group(2));
            else if (places.size() == 2 && !(m = INTO.matcher(s)).find()) return null;
            else if (places.size() == 2) from = 3 - Integer.parseInt(m.group(1));
            if (places.size() == 1) return from == 1 ? job("at", time, places.get(0), "") : job("at", time, "", places.get(0));
            return job("at", time, places.get(from - 1), places.get(2 - from));
        }
        if (places.size() == 1 && own(s, NOW, DAY) && Pattern.matches(".*\\b(?:day|date|tareekh|tarikh|roju|din)\\b.*", s) && Pattern.matches(".*\\b(?:what|what's|whats|which|kya|enti|kaunsa|kaunsi|konsa|kaun|tell)\\b.*", s) && !Pattern.matches(".*\\b(?:or|ya|leda)\\b.*", s)) return job("day", places.get(0));
        if (places.size() == 1 && own(s, NOW, PARTS) && Pattern.matches("is (?:it|that)\\b.*|.*\\b(?:hai|undi|or|ya|leda|na|kya)\\b.*|.*\\b(?:pagala|ratra|udayama)$", s)) {
            String part = null;
            int n = 0;
            for (String w : s.split(" ")) { String p = part(w); if (p != null && !p.equals(part)) { n++; part = p; } }
            if (n > 0) return job("part", places.get(0), n == 1 ? part : "");
        }
        if (read != VoiceCommand.Type.UNKNOWN || far < places.size() || !own(s, NOW) || !s.matches(".*\\b(?:time|clock|samay|waqt|samayam|baje)\\b.*")) return null;
        return new VoiceCommand(VoiceCommand.Type.WORLD_TIME, String.join(" and ", places));
    }

    private static final Pattern THEN_AT = Pattern.compile("^(?:(?:and|aur|what about|how about|or) )*(?:at |if it's |when it's )?(\\d{1,2}(?:[.: ][0-5]\\d)?(?: ?[ap]m| ?baje| ?o'clock)?|noon|midnight)(?: ki| ku| ko)?(?: kuda| bhi| too)?$");

    /** "and dubai", "what about new york", "and at 6 pm" after such an answer: the same question about that place or that time. city: the place these words name, or null. */
    static VoiceCommand next(String payload, String t, String city) {
        String[] p = payload.split("\\|", -1);
        if (city == null) {
            Matcher m = THEN_AT.matcher(t);
            if (!p[0].equals("at") || !m.matches()) return null;
            VoiceCommand at = parse("what time is it in london at " + m.group(1), VoiceCommand.Type.UNKNOWN); // reads the hour
            return at == null ? null : job("at", at.message.split("\\|")[1], p[2], p[3]);
        }
        if (p[0].equals("gap")) return job("gap", city, home(p[1]) ? p[1] : p[2]);
        if (p[0].equals("at")) return p[3].isEmpty() || home(p[3]) && !home(p[2]) ? job("at", p[1], city, p[3]) : job("at", p[1], p[2], city);
        p[1] = city;
        return job(p);
    }
    private static boolean home(String place) { ZoneId z = place.isEmpty() ? null : WorldClock.zone(place); return z == null || z.getId().equals("Asia/Kolkata"); }

    private static VoiceCommand job(String... parts) { return new VoiceCommand(VoiceCommand.Type.INFO, JOB, String.join("|", parts)); }

    /** The sentence with "@1", "@2" for its places, which are added to the list ("" is here). */
    private static String marked(String[] w, List<String> places) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < w.length; i++) {
            String found = null;
            int n = Math.min(3, w.length - i);
            for (; n >= 1 && found == null; n--) {
                String p = Pattern.replaceFirst(String.join(" ", Arrays.copyOfRange(w, i, i + n)), "'s$", "");
                if (n == 1 && (NOW.contains(p) && !p.equals("la") || MORE.contains(p) || PARTS.contains(p) || DAY.contains(p) || ZONE.contains(p) || p.equals("#"))) continue;
                String before = i == 0 ? "" : w[i - 1], after = i + n >= w.length ? "" : w[i + n];
                if (p.equals("us") && before.matches("behind|of|with|than|from|as")) found = "";
                else if (p.equals("la")) found = before.matches("in|to|at|between|is") || after.equals("time") ? p : null;
                else if (ALSO.containsKey(p)) found = Pattern.matches("mana|hamara|hamare|my|our|local", p) && !after.equals("time") ? null : ALSO.get(p);
                else if (WorldClock.zone(p) != null) found = p;
                if (found != null) break;
            }
            if (found == null) { b.append(w[i]).append(' '); continue; }
            places.add(found);
            b.append('@').append(places.size()).append(' ');
            i += n - 1;
        }
        return b.toString().trim();
    }

    @SafeVarargs private static boolean own(String s, Set<String>... known) {
        next:
        for (String w : s.split(" ")) {
            if (w.isEmpty() || w.equals("#") || w.startsWith("@")) continue;
            for (Set<String> k : known) if (k.contains(w)) continue next;
            return false;
        }
        return true;
    }

    /** "17:00", or "5:00?" when neither morning nor evening was said. */
    private static String clock(int h, int m, String half) {
        if (h > 23 || half != null && (h == 0 || h > 12)) return null;
        if (half != null) h = h % 12 + (half.equals("p") ? 12 : 0);
        return half == null && h >= 1 && h <= 12 ? h + ":" + two(m) + "?" : two(h) + ":" + two(m);
    }

    private static String part(String w) {
        switch (w) {
            case "day": case "daytime": case "din": case "pagalu": case "pagala": return "day";
            case "night": case "nighttime": case "dark": case "late": case "raat": case "ratri": case "ratra": case "raatri": return "night";
            case "morning": case "subah": case "udayam": case "udayama": return "morning";
            case "afternoon": case "dopahar": return "afternoon";
            case "evening": case "shaam": case "sayantram": case "saayantram": return "evening";
            default: return null;
        }
    }

    // ---------- the answer ----------

    static String answer(String payload, Instant now, ZoneId here) {
        String[] p = payload.split("\\|", -1);
        switch (p[0]) {
            case "gap": return gap(p[1], p[2], now, here);
            case "at": return at(p[1], p[2], p[3], now, here);
            case "zone": return zone(p[1], now, here);
            default:
                ZonedDateTime there = now.atZone(place(p[1], here));
                String in = p[1].isEmpty() ? "here" : "in " + name(p[1]), date = there.getDayOfWeek().getDisplayName(TextStyle.FULL, Locale.ENGLISH) + ", " + there.getDayOfMonth() + " " + there.getMonth().getDisplayName(TextStyle.FULL, Locale.ENGLISH);
                if (p[0].equals("day")) return "Boss, it's " + date + " " + in + ", and " + said(there.toLocalTime()) + " there.";
                int h = there.getHour();
                String part = h >= 4 && h < 12 ? "morning" : h >= 12 && h < 17 ? "afternoon" : h >= 17 && h < 20 ? "evening" : "night";
                String day = there.getDayOfWeek().getDisplayName(TextStyle.FULL, Locale.ENGLISH);
                if (p[2].isEmpty()) return "Boss, it's " + part + " " + in + ": " + said(there.toLocalTime()) + " on " + day + ".";
                boolean yes = p[2].equals("day") ? h >= 6 && h < 18 : p[2].equals(part);
                return (yes ? "Yes Boss, it's " : "No Boss, it's ") + said(there.toLocalTime()) + " " + in + ", " + day + (yes ? "." : " " + part + ".");
        }
    }

    private static String gap(String a, String b, Instant now, ZoneId here) {
        ZoneId za = place(a, here), zb = place(b, here);
        if (seconds(za, now) == seconds(here, now) && seconds(zb, now) != seconds(here, now)) { String x = a; a = b; b = x; ZoneId z = za; za = zb; zb = z; } // what is asked about is the other place
        int d = seconds(za, now) - seconds(zb, now);
        String there = up(name(a)), than = b.isEmpty() ? "you" : name(b);
        if (d == 0) return "Boss, " + name(a) + " and " + (b.isEmpty() ? "you" : name(b)) + " have the same time.";
        return there + " is " + length(d) + (d > 0 ? " ahead of " : " behind ") + than + ", Boss. It's " + said(now.atZone(za).toLocalTime()) + " there now.";
    }

    private static String at(String time, String from, String to, Instant now, ZoneId here) {
        ZoneId zf = place(from, here), zt = place(to, here);
        ZonedDateTime there = now.atZone(zf);
        boolean open = time.endsWith("?");
        String[] hm = time.replace("?", "").split(":");
        LocalTime asked = LocalTime.of(Integer.parseInt(hm[0]) % 24, Integer.parseInt(hm[1]));
        if (open) { // "at 5": the next 5 o'clock
            asked = LocalTime.of(asked.getHour() % 12, asked.getMinute());
            if (!asked.isAfter(there.toLocalTime()) && !asked.plusHours(12).isBefore(there.toLocalTime())) asked = asked.plusHours(12);
        }
        LocalDate day = there.toLocalDate();
        ZonedDateTime then = day.atTime(asked).atZone(zf).withZoneSameInstant(zt);
        long days = java.time.temporal.ChronoUnit.DAYS.between(day, then.toLocalDate());
        return "When it's " + said(asked) + " " + (from.isEmpty() ? "here" : "in " + name(from)) + ", it's " + said(then.toLocalTime()) + (days > 0 ? " the next day" : days < 0 ? " the day before" : "") + " " + (to.isEmpty() ? "here" : "in " + name(to)) + ", Boss.";
    }

    private static String zone(String p, Instant now, ZoneId here) {
        ZoneId z = place(p, here);
        String called = java.util.TimeZone.getTimeZone(z).getDisplayName(z.getRules().isDaylightSavings(now), java.util.TimeZone.LONG, Locale.ENGLISH);
        int s = seconds(z, now);
        return (p.isEmpty() ? "Boss, your phone is" : "Boss, " + name(p) + " is") + " on " + called + (s == 0 ? "." : ", " + length(s) + (s > 0 ? " ahead of" : " behind") + " UTC.");
    }

    private static ZoneId place(String p, ZoneId here) { ZoneId z = p.isEmpty() ? here : WorldClock.zone(p); return z == null ? here : z; }
    private static int seconds(ZoneId z, Instant now) { return now.atZone(z).getOffset().getTotalSeconds(); }
    private static String two(int n) { return n < 10 ? "0" + n : String.valueOf(n); }
    private static String said(LocalTime t) { return DailyBriefing.spokenTime(t.getHour(), t.getMinute()); }
    private static String up(String s) { return Character.toUpperCase(s.charAt(0)) + s.substring(1); }

    /** "5 hours 30 minutes" */
    static String length(int seconds) {
        int a = Math.abs(seconds) / 60, h = a / 60, m = a % 60;
        return (h > 0 ? h + (h == 1 ? " hour" : " hours") : "") + (h > 0 && m > 0 ? " " : "") + (m > 0 ? m + " minutes" : "");
    }

    /** The city whose clock is meant, "New York" for "america" and "est", or the name with capitals. */
    static String name(String place) {
        if (place.isEmpty()) return "here";
        String p = CityNames.english(place), city = CITY.get(p);
        if (city != null) return city;
        StringBuilder b = new StringBuilder();
        for (String w : p.trim().split("\\s+")) b.append(b.length() > 0 ? " " : "").append(up(w));
        return b.toString();
    }
}
