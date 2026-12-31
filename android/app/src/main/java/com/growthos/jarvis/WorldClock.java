package com.growthos.jarvis;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.TextStyle;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** "what time is it in London", "time in Dubai", "New York time": offline, from the phone's own time zone data. Plain Java (unit-tested). */
final class WorldClock {
    private WorldClock() { }

    private static final Pattern ASK = Pattern.compile("^(?:what(?:'s|s| is)?\\s+(?:the\\s+)?(?:time|current time)|what time is it|tell me the time|time|current time)\\s+(?:now\\s+)?in\\s+(.+?)(?:\\s+(?:now|right now))?$"
            + "|^(?:what(?:'s|s| is)\\s+(?:the\\s+)?)?(?:local\\s+)?time\\s+(?:now\\s+)?(?:in|at)\\s+(.+)$|^([a-z ]{3,20}?)\\s+time(?: now)?$");

    private static final Map<String, String> PLACES = new HashMap<>();
    static {
        String[][] p = {
                {"india|hyderabad|delhi|new delhi|mumbai|bangalore|bengaluru|chennai|kolkata|pune|vizag|visakhapatnam|vijayawada|warangal|ist", "Asia/Kolkata"},
                {"london|uk|england|britain|united kingdom|scotland", "Europe/London"},
                {"new york|nyc|new jersey|boston|washington|washington dc|miami|atlanta|florida|east coast|toronto|eastern time", "America/New_York"},
                {"chicago|dallas|houston|texas|austin|central time", "America/Chicago"},
                {"denver|phoenix|arizona|mountain time", "America/Denver"},
                {"los angeles|la|san francisco|california|seattle|silicon valley|san jose|bay area|vancouver|west coast|pacific time", "America/Los_Angeles"},
                {"america|usa|us|united states", "America/New_York"},
                {"canada", "America/Toronto"},
                {"dubai|abu dhabi|uae|emirates|sharjah", "Asia/Dubai"},
                {"saudi|saudi arabia|riyadh|jeddah|mecca|makkah", "Asia/Riyadh"},
                {"qatar|doha", "Asia/Qatar"}, {"kuwait", "Asia/Kuwait"}, {"oman|muscat", "Asia/Muscat"}, {"bahrain", "Asia/Bahrain"},
                {"singapore", "Asia/Singapore"}, {"malaysia|kuala lumpur", "Asia/Kuala_Lumpur"}, {"thailand|bangkok", "Asia/Bangkok"},
                {"indonesia|jakarta", "Asia/Jakarta"}, {"philippines|manila", "Asia/Manila"}, {"vietnam|hanoi|ho chi minh", "Asia/Ho_Chi_Minh"},
                {"china|beijing|shanghai", "Asia/Shanghai"}, {"hong kong", "Asia/Hong_Kong"}, {"taiwan|taipei", "Asia/Taipei"},
                {"japan|tokyo", "Asia/Tokyo"}, {"korea|south korea|seoul", "Asia/Seoul"},
                {"australia|sydney|melbourne|canberra", "Australia/Sydney"}, {"perth", "Australia/Perth"}, {"new zealand|auckland", "Pacific/Auckland"},
                {"pakistan|karachi|lahore|islamabad", "Asia/Karachi"}, {"bangladesh|dhaka", "Asia/Dhaka"}, {"nepal|kathmandu", "Asia/Kathmandu"},
                {"sri lanka|colombo", "Asia/Colombo"}, {"maldives", "Indian/Maldives"},
                {"germany|berlin|munich|frankfurt", "Europe/Berlin"}, {"france|paris", "Europe/Paris"}, {"italy|rome|milan", "Europe/Rome"},
                {"spain|madrid|barcelona", "Europe/Madrid"}, {"netherlands|amsterdam|holland", "Europe/Amsterdam"}, {"ireland|dublin", "Europe/Dublin"},
                {"switzerland|zurich|geneva", "Europe/Zurich"}, {"russia|moscow", "Europe/Moscow"}, {"turkey|istanbul", "Europe/Istanbul"},
                {"egypt|cairo", "Africa/Cairo"}, {"kenya|nairobi", "Africa/Nairobi"}, {"south africa|johannesburg|cape town", "Africa/Johannesburg"},
                {"nigeria|lagos", "Africa/Lagos"}, {"brazil|sao paulo|rio", "America/Sao_Paulo"}, {"mexico|mexico city", "America/Mexico_City"},
                {"hawaii|honolulu", "Pacific/Honolulu"}, {"alaska", "America/Anchorage"}, {"utc|gmt", "UTC"}};
        for (String[] row : p) for (String name : row[0].split("\\|")) PLACES.put(name, row[1]);
    }

    /** The place asked about, or null when the sentence is not a world-time question. */
    static String place(String t) {
        Matcher m = ASK.matcher(t);
        if (!m.matches()) return null;
        String p = (m.group(1) != null ? m.group(1) : m.group(2) != null ? m.group(2) : m.group(3)).replaceFirst("^the\\s+", "").trim();
        if (m.group(3) != null && zone(p) == null) return null; // "screen time", "prime time": not a place
        return p;
    }

    /** Time zone for a city or country, or null. Also any zone whose city name matches ("Europe/Lisbon" for "lisbon"). */
    static ZoneId zone(String place) {
        String p = CityNames.english(place.toLowerCase(Locale.ROOT).trim());
        String id = PLACES.get(p);
        if (id == null) for (String z : ZoneId.getAvailableZoneIds()) {
            int slash = z.lastIndexOf('/');
            if (slash > 0 && z.substring(slash + 1).replace('_', ' ').toLowerCase(Locale.ROOT).equals(p)) { id = z; break; }
        }
        return id == null ? null : ZoneId.of(id);
    }

    /** "In London it's 6:05 AM, Monday. That's 4 hours 30 minutes behind you." */
    static String say(String place, Instant now, ZoneId here) {
        ZoneId z = zone(place);
        place = CityNames.english(place);
        StringBuilder name = new StringBuilder();
        for (String w : place.trim().split("\\s+")) {
            if (name.length() > 0) name.append(' ');
            name.append(w.length() <= 3 && place.trim().split("\\s+").length == 1 ? w.toUpperCase(Locale.ROOT) : Character.toUpperCase(w.charAt(0)) + w.substring(1));
        }
        if (z == null) return "Boss, I don't know the time zone for " + place + ".";
        ZonedDateTime there = now.atZone(z), mine = now.atZone(here);
        int h = there.getHour() % 12 == 0 ? 12 : there.getHour() % 12;
        String clock = h + ":" + String.format(Locale.ROOT, "%02d", there.getMinute()) + (there.getHour() < 12 ? " AM" : " PM");
        String day = there.toLocalDate().equals(mine.toLocalDate()) ? "" : ", " + there.getDayOfWeek().getDisplayName(TextStyle.FULL, Locale.ENGLISH);
        int diff = there.getOffset().getTotalSeconds() - mine.getOffset().getTotalSeconds();
        String gap;
        if (diff == 0) gap = "Same time as you.";
        else {
            int a = Math.abs(diff) / 60, hh = a / 60, mm = a % 60;
            gap = "That's " + (hh > 0 ? hh + (hh == 1 ? " hour" : " hours") : "") + (hh > 0 && mm > 0 ? " " : "") + (mm > 0 ? mm + " minutes" : "") + (diff > 0 ? " ahead of you." : " behind you.");
        }
        return "In " + name + " it's " + clock + day + ". " + gap;
    }
}
