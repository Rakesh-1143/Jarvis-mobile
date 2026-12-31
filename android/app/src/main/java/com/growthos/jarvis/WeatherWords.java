package com.growthos.jarvis;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * The weather on any of the next 15 days, and at an hour or a part of a day, with the words in any order: "will it rain on
 * sunday", "weather day after tomorrow in goa", "kal mumbai mein barish hogi kya", "aadivaram varsham padutunda", "will it
 * rain at 5 pm", "weather tomorrow evening", "next 3 days weather". Every word has to be one of these questions' own words,
 * a day, an hour or one place; anything else is left alone. A question about rain is answered with yes or no first.
 * {@link SkyInfo} asks the weather service. Plain Java but for the JSON it is given (WeatherWordsTest).
 */
final class WeatherWords {
    private WeatherWords() { }

    private static final Pattern RAIN = Pattern.compile("\\b(?:rain|rains|raining|rainy|barish|baarish|barsaat|bearish|varsham|varshaalu|vaana|vana|umbrella|raincoat|chh?ata|chh?aata|chh?atri|godugu)\\b");
    private static final Pattern TOPIC = Pattern.compile("\\b(?:weather|forecast|temperature|mausam|mosam|mousam|vaa?th?aa?var(?:aa?)?[nm]am|sunny|cloudy|stormy|how\\s+(?:hot|cold)|(?:be|it)\\s+(?:hot|cold|humid|windy)|garmi|thand|enda|chali)\\b");
    private static final Set<String> OWN = new HashSet<>(Arrays.asList(("weather forecast temperature mausam mosam mousam vatavaranam vaatavaranam vathavaranam vatavarnam vatavaranamu rain rains raining rainy sunny cloudy stormy hot cold humid windy garmi thand thandi enda endalu chali barish baarish barsaat varsham vaana vana umbrella raincoat chhata chata chhatri chatri godugu"
            + " what whats what's is are the a an will would it it's its be being going go to gonna like how hows how's do does did i we you need should carry take bring there any chance chances of have expected likely possible today's this's degrees outside out report update updates details tell me us show check give get please now right currently for on at in of and high low max min maximum minimum"
            + " kya kaisa kaisi kaise kitna kitni rahega rahegi rahenge hoga hogi honge hai hain ho rahi raha rahe thi ka ki ke ko mein me main par pe batao bata bolo bol dikhao sunao do dijiye chahiye lena le jaana jana jaaun padega padegi girega giregi aayega aayegi aaegi abhi bahar zyada sab"
            + " ela yela undi untundi undha unda untunda undabotundi padutunda paduthunda padthunda padutundi paduthundi padthundi padataya vastunda vasthunda vastundi vasthundi vastadha vasthadha vachindi vastaya kurustunda kurusthunda kurustundi entha yentha enti emundi emiti cheppu cheppandi chepu chudu lo ki ku ni teesukellala teesukuvellala kavala kaavala kavali avasarama bayata ippudu ippudi ekkuva chala untaya undaya").split(" ")));
    private static final Pattern NOW_DAY = Pattern.compile("(?<![a-z])(?:(today|tonight|aaj|ivv?ala|ivv?aala|ee\\s?roju|eeroju|ee\\s+ratri|aaj\\s+raat)|(?<!day after )(tomorrow|tmrw|kal|repu|repati))(?:'s|\\s+(?:ka|ki|ke|ko|ku))?(?![a-z])");
    private static final Pattern PART = Pattern.compile("(?<![a-z])(?:in\\s+the\\s+|this\\s+)?(?:(?<m>morning|subah|savere|udayam|poddunna|poddunne)|(?<a>afternoon|noon|dopahar|madh?yah?nam)|(?<e>evening|shaam|sham|saa?yantram|saa?yankalam)|(?<n>night|tonight|raat|ratri|raatri))(?:\\s+(?:ko|ki|ku|mein|me|lo))?(?![a-z])");
    private static final Pattern HOUR = Pattern.compile("(?<![a-z\\d])(?:(?:at|by|around|after)\\s+(\\d{1,2})(?:[:.](\\d{2}))?\\s*(am|pm|o'?\\s?clock)?|(\\d{1,2})(?:[:.](\\d{2}))?\\s*(am|pm|baje|bajey|gantalaku|gantalaki|gantala\\s+ki))(?:\\s+ko)?(?![a-z\\d])");
    private static final Pattern DAYS = Pattern.compile("(?<![a-z\\d])(?:(?:for\\s+)?(?:the\\s+)?(?:next|coming|agle|aane\\s+wale|vac+h+e|raabo?ye)\\s+)?(\\d{1,2}|two|three|four|five|seven|ten|do|teen|chaar|char|paanch|rendu|moodu|naalugu|aidu)\\s+(?:days?|din|dino|dinon|rojulu|rojula)(?:'s|\\s+(?:ka|ki|ke|lo|mein))?(?![a-z])|(?:for\\s+)?(?:the\\s+)?(?:next\\s+)?(few|couple\\s+of)\\s+days");
    private static final Pattern WEEK = Pattern.compile("(?<![a-z])(?:for\\s+|in\\s+)?(?:(next|agle|agla|vac+h+e|raabo?ye)|this|is|ee|the)\\s+(?:week|hafte|hafta|vaa?ram)(?:'s|\\s+(?:ka|ki|ke|lo|mein))?(?![a-z])");
    /** Words before or after a place. */
    private static final Set<String> BEFORE = new HashSet<>(Arrays.asList("in", "at", "for")), AFTER = new HashSet<>(Arrays.asList("mein", "me", "lo", "ka", "ki", "ke"));

