package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.time.LocalDate;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

/** The weather on any day, at any hour, with the words in any order. */
public class WeatherWordsTest {
    private static final LocalDate THURSDAY = LocalDate.of(2026, 12, 31);

    private static String read(String t) {
        VoiceCommand v = WeatherWords.parse(t, new VoiceCommand(VoiceCommand.Type.UNKNOWN, t), THURSDAY);
        return v == null ? "-" : v.type == VoiceCommand.Type.WEATHER ? "WEATHER " + v.target + "|" + v.message : v.message;
    }

    private static void reads(String... pairs) { for (int i = 0; i < pairs.length; i += 2) assertEquals(pairs[i], pairs[i + 1], read(pairs[i])); }

    @Test public void anyDay() {
        reads("weather on sunday", "on:2027-01-03|0|", "will it rain on sunday in goa", "on:2027-01-03|1|goa", "weather day after tomorrow in pune", "on:2027-01-02|0|pune",
                "how's the weather on 5 january", "on:2027-01-05|0|", "will it rain on friday", "WEATHER |tomorrow", "is it raining", "WEATHER |",
                "sunday ko barish hogi kya", "on:2027-01-03|1|", "kal mumbai mein barish hogi kya", "WEATHER mumbai|tomorrow", "aaj umbrella le jaana chahiye kya", "WEATHER |",
                "aadivaram varsham padutunda", "on:2027-01-03|1|", "ellundi vatavaranam ela untundi", "on:2027-01-02|0|", "repu hyderabad lo varsham padutunda", "WEATHER hyderabad|tomorrow",
                "temperature in delhi", "WEATHER delhi|", "delhi mein kitni thand hai", "WEATHER delhi|");
    }

    @Test public void anyHour() {
        reads("weather this evening", "at:2026-12-31 17-20|0|", "will it rain tonight", "at:2026-12-31 20-23|1|", "will it rain at 5 pm", "at:2026-12-31 17-17|1|", "will it rain tomorrow at 5", "at:2027-01-01 17-17|1|",
                "weather tomorrow morning in delhi", "at:2027-01-01 7-11|0|delhi", "aaj shaam ko barish hogi kya", "at:2026-12-31 17-20|1|", "aaj raat barish hogi kya", "at:2026-12-31 20-23|1|",
                "shaam ko 5 baje barish hogi kya", "at:2026-12-31 17-17|1|", "repu udayam varsham padutunda", "at:2027-01-01 7-11|1|", "sayantram 5 gantalaku varsham padutunda", "at:2026-12-31 17-17|1|", "will it rain at 9 am tomorrow", "at:2027-01-01 9-9|1|");
    }

    @Test public void severalDays() {
        reads("weather for the next 3 days", "days:2027-01-01:3|0|", "next 5 days weather", "days:2027-01-01:5|0|", "agle 3 din ka mausam", "days:2027-01-01:3|0|", "agle hafte ka mausam batao", "days:2027-01-04:7|0|", "vacche 3 rojulu vatavaranam", "days:2027-01-01:3|0|");
        assertEquals("days:2027-01-04:7|0|goa", WeatherWords.parse("weather next week in goa", new VoiceCommand(VoiceCommand.Type.INFO, "moto14:sky", "week|0|goa"), THURSDAY).message);
    }

    @Test public void somethingElse() {
        for (String t : new String[]{"weather the storm", "why does it rain", "how does rain form", "rain sounds", "i love rainy days", "is it hot in here", "hot wheels on sunday", "what is the hottest place on earth", "play it will rain by bruno mars",
                "if it rains tomorrow remind me to take an umbrella", "message amma it's raining here", "tell ravi it will rain on sunday", "open the weather app", "delhi and mumbai weather tomorrow evening please check both"}) assertEquals(t, "-", read(t));
        assertNull(WeatherWords.parse("note it will rain on sunday", new VoiceCommand(VoiceCommand.Type.NOTE, "", "it will rain on sunday"), THURSDAY));
        assertEquals(VoiceCommand.Type.NOTE, VoiceCommand.parse("note it will rain on sunday").type);
        assertEquals(VoiceCommand.Type.WEATHER, VoiceCommand.parse("what's the weather").type);
        assertEquals("tomorrow", VoiceCommand.parse("will it rain tomorrow").message);
    }

