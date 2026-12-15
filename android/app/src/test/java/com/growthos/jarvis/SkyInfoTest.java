package com.growthos.jarvis;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.util.Calendar;
import org.json.JSONObject;
import org.junit.Test;

public class SkyInfoTest {
    @Test public void readsSunAirAndWeekAsks() {
        assertArrayEquals(new String[]{"INFO", "moto14:sky", "sunset|0|"}, SkyInfo.parse("what time is sunset"));
        assertEquals("sunrise|1|", SkyInfo.parse("when does the sun rise tomorrow")[2]);
        assertEquals("sunrise|0|mumbai", SkyInfo.parse("sunrise time in mumbai")[2]);
        assertEquals("aqi|0|delhi", SkyInfo.parse("aqi in delhi")[2]);
        assertEquals("aqi|0|", SkyInfo.parse("is the air quality good today")[2]);
        assertEquals("weekend|0|", SkyInfo.parse("will it rain this weekend")[2]);
        assertEquals("week|0|chennai", SkyInfo.parse("weather for the next 7 days in chennai")[2]);
        assertNull(SkyInfo.parse("what's the weather"));
        assertNull(SkyInfo.parse("will it rain today"));
        assertEquals("WEATHER", VoiceCommand.parse("will it rain tomorrow").type.name());
    }

    @Test public void speaksSunAndAir() {
        assertEquals("Boss, sunset in Hyderabad is at 5:48 PM today.", SkyInfo.sunWords("sunset", "Hyderabad", "2026-12-15T17:48", false));
        assertEquals("Boss, sunrise in Hyderabad is at 6:41 AM tomorrow.", SkyInfo.sunWords("sunrise", "Hyderabad", "2026-12-16T06:41", true));
        assertEquals("Boss, the air in Delhi is unhealthy right now, AQI 168. A mask helps if you're out for long.", SkyInfo.airWords("Delhi", 168, 80));
        assertEquals("Boss, the air in Pune is good right now, AQI 42.", SkyInfo.airWords("Pune", 42, 9));
    }

    @Test public void speaksTheWeekAndTheWeekend() throws Exception {
        JSONObject d = new JSONObject("{\"time\":[\"2026-12-15\",\"2026-12-16\",\"2026-12-17\",\"2026-12-18\",\"2026-12-19\",\"2026-12-20\",\"2026-12-21\"],"
                + "\"temperature_2m_max\":[29,30,31,28,30,29,29],\"temperature_2m_min\":[17,18,19,16,17,17,18],"
                + "\"precipitation_probability_max\":[5,10,60,70,10,0,0],\"weather_code\":[0,1,61,63,2,0,0]}");
        assertEquals(Calendar.SATURDAY, SkyInfo.dayOfWeek("2026-12-19"));
        assertEquals("Boss, this week in Hyderabad: highs 28 to 31, lows 16 to 19. Rain is likely on Thursday and Friday.", SkyInfo.weekWords("Hyderabad", d));
        assertEquals("Boss, this weekend in Hyderabad: Saturday, high 30 and partly cloudy, 10 percent chance of rain. Sunday, high 29 and clear, 0 percent chance of rain.",
                SkyInfo.weekendWords("Hyderabad", d));
    }
}