    static final int MOST = 15; // the weather service's forecast has 16 days, today included

    /** WEATHER for now and for tomorrow, INFO "moto14:sky" with "on:DATE", "at:DATE HH-HH" or "days:DATE:N", "|", 1 for a question about rain, "|", the place; or null. t: plain small Latin letters. */
    static VoiceCommand parse(String t, VoiceCommand now, LocalDate today) {
        boolean nextWeek = now.type == VoiceCommand.Type.INFO && "moto14:sky".equals(now.target) && now.message.startsWith("week|") && t.matches(".*\\bnext\\s+week\\b.*"); // read as this week
        if (t.length() > 90 || now.type != VoiceCommand.Type.UNKNOWN && now.type != VoiceCommand.Type.WEATHER && !nextWeek) return null;
        boolean rain = RAIN.matcher(t).find();
        if (!rain && !TOPIC.matcher(t).find()) return null;
        LocalDate from = null;
        int days = 1, h1 = -1, h2 = -1;
        boolean said = false;
        Matcher m = DAYS.matcher(t);
        if (m.find()) {
            days = m.group(2) != null ? 3 : count(m.group(1));
            from = today.plusDays(1); t = cut(t, m); said = true;
        } else if ((m = WEEK.matcher(t)).find()) {
            boolean next = m.group(1) != null;
            LocalDate monday = today.with(java.time.temporal.TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).plusWeeks(next ? 1 : 0);
            from = next ? monday : today; days = next ? 7 : (int) java.time.temporal.ChronoUnit.DAYS.between(today, monday.plusDays(6)) + 1;
            if (days < 3) days = 7; // "this week" on a Saturday: the days ahead
            t = cut(t, m); said = true;
        } else {
            LaterDay.Day d = LaterDay.find(t, today, 0);
            boolean night = false;
            if (d != null && d.problem == null && d.date != null) { from = d.date; t = t.substring(0, d.start) + " " + t.substring(d.end).replaceFirst("^'s", ""); }
            else if ((m = NOW_DAY.matcher(t)).find()) { from = m.group(1) != null ? today : today.plusDays(1); night = m.group().matches(".*(?:tonight|ratri|raat).*"); t = cut(t, m); }
            if ((m = HOUR.matcher(t)).find()) {
                int g = m.group(1) != null ? 1 : 4, h = Integer.parseInt(m.group(g));
                String half = m.group(g + 2) == null ? "" : m.group(g + 2);
                Matcher p = PART.matcher(t);
                boolean late = p.find() && p.group("m") == null;
                if (h > 23 || h == 0 && half.isEmpty()) return null;
                if (half.equals("pm") && h < 12 || late && h < 12 || !half.equals("am") && !half.equals("pm") && p.reset().find() == false && h >= 1 && h <= 6) h += 12;
                if (half.equals("am") && h == 12) h = 0;
                h1 = h2 = h % 24;
                t = cut(t, m);
                if ((p = PART.matcher(t)).find()) t = cut(t, p);
            } else if ((m = PART.matcher(t)).find()) {
                h1 = m.group("m") != null ? 7 : m.group("a") != null ? 12 : m.group("e") != null ? 17 : 20;
                h2 = m.group("m") != null ? 11 : m.group("a") != null ? 16 : m.group("e") != null ? 20 : 23;
                t = cut(t, m);
            } else if (night) { h1 = 20; h2 = 23; }
        }
        String city = place(t);
        if (city == null) return null;
        if (from == null) from = today;
        String end = "|" + (rain ? 1 : 0) + "|" + city;
        if (said) return sky("days:" + from + ":" + days + end);
        if (h1 >= 0) return sky("at:" + from + " " + h1 + "-" + h2 + end);
        if (from.equals(today)) return new VoiceCommand(VoiceCommand.Type.WEATHER, city, "");
        return from.equals(today.plusDays(1)) ? new VoiceCommand(VoiceCommand.Type.WEATHER, city, "tomorrow") : sky("on:" + from + end);
    }

