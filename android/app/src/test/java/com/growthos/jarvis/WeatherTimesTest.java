package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** "will it rain in the evening" is about today here, never a city called "the evening"; Telugu rain questions; UV index. */
public class WeatherTimesTest {
    private static String said(String t) { VoiceCommand c = VoiceCommand.parse(t); return c.type + "|" + c.target + "|" + c.message; }

    @Test public void partOfTheDayIsNotAPlace() {
        assertEquals("WEATHER||", said("weather in the evening"));
        assertEquals("WEATHER||", said("will it rain in the morning"));
        assertEquals("WEATHER||", said("is it going to rain in the evening"));
        assertEquals("WEATHER|delhi|", said("will it rain in delhi in the evening"));
        assertEquals("WEATHER|hyderabad|", said("weather in hyderabad"));
        assertEquals("WEATHER|hyderabad|tomorrow", said("weather in hyderabad tomorrow"));
    }

    @Test public void teluguAndUv() {
        assertEquals("WEATHER||", said("ivala varsham padutunda"));
        assertEquals("WEATHER||tomorrow", said("repu varsham vastunda"));
        assertEquals("SEARCH||uv index today", said("uv index today"));
    }
}
