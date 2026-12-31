package com.growthos.jarvis;

import java.util.Calendar;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Sky and air, from the same free weather service as "what's the weather": "what time is sunset", "when does the sun
 * rise tomorrow", "what's the air quality", "AQI in Delhi", "weather this week", "will it rain this weekend".
 */
final class SkyInfo {
    private SkyInfo() { }

    private static final String CITY = "(?:\\s+(?:in|at|for)\\s+([a-z][a-z ]{1,30}?))?";
    private static final String WHEN = "(?:\\s+(today|tomorrow|tonight|this evening))?";
    private static final Pattern SUN = Pattern.compile("^(?:what time is|when is|when's|what's the time of|what is the time of|tell me the)?\\s*(?:the\\s+)?(sunset|sunrise)(?:\\s+time)?" + WHEN + CITY + WHEN + "$"
            + "|^(?:what time does|when does|when will)\\s+the\\s+sun\\s+(set|rise|come up|go down)" + WHEN + CITY + WHEN + "$"
            + "|^(?:aaj\\s+)?(?:suraj|sooraj|surya)\\s+kab\\s+(dhalega|doobega|dubega|dhalta hai|niklega|ugega|nikalta hai)(?:\\s+aaj)?$|^(?:aaj\\s+)?(sunset|sunrise)\\s+(?:kab|kitne baje|eppudu|enni gantalaki)\\s*(?:hai|hoga|ho|undi)?$");
    private static final Pattern AIR = Pattern.compile("^(?:what(?:'s| is)|how(?:'s| is)|check|tell me|show me)?\\s*(?:the\\s+)?(?:air quality(?:\\s+index)?|aqi|air pollution|pollution(?:\\s+level)?)(?:\\s+(?:today|now|right now|level))?" + CITY + "(?:\\s+(?:today|now))?$"
            + "|^is the air (?:quality )?(?:good|bad|clean|safe|okay|ok)(?:\\s+(?:today|now|outside))?" + CITY + "$"
            + "|^(?:aaj\\s+)?(?:hawa|havaa|hava)\\s+(?:kaisi|kitni saaf|kitni kharab)\\s+hai$|^(?:aaj\\s+)?(?:pollution|aqi|pradushan)\\s+(?:kitna|kaisa|entha|ela)\\s*(?:hai|undi)?$");
    private static final Pattern WEEK = Pattern.compile("^(?:what(?:'s| is|'ll be| will be)\\s+|how(?:'s| is| will be)\\s+)?(?:the\\s+)?(?:weather|forecast)(?:\\s+(?:like|forecast|going to be|gonna be))?\\s+(?:for\\s+|this\\s+|for the\\s+|over the\\s+|on the\\s+|in the\\s+|in\\s+|next\\s+)?(week|weekend|next 7 days|next seven days|coming week|next few days|coming days)" + CITY + "$"
            + "|^(?:weekly|7 day|seven day|this week's|weekend) (?:weather|forecast)" + CITY + "$"
            + "|^(?:will it|is it going to|is it gonna)\\s+rain\\s+(?:this|over the|on the|next)\\s+(week|weekend)" + CITY + "$"
            + "|^(?:is|iss)\\s+(?:hafte|hafta)\\s+(?:ka|ki)\\s+(?:mausam|weather)(?:\\s+(?:kaisa|kaise)\\s+(?:hai|rahega))?$|^hafte\\s+bhar\\s+ka\\s+mausam$|^(?:ee|ee\\s+)?vaaram\\s+(?:weather|vatavaranam)(?:\\s+(?:ela|yela)\\s+(?:undi|untundi))?$");

    /** {"INFO", "moto14:sky", "sunset|0|city", "aqi||city", "week||city", "weekend||city"}, or null. Plain Java (unit-tested). */
    static String[] parse(String t) {
        if (t == null || t.length() > 70) return null;
        Matcher m = SUN.matcher(t);
        if (m.matches()) {
            String word = m.group(1) != null ? m.group(1) : m.group(5) != null ? m.group(5) : m.group(9) != null ? (m.group(9).matches("dhal.*|doob.*|dub.*") ? "set" : "rise") : m.group(10);
            boolean set = word.equals("sunset") || word.equals("set") || word.equals("go down");
            String when = first(m, 2, 4, 6, 8);
            return out((set ? "sunset" : "sunrise") + "|" + ("tomorrow".equals(when) ? 1 : 0), first(m, 3, 7));
        }
        m = AIR.matcher(t);
        if (m.matches()) return out("aqi|0", first(m, 1, 2));
        m = WEEK.matcher(t);
        if (m.matches()) {
            String span = first(m, 1, 4);
            boolean weekend = span != null ? span.equals("weekend") : t.contains("weekend");
            return out((weekend ? "weekend" : "week") + "|0", first(m, 2, 3, 5));
        }
        return null;
    }