    private static JSONObject daily() throws Exception {
        JSONArray time = new JSONArray(), max = new JSONArray(), min = new JSONArray(), code = new JSONArray(), wet = new JSONArray();
        int[] chance = {5, 10, 40, 70, 80, 0, 0, 0, 0, 0, 0, 55, 0, 0, 0, 0};
        for (int i = 0; i < 16; i++) { time.put(THURSDAY.plusDays(i).toString()); max.put(30.4 + i % 3); min.put(18.6 + i % 2); code.put(i == 3 ? 61 : i == 4 ? 95 : 2); wet.put(chance[i]); }
        return new JSONObject().put("time", time).put("temperature_2m_max", max).put("temperature_2m_min", min).put("weather_code", code).put("precipitation_probability_max", wet);
    }

    @Test public void saysADay() throws Exception {
        assertEquals("Boss, Sunday in Goa looks rainy, with a high of 30 and a low of 20, and a 70 percent chance of rain.", WeatherWords.dayWords("Goa", daily(), LocalDate.of(2027, 1, 3), false, THURSDAY));
        assertEquals("Yes Boss, rain is likely. Sunday in Goa looks rainy, with a high of 30 and a low of 20, and a 70 percent chance of rain.", WeatherWords.dayWords("Goa", daily(), LocalDate.of(2027, 1, 3), true, THURSDAY));
        assertEquals("Maybe, Boss. Saturday in Goa looks partly cloudy, with a high of 32 and a low of 19, and a 40 percent chance of rain.", WeatherWords.dayWords("Goa", daily(), LocalDate.of(2027, 1, 2), true, THURSDAY));
        assertTrue(WeatherWords.dayWords("Goa", daily(), LocalDate.of(2027, 1, 10), false, THURSDAY).startsWith("Boss, Sunday 10 January in Goa looks"));
        assertEquals("Boss, there's no forecast for Wednesday 20 January in Goa yet. It goes about two weeks ahead.", WeatherWords.dayWords("Goa", daily(), LocalDate.of(2027, 1, 20), false, THURSDAY));
        assertTrue(WeatherWords.dayWords("Goa", daily(), LocalDate.of(2027, 1, 4), false, THURSDAY).endsWith("and an 80 percent chance of rain."));
    }

    @Test public void saysSeveralDays() throws Exception {
        assertEquals("Boss, the next 3 days in Goa: highs 30 to 32, lows 19 to 20. Rain is likely on Sunday.", WeatherWords.spanWords("Goa", daily(), THURSDAY.plusDays(1), 3, THURSDAY));
        assertEquals("Boss, next week in Goa: highs 30 to 32, lows 19 to 20. Rain is likely on Monday.", WeatherWords.spanWords("Goa", daily(), LocalDate.of(2027, 1, 4), 7, THURSDAY).replace(", Sunday 10 January", ""));
        assertEquals("Boss, the next 2 days in Goa: highs 31 to 32, lows 19 to 20. No rain is expected.", WeatherWords.spanWords("Goa", daily(), THURSDAY.plusDays(1), 2, THURSDAY));
    }

