package com.growthos.jarvis;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.net.UnknownHostException;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Current weather from Open-Meteo (free, no key, no account). Call off the main thread.
 *
 * A city's place is looked up once and remembered while the app runs, so later questions need one request, not two.
 * A network hiccup (server error, dropped connection) is tried once more; when the phone has no internet Jarvis says so instead
 * of a vague "couldn't get the weather".
 */
final class Weather {
    private Weather() { }

    /** A city that the geocoder does not know. */
    static final class UnknownCity extends Exception { UnknownCity() { super("unknown city"); } }

    /** A reply from the server that trying again won't fix soon (bad request, gone). */
    static final class HttpError extends IOException {
        final int code;
        HttpError(int code) { super("HTTP " + code); this.code = code; }
    }

    /** {name, latitude, longitude} by lowercase city, for this app run. */
    private static final Map<String, String[]> PLACES = new ConcurrentHashMap<>();

    /** What to say about the weather now; never null. */
    static String now(String city) { return now(city, false); }

    /** What to say about the weather now, or tomorrow's forecast ("weather tomorrow", "will it rain tomorrow"); never null. */
    static String now(String city, boolean tomorrow) { return now(city, tomorrow, ""); }

    /** asked: the question as it was said; one about rain gets yes, maybe or no first. */
    static String now(String city, boolean tomorrow, String asked) {
        try {
            Object[] f = fetch(city);
            String said = tomorrow ? tomorrowSentence(f) : sentence((String) f[0], (JSONObject) f[1]);
            return WeatherWords.asksRain(asked) ? WeatherWords.after(rainLead((JSONObject) f[1], tomorrow), said) : said;
        }
        catch (UnknownCity e) { return "Boss, I couldn't find " + city + "."; }
        catch (Exception e) { ErrorLog.ignored("Weather.now", e); return failureWords(e); }
    }

    /** The weather sentence, or null when it couldn't be fetched (the daily briefing leaves it out instead of an apology). */
    static String nowOrNull(String city) {
        try { return report(city); } catch (Exception e) { ErrorLog.ignored("Weather.nowOrNull", e); return null; }
    }

    /** The same for a day of the owner's plan, said after other things: "In Hyderabad it's 27 degrees and clear. ..."; null when it couldn't be fetched. */
    static String dayOrNull(String city, boolean tomorrow) {
        try {
            String w = (tomorrow ? tomorrowSentence(fetch(city)) : report(city)).replaceFirst("^Boss, ", "");
            return Character.toUpperCase(w.charAt(0)) + w.substring(1);
        } catch (Exception e) { ErrorLog.ignored("Weather.dayOrNull", e); return null; }
    }

    /** Words for a failed request: "no internet" when the phone can't reach any server, else a short apology. */
    static String failureWords(Exception e) {
        if (offline(e)) return "Boss, I can't reach the internet right now, so I couldn't get the weather.";
        return "Boss, I couldn't get the weather right now.";
    }