    private static String[] out(String what, String city) { return new String[]{"INFO", "moto14:sky", what + "|" + (city == null ? "" : city.trim())}; }
    private static String first(Matcher m, int... g) { for (int i : g) if (i <= m.groupCount() && m.group(i) != null) return m.group(i); return null; }

    /** Runs "moto14:sky" on the main thread; the weather service is asked on a second thread. */
    static void run(WakeWordService s, String heard, String what, Runnable done) {
        if (!GeminiClient.online(s)) { s.say("Boss, I need internet for that.", done); return; }
        String[] p = what.split("\\|", -1);
        String city = p[2].isEmpty() ? WakeWordService.prefs(s).getString(WakeWordService.KEY_CITY, "Hyderabad") : p[2];
        s.updateNotification("Checking the sky…", false);
        NetAnswer.ask(s, "jarvis-sky", () -> answer(p[0], Integer.parseInt(p[1]), city), said -> {
            s.remember(heard, p[0] + " " + city + (said == null ? ": too slow" : ""));
            s.say(said == null ? NetAnswer.TOO_SLOW : said, done);
        });
    }

    /** What Jarvis says, asked on the thread this runs on. */
    static String answer(String kind, int day, String city) {
        try {
            String[] place = Weather.place(city);
            String at = "latitude=" + place[1] + "&longitude=" + place[2];
            if (kind.equals("aqi")) {
                JSONObject c = Weather.getWithRetry("https://air-quality-api.open-meteo.com/v1/air-quality?" + at + "&current=us_aqi,pm2_5").getJSONObject("current");
                return airWords(place[0], c.optInt("us_aqi", -1), c.optDouble("pm2_5", -1));
            }
            if (kind.startsWith("sun")) {
                JSONObject d = Weather.getWithRetry("https://api.open-meteo.com/v1/forecast?" + at + "&daily=sunrise,sunset&timezone=auto&forecast_days=2").getJSONObject("daily");
                return sunWords(kind, place[0], d.getJSONArray(kind).getString(day), day == 1);
            }
            java.time.LocalDate today = java.time.LocalDate.now();
            boolean rain = day == 1;
            if (kind.startsWith("at:")) { // "at:2027-01-01 17-20"
                java.time.LocalDate on = java.time.LocalDate.parse(kind.substring(3, 13));
                String[] h = kind.substring(14).split("-");
                if (on.equals(today) && Integer.parseInt(h[1]) < java.time.LocalTime.now().getHour()) on = on.plusDays(1); // "in the morning", asked in the evening
                int ahead = (int) java.time.temporal.ChronoUnit.DAYS.between(today, on);
                if (ahead < 0 || ahead > WeatherWords.MOST) return "Boss, the forecast goes about two weeks ahead.";
                JSONObject hours = Weather.getWithRetry("https://api.open-meteo.com/v1/forecast?" + at + "&hourly=temperature_2m,precipitation_probability,weather_code&timezone=auto&forecast_days=" + (ahead + 2 > 16 ? 16 : ahead + 2)).getJSONObject("hourly");
                return WeatherWords.hourWords(place[0], hours, on, Integer.parseInt(h[0]), Integer.parseInt(h[1]), rain, today);
            }
            if (kind.startsWith("on:") || kind.startsWith("days:")) {
                String[] k = kind.split(":");
                java.time.LocalDate on = java.time.LocalDate.parse(k[1]);
                long ahead = java.time.temporal.ChronoUnit.DAYS.between(today, on);
                if (ahead < 0 || ahead > WeatherWords.MOST) return "Boss, the forecast goes about two weeks ahead, not to " + WeatherWords.dayName(on, today) + ".";
                JSONObject two = Weather.getWithRetry("https://api.open-meteo.com/v1/forecast?" + at + "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max&timezone=auto&forecast_days=16").getJSONObject("daily");
                return k.length == 3 ? WeatherWords.spanWords(place[0], two, on, Integer.parseInt(k[2]), today) : WeatherWords.dayWords(place[0], two, on, rain, today);
            }
            JSONObject d = Weather.getWithRetry("https://api.open-meteo.com/v1/forecast?" + at
                    + "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max&timezone=auto&forecast_days=7").getJSONObject("daily");
            return kind.equals("weekend") ? weekendWords(place[0], d) : weekWords(place[0], d);
        } catch (Weather.UnknownCity e) { return "Boss, I couldn't find " + city + ".";
        } catch (Exception e) { ErrorLog.ignored("SkyInfo", e); return NetAnswer.why(e); }
    }

    /** "Boss, sunset in Hyderabad is at 5:48 PM today." Plain Java (unit-tested). */
    static String sunWords(String kind, String place, String iso, boolean tomorrow) {
        int h = Integer.parseInt(iso.substring(11, 13)), min = Integer.parseInt(iso.substring(14, 16));
        String clock = (h % 12 == 0 ? 12 : h % 12) + ":" + (min < 10 ? "0" : "") + min + (h < 12 ? " AM" : " PM");
        return "Boss, " + kind + " in " + place + " is at " + clock + (tomorrow ? " tomorrow." : " today.");
    }

