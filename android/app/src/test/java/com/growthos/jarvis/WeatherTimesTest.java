package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** "will it rain in the evening" is about today here, never a city called "the evening"; Telugu rain questions; UV index. */
public class WeatherTimesTest {
    private static String said(String t) { VoiceCommand c = VoiceCommand.parse(t); return c.type + "|" + c.target + "|" + c.message; }

    @Test public void partOfTheDayIsNotAPlace() {
        String today = "INFO|moto14:sky|at:" + java.time.LocalDate.now() + " ";
        assertEquals(today + "17-20|0|", said("weather in the evening"));
        assertEquals(today + "7-11|1|", said("will it rain in the morning"));
        assertEquals(today + "17-20|1|", said("is it going to rain in the evening"));
        assertEquals(today + "17-20|1|delhi", said("will it rain in delhi in the evening"));
        assertEquals("WEATHER|hyderabad|", said("weather in hyderabad"));
        assertEquals("WEATHER|hyderabad|tomorrow", said("weather in hyderabad tomorrow"));
    }

    @Test public void teluguAndUv() {
        assertEquals("WEATHER||", said("ivala varsham padutunda"));
        assertEquals("WEATHER||tomorrow", said("repu varsham vastunda"));
        assertEquals("SEARCH||uv index today", said("uv index today"));
    }
}