    /** True when the error means the phone is offline (no DNS, no route), not that the weather service is slow. */
    static boolean offline(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof UnknownHostException || t instanceof java.net.NoRouteToHostException) return true;
            if (t instanceof java.net.ConnectException && String.valueOf(t.getMessage()).toLowerCase(Locale.ROOT).contains("network is unreachable")) return true;
        }
        return false;
    }

    /** "Yes Boss, it's raining now. " or the chance of rain on that day in words. */
    static String rainLead(JSONObject w, boolean tomorrow) {
        JSONObject c = w.optJSONObject("current"), d = w.optJSONObject("daily");
        if (!tomorrow && c != null && describe(c.optInt("weather_code", 3)).matches("drizzling|raining|stormy")) return "Yes Boss, it's raining now. ";
        JSONArray days = d == null ? null : d.optJSONArray("precipitation_probability_max");
        int i = tomorrow ? 1 : 0;
        return WeatherWords.lead(days == null || days.length() <= i || days.isNull(i) ? -1 : days.optInt(i, -1));
    }

    private static String report(String city) throws Exception {
        Object[] f = fetch(city);
        return sentence((String) f[0], (JSONObject) f[1]);
    }

    /** {place name, forecast} with today and tomorrow (forecast_days=2: index 0 is today, 1 tomorrow). */
    private static Object[] fetch(String city) throws Exception {
        String[] place = place(city);
        JSONObject w = getWithRetry("https://api.open-meteo.com/v1/forecast?latitude=" + place[1] + "&longitude=" + place[2]
                + "&current=temperature_2m,apparent_temperature,weather_code,relative_humidity_2m&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max&timezone=auto&forecast_days=2");
        return new Object[]{place[0], w};
    }

    private static String tomorrowSentence(Object[] f) throws Exception { return tomorrow((String) f[0], (JSONObject) f[1]); }

    /** "Boss, tomorrow in Hyderabad looks partly cloudy, with a high of 31 and a low of 19, and a 40 percent chance of rain." */
    static String tomorrow(String name, JSONObject w) throws Exception {
        JSONObject d = w.getJSONObject("daily");
        JSONArray max = d.getJSONArray("temperature_2m_max"), min = d.getJSONArray("temperature_2m_min");
        if (max.length() < 2 || max.isNull(1) || min.length() < 2 || min.isNull(1)) throw new IOException("no forecast for tomorrow");
        JSONArray codes = d.optJSONArray("weather_code"), rainDays = d.optJSONArray("precipitation_probability_max");
        int code = codes == null || codes.length() < 2 || codes.isNull(1) ? -1 : codes.optInt(1, -1);
        int rain = rainDays == null || rainDays.length() < 2 || rainDays.isNull(1) ? -1 : rainDays.optInt(1, -1);
        String sky = code < 0 ? "" : " looks " + forecastWord(code) + ",";
        return "Boss, tomorrow in " + name + sky + " with a high of " + Math.round(max.getDouble(1)) + " and a low of " + Math.round(min.getDouble(1))
                + (rain >= 0 ? ", and a " + rain + " percent chance of rain." : ".");
    }

    /** {@link #describe} for a day ahead: "rainy" rather than "raining". */
    static String forecastWord(int code) {
        String w = describe(code);
        switch (w) {
            case "drizzling": return "drizzly";
            case "raining": return "rainy";
            case "snowing": return "snowy";
            default: return w;
        }
    }

    /** "Boss, in Hyderabad it's 27 degrees and clear. Today's high is 31 and low 19, with a 10 percent chance of rain." */
    static String sentence(String name, JSONObject w) throws Exception {
        JSONObject c = w.getJSONObject("current");
        JSONObject d = w.getJSONObject("daily");
        JSONArray rainDays = d.optJSONArray("precipitation_probability_max");
        int rain = rainDays == null || rainDays.isNull(0) ? -1 : rainDays.optInt(0, -1);
        return "Boss, in " + name + " it's " + Math.round(c.getDouble("temperature_2m")) + " degrees and " + describe(c.getInt("weather_code"))
                + ". Today's high is " + Math.round(d.getJSONArray("temperature_2m_max").getDouble(0)) + " and low " + Math.round(d.getJSONArray("temperature_2m_min").getDouble(0))
                + (rain >= 0 ? ", with a " + rain + " percent chance of rain." : ".");
    }

    /** {name, latitude, longitude} for a city, from memory or the geocoder. */
    static String[] place(String city) throws Exception {
        city = CityNames.english(city); // "haidarabad", from the Telugu letters
        String key = city == null ? "" : city.trim().toLowerCase(Locale.ROOT);
        String[] known = PLACES.get(key);
        if (known != null) return known;
        JSONObject g = getWithRetry("https://geocoding-api.open-meteo.com/v1/search?count=1&language=en&name=" + URLEncoder.encode(city == null ? "" : city.trim(), "UTF-8"));
        String[] p = placeFrom(g);
        if (p == null) throw new UnknownCity();
        PLACES.put(key, p);
        return p;
    }

    /** {name, latitude, longitude} from a geocoder reply, or null when it found nothing. */
    static String[] placeFrom(JSONObject g) throws Exception {
        JSONArray r = g == null ? null : g.optJSONArray("results");
        if (r == null || r.length() == 0) return null;
        JSONObject place = r.getJSONObject(0);
        return new String[]{place.getString("name"), String.valueOf(place.getDouble("latitude")), String.valueOf(place.getDouble("longitude"))};
    }

    /**
     * One more try after a server error or a dropped connection; not when offline, when the request itself is wrong, or
     * after a timeout (the user has already waited 8-10 seconds, and a second try could double that).
     */
    static boolean retryable(Exception e) {
        if (offline(e) || e instanceof java.net.SocketTimeoutException) return false;
        if (e instanceof HttpError) { int code = ((HttpError) e).code; return code == 429 || code >= 500; }
        return e instanceof IOException;
    }

    static JSONObject getWithRetry(String url) throws Exception {
        try { return get(url); }
        catch (Exception e) {
            if (!retryable(e)) throw e;
            Thread.sleep(700);
            return get(url);
        }
    }

    /** WMO weather codes in plain words. */
    static String describe(int code) {
        if (code == 0) return "clear";
        if (code <= 2) return "partly cloudy";
        if (code == 3) return "cloudy";
        if (code == 45 || code == 48) return "foggy";
        if (code >= 51 && code <= 57) return "drizzling";
        if (code >= 61 && code <= 67 || code >= 80 && code <= 82) return "raining";
        if (code >= 71 && code <= 77 || code == 85 || code == 86) return "snowing";
        if (code >= 95) return "stormy";
        return "mixed";
    }

    private static JSONObject get(String url) throws Exception {
        long started = System.nanoTime();
        HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
        try {
            h.setConnectTimeout(8000); h.setReadTimeout(10000);
            int code = h.getResponseCode();
            if (code < 200 || code >= 300) throw new HttpError(code);
            try (InputStream in = h.getInputStream()) {
                ByteArrayOutputStream b = new ByteArrayOutputStream(); byte[] buf = new byte[4096]; int n;
                while ((n = in.read(buf)) > 0) { b.write(buf, 0, n); NetAnswer.checkTime(started); }
                return new JSONObject(b.toString("UTF-8"));
            }
        } finally { h.disconnect(); }
    }
}