    /** "Boss, the air in Delhi is unhealthy right now, AQI 168. A mask helps if you're out for long." Plain Java (unit-tested). */
    static String airWords(String place, int aqi, double pm25) {
        if (aqi < 0) return "Boss, I couldn't get the air quality for " + place + ".";
        String band = aqi <= 50 ? "good" : aqi <= 100 ? "moderate" : aqi <= 150 ? "unhealthy for sensitive people" : aqi <= 200 ? "unhealthy" : aqi <= 300 ? "very unhealthy" : "hazardous";
        String tip = aqi > 150 ? " A mask helps if you're out for long." : aqi > 100 ? " Kids and older people may want to limit time outside." : "";
        return "Boss, the air in " + place + " is " + band + " right now, AQI " + aqi + "." + tip;
    }

    /** "This week in Hyderabad: highs 28 to 31, lows 16 to 19. Rain is likely on Thursday and Friday." Plain Java (unit-tested). */
    static String weekWords(String place, JSONObject d) throws Exception {
        JSONArray days = d.getJSONArray("time"), max = d.getJSONArray("temperature_2m_max"), min = d.getJSONArray("temperature_2m_min");
        JSONArray rain = d.optJSONArray("precipitation_probability_max");
        long hiLo = Long.MAX_VALUE, hiHi = Long.MIN_VALUE, loLo = Long.MAX_VALUE, loHi = Long.MIN_VALUE;
        StringBuilder wet = new StringBuilder();
        int wetCount = 0;
        for (int i = 0; i < days.length(); i++) {
            if (max.isNull(i) || min.isNull(i)) continue;
            long hi = Math.round(max.getDouble(i)), lo = Math.round(min.getDouble(i));
            hiLo = Math.min(hiLo, hi); hiHi = Math.max(hiHi, hi); loLo = Math.min(loLo, lo); loHi = Math.max(loHi, lo);
            if (rain != null && !rain.isNull(i) && rain.optInt(i) >= 50) { wet.append(wetCount++ == 0 ? "" : ", ").append(dayName(days.getString(i), i)); }
        }
        if (hiHi == Long.MIN_VALUE) return "Boss, I couldn't get the week's forecast for " + place + ".";
        String rainy = wetCount == 0 ? " No rain is expected." : " Rain is likely on " + and(wet.toString()) + ".";
        return "Boss, this week in " + place + ": highs " + range(hiLo, hiHi) + ", lows " + range(loLo, loHi) + "." + rainy;
    }

    /** "Saturday: high 30, partly cloudy, 10 percent chance of rain. Sunday: …" Plain Java (unit-tested). */
    static String weekendWords(String place, JSONObject d) throws Exception {
        JSONArray days = d.getJSONArray("time"), max = d.getJSONArray("temperature_2m_max"), code = d.optJSONArray("weather_code");
        JSONArray rain = d.optJSONArray("precipitation_probability_max");
        StringBuilder b = new StringBuilder("Boss, this weekend in " + place + ":");
        int found = 0;
        for (int i = 0; i < days.length(); i++) {
            int dow = dayOfWeek(days.getString(i));
            if (dow != Calendar.SATURDAY && dow != Calendar.SUNDAY || max.isNull(i)) continue;
            b.append(' ').append(dow == Calendar.SATURDAY ? "Saturday" : "Sunday").append(", high ").append(Math.round(max.getDouble(i)));
            if (code != null && !code.isNull(i)) b.append(" and ").append(Weather.describe(code.getInt(i)).replace("raining", "rainy").replace("drizzling", "drizzly"));
            if (rain != null && !rain.isNull(i)) b.append(", ").append(rain.optInt(i)).append(" percent chance of rain");
            b.append('.');
            found++;
        }
        return found == 0 ? "Boss, I couldn't get the weekend forecast for " + place + "." : b.toString();
    }

    private static String range(long a, long b) { return a == b ? String.valueOf(a) : a + " to " + b; }
    private static String and(String list) { int i = list.lastIndexOf(", "); return i < 0 ? list : list.substring(0, i) + " and " + list.substring(i + 2); }

    private static String dayName(String date, int index) {
        if (index == 0) return "today";
        if (index == 1) return "tomorrow";
        return new String[]{"", "Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday"}[dayOfWeek(date)];
    }

    /** Calendar.SUNDAY..SATURDAY for "2026-12-19". */
    static int dayOfWeek(String date) {
        Calendar c = Calendar.getInstance(Locale.ROOT);
        c.clear();
        c.set(Integer.parseInt(date.substring(0, 4)), Integer.parseInt(date.substring(5, 7)) - 1, Integer.parseInt(date.substring(8, 10)));
        return c.get(Calendar.DAY_OF_WEEK);
    }
}