    private static VoiceCommand sky(String what) { return new VoiceCommand(VoiceCommand.Type.INFO, "moto14:sky", what); }
    private static String cut(String t, Matcher m) { return (t.substring(0, m.start()) + " " + t.substring(m.end())).replaceAll("\\s+", " ").trim(); }

    private static int count(String w) {
        String[] n = {"two|do|rendu", "three|teen|moodu", "four|chaa?r|naalugu", "five|paanch|aidu", "six", "seven", "eight", "nine", "ten"};
        for (int i = 0; i < n.length; i++) if (w.matches(n[i])) return i + 2;
        return Math.max(1, Math.min(MOST, Integer.parseInt(w)));
    }

    /** The place among the words left ("" when there is none), or null when a word is neither one of the question's own nor part of one place. */
    private static String place(String rest) {
        String[] w = rest.trim().split("\\s+");
        int first = -1, last = -1;
        for (int i = 0; i < w.length; i++) {
            if (w[i].isEmpty() || OWN.contains(w[i])) continue;
            if (first < 0) first = i; else if (i != last + 1) return null;
            last = i;
        }
        if (first < 0) return "";
        if (last - first > 2) return null;
        String city = String.join(" ", Arrays.copyOfRange(w, first, last + 1)).replaceFirst("'s$", "");
        boolean marked = first > 0 && BEFORE.contains(w[first - 1]) || last + 1 < w.length && AFTER.contains(w[last + 1]) || w[last].endsWith("'s");
        if (WeatherAsk.place(city) == null) return null;
        return marked || CityNames.known(city) || WorldClock.zone(city) != null ? city : null;
    }

    // ---------- the answers ----------

    /** "is it raining", "varsham padutunda": the owner wants to know about rain. heard: as it was said, in any script. */
    static boolean asksRain(String heard) {
        if (heard == null) return false;
        String t = TeluguScript.has(heard) ? TeluguScript.latin(heard) : HindiScript.has(heard) ? HindiScript.latin(heard) : heard;
        return RAIN.matcher(t.toLowerCase(Locale.ROOT)).find();
    }

    /** "Yes Boss, rain is likely. ", "Maybe, Boss. " or "Probably not, Boss. " from the chance of rain in percent; "" when it isn't known. */
    static String lead(int chance) { return chance < 0 ? "" : chance >= 60 ? "Yes Boss, rain is likely. " : chance >= 30 ? "Maybe, Boss. " : "Probably not, Boss. "; }

    /** A sentence that starts with "Boss, " after a lead: "Maybe, Boss. Tomorrow in Goa looks …". */
    static String after(String lead, String sentence) {
        if (lead.isEmpty() || !sentence.startsWith("Boss, ")) return sentence;
        return lead + WakeWordService.cap(sentence.substring(6));
    }

    static String dayName(LocalDate day, LocalDate today) {
        long n = java.time.temporal.ChronoUnit.DAYS.between(today, day);
        String name = day.getDayOfWeek().getDisplayName(TextStyle.FULL, Locale.ENGLISH);
        return n == 0 ? "today" : n == 1 ? "tomorrow" : n < 7 ? name : name + " " + day.getDayOfMonth() + " " + day.getMonth().getDisplayName(TextStyle.FULL, Locale.ENGLISH);
    }

    /** "Boss, Sunday in Hyderabad looks partly cloudy, with a high of 31 and a low of 19, and a 40 percent chance of rain." */
    static String dayWords(String place, JSONObject d, LocalDate day, boolean rain, LocalDate today) throws Exception {
        JSONArray time = d.getJSONArray("time"), max = d.getJSONArray("temperature_2m_max"), min = d.getJSONArray("temperature_2m_min"), codes = d.optJSONArray("weather_code"), wet = d.optJSONArray("precipitation_probability_max");
        for (int i = 0; i < time.length(); i++) {
            if (!day.toString().equals(time.getString(i)) || max.isNull(i) || min.isNull(i)) continue;
            int chance = wet == null || wet.isNull(i) ? -1 : wet.optInt(i, -1), code = codes == null || codes.isNull(i) ? -1 : codes.optInt(i, -1);
            return after(rain ? lead(chance) : "", "Boss, " + dayName(day, today) + " in " + place + (code < 0 ? " has" : " looks " + Weather.forecastWord(code) + ", with") + " a high of " + Math.round(max.getDouble(i)) + " and a low of " + Math.round(min.getDouble(i))
                    + (chance < 0 ? "." : ", and " + percent(chance) + " chance of rain."));
        }
        return "Boss, there's no forecast for " + dayName(day, today) + " in " + place + " yet. It goes about two weeks ahead.";
    }