    @Test public void saysAnHour() throws Exception {
        JSONArray time = new JSONArray(), temp = new JSONArray(), code = new JSONArray(), wet = new JSONArray();
        for (int d = 0; d < 2; d++) for (int h = 0; h < 24; h++) { time.put(THURSDAY.plusDays(d) + "T" + (h < 10 ? "0" : "") + h + ":00"); temp.put(20 + h % 12); code.put(h == 18 ? 61 : 1); wet.put(h == 18 ? 65 : 10); }
        JSONObject hours = new JSONObject().put("time", time).put("temperature_2m", temp).put("weather_code", code).put("precipitation_probability", wet);
        assertEquals("Boss, this evening in Pune it looks rainy, around 27 degrees, with a 65 percent chance of rain.", WeatherWords.hourWords("Pune", hours, THURSDAY, 17, 20, false, THURSDAY));
        assertEquals("Probably not, Boss. Tomorrow at 5 PM in Pune it looks partly cloudy, around 25 degrees, with a 10 percent chance of rain.", WeatherWords.hourWords("Pune", hours, THURSDAY.plusDays(1), 17, 17, true, THURSDAY));
        assertEquals("Boss, tonight in Pune it looks partly cloudy, around 30 degrees, with a 10 percent chance of rain.", WeatherWords.hourWords("Pune", hours, THURSDAY, 20, 23, false, THURSDAY));
        assertEquals("no a 5 percent an 80 percent", WeatherWords.percent(0) + " " + WeatherWords.percent(5) + " " + WeatherWords.percent(80));
        assertEquals("Boss, there's no forecast for Sunday morning in Pune.", WeatherWords.hourWords("Pune", hours, THURSDAY.plusDays(3), 7, 11, false, THURSDAY));
    }

    @Test public void yesOrNoFirst() throws Exception {
        assertTrue(WeatherWords.asksRain("will it rain tomorrow"));
        assertTrue(WeatherWords.asksRain("రేపు వర్షం పడుతుందా"));
        assertTrue(WeatherWords.asksRain("कल बारिश होगी क्या"));
        assertFalse(WeatherWords.asksRain("what's the weather"));
        JSONObject now = new JSONObject().put("current", new JSONObject().put("weather_code", 61)).put("daily", daily());
        assertEquals("Yes Boss, it's raining now. ", Weather.rainLead(now, false));
        assertEquals("Probably not, Boss. ", Weather.rainLead(now, true));
        assertEquals("Maybe, Boss. Tomorrow in Goa looks fine.", WeatherWords.after("Maybe, Boss. ", "Boss, tomorrow in Goa looks fine."));
        assertEquals("Boss, I couldn't get it.", WeatherWords.after("", "Boss, I couldn't get it."));
    }

    private static String brain(String city, String when) {
        VoiceCommand v = VoiceCommand.fromBrain("WEATHER", city, when);
        return v.type + " " + v.target + "|" + v.message;
    }

    /** The AI names the day itself, for a sentence no rule knows: "should I take a jacket to the match on sunday". */
    @Test public void aDayFromTheAi() {
        assertEquals("WEATHER Goa|", brain("Goa", ""));
        assertEquals("WEATHER Goa|", brain("Goa", "now"));
        assertEquals("WEATHER Goa|", brain("Goa", "whenever")); // no day anyone knows: the weather now, which the answer says
        assertEquals("WEATHER goa|tomorrow", brain("Goa", "tomorrow"));
        assertEquals("WEATHER |tomorrow", brain("", "Rain tomorrow"));
        LocalDate today = LocalDate.now(), later = today.plusDays(3);
        assertEquals("INFO moto14:sky|days:" + today.plusDays(1) + ":5|0|new delhi", brain("New Delhi", "next 5 days"));
        assertEquals("INFO moto14:sky|at:" + today.plusDays(1) + " 17-20|1|goa", brain("Goa, India", "rain tomorrow evening"));
        assertEquals("INFO moto14:sky|at:" + today.plusDays(1) + " 17-17|0|goa", brain("Goa", "tomorrow 17:30"));
        assertEquals("INFO moto14:sky|at:" + later + " 17-20|0|goa", brain("Goa", later.getDayOfWeek().name().toLowerCase(java.util.Locale.ROOT) + " evening"));
    }
}