    /** "Boss, this evening in Pune looks cloudy, around 26 degrees, with a 35 percent chance of rain." for the hours h1 to h2. */
    static String hourWords(String place, JSONObject h, LocalDate day, int h1, int h2, boolean rain, LocalDate today) throws Exception {
        JSONArray time = h.getJSONArray("time"), temp = h.getJSONArray("temperature_2m"), codes = h.optJSONArray("weather_code"), wet = h.optJSONArray("precipitation_probability");
        int chance = -1, code = -1, n = 0;
        double sum = 0;
        for (int i = 0; i < time.length(); i++) {
            String at = time.getString(i);
            if (!at.startsWith(day.toString()) || at.length() < 13 || temp.isNull(i)) continue;
            int hour = Integer.parseInt(at.substring(11, 13));
            if (hour < h1 || hour > h2) continue;
            sum += temp.getDouble(i); n++;
            if (wet != null && !wet.isNull(i)) chance = Math.max(chance, wet.optInt(i, -1));
            if (codes != null && !codes.isNull(i)) code = Math.max(code, codes.optInt(i, -1)); // the wettest hour names the sky
        }
        String name = dayName(day, today), when;
        if (h1 == h2) when = (name.equals("today") ? "" : name + " ") + "at " + (h1 % 12 == 0 ? 12 : h1 % 12) + (h1 < 12 ? " AM" : " PM");
        else { String part = h1 == 7 ? "morning" : h1 == 12 ? "afternoon" : h1 == 17 ? "evening" : "night"; when = name.equals("today") ? part.equals("night") ? "tonight" : "this " + part : name + " " + part; }
        if (n == 0) return "Boss, there's no forecast for " + when + " in " + place + ".";
        return after(rain ? lead(chance) : "", "Boss, " + when + " in " + place + " it looks " + (code < 0 ? "" : Weather.forecastWord(code) + ", ") + "around " + Math.round(sum / n) + " degrees" + (chance < 0 ? "." : ", with " + percent(chance) + " chance of rain."));
    }

    /** "Boss, the next 3 days in Goa: highs 28 to 31, lows 22 to 24. Rain is likely on Friday and Saturday." */
    static String spanWords(String place, JSONObject d, LocalDate from, int days, LocalDate today) throws Exception {
        JSONArray time = d.getJSONArray("time"), max = d.getJSONArray("temperature_2m_max"), min = d.getJSONArray("temperature_2m_min"), wet = d.optJSONArray("precipitation_probability_max");
        long hiLo = Long.MAX_VALUE, hiHi = Long.MIN_VALUE, loLo = Long.MAX_VALUE, loHi = Long.MIN_VALUE;
        List<String> rainy = new ArrayList<>();
        int found = 0;
        for (int i = 0; i < time.length(); i++) {
            LocalDate day = LocalDate.parse(time.getString(i));
            if (day.isBefore(from) || !day.isBefore(from.plusDays(days)) || max.isNull(i) || min.isNull(i)) continue;
            long hi = Math.round(max.getDouble(i)), lo = Math.round(min.getDouble(i));
            hiLo = Math.min(hiLo, hi); hiHi = Math.max(hiHi, hi); loLo = Math.min(loLo, lo); loHi = Math.max(loHi, lo);
            if (wet != null && !wet.isNull(i) && wet.optInt(i) >= 50) rainy.add(dayName(day, today));
            found++;
        }
        boolean week = days == 7 && from.getDayOfWeek() == DayOfWeek.MONDAY && from.isAfter(today);
        String span = week ? "next week" : from.equals(today) ? "the rest of this week" : "the next " + (days == 1 ? "day" : days + " days");
        if (found == 0) return "Boss, I couldn't get the forecast for " + span + " in " + place + ".";
        return "Boss, " + span + " in " + place + ": highs " + range(hiLo, hiHi) + ", lows " + range(loLo, loHi) + "." + (rainy.isEmpty() ? " No rain is expected." : " Rain is likely on " + Lists.join(rainy) + ".");
    }

    private static String range(long a, long b) { return a == b ? String.valueOf(a) : a + " to " + b; }
    /** "a 40 percent", "an 80 percent" ("an 8", "an 11", "an 18"). */
    static String percent(int n) { return n == 0 ? "no" : (n == 8 || n == 11 || n == 18 || n >= 80 && n < 90 ? "an " : "a ") + n + " percent"; }
}
