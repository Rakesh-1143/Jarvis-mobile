package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Everyday weather questions: the city ("" = the saved one) and whether it asks about tomorrow. */
public class WeatherAskTest {
    private static final String[][] ASKS = {
            // said, city, "tomorrow" or ""
            {"delhi weather", "delhi", ""},
            {"Delhi weather?", "delhi", ""},
            {"weather mumbai", "mumbai", ""},
            {"new york weather", "new york", ""},
            {"what's delhi's weather", "delhi", ""},
            {"mumbai weather forecast", "mumbai", ""},
            {"will it rain tomorrow", "", "tomorrow"},
            {"is it going to rain in pune tomorrow", "pune", "tomorrow"},
            {"will it rain in chennai today", "chennai", ""},
            {"is it raining in bangalore", "bangalore", ""},
            {"is it raining", "", ""},
            {"how's the weather today", "", ""},
            {"how is the weather", "", ""},
            {"how's the weather in goa tomorrow", "goa", "tomorrow"},
            {"what is the weather in delhi like", "delhi", ""},
            {"what will the weather be like in pune", "pune", ""},
            {"tomorrow's forecast for goa", "goa", "tomorrow"},
            {"weather forecast for hyderabad", "hyderabad", ""},
            {"delhi weather tomorrow", "delhi", "tomorrow"},
            {"check the weather in vizag", "vizag", ""},
            {"weather right now", "", ""},
            {"is it going to rain tonight", "", ""},
    };

    private static final String[] NOT_WEATHER = {
            "weather the storm", "how to weather the storm", "i'm feeling under the weather", "nice weather", "i love rainy weather",
            "bad weather today", "whether or not", "whether it rains", "weather app", "is it going to rain cats and dogs",
            "will it rain the day after tomorrow", "weather this weekend", "weather yesterday in delhi", "rain rain go away",
            "make it rain", "the weather is nice", "search weather today", "google weather", "open weather", "explain weather", "what causes rain", "how does the weather work", "",
    };

    @Test public void everydayWeatherQuestions() {
        for (String[] row : ASKS) {
            VoiceCommand c = WeatherAsk.parse(row[0]);
            assertNotEquals(row[0], null, c);
            assertEquals(row[0], VoiceCommand.Type.WEATHER, c.type);
            assertEquals(row[0], row[1], c.target);
            assertEquals(row[0], row[2], c.message);
        }
    }

    @Test public void lookAlikesAreLeftToTheAi() {
        for (String t : NOT_WEATHER) assertNull(t, WeatherAsk.parse(t));
        assertNull(WeatherAsk.parse(null));
    }

    /** The whole voice parser gives the same answer, tomorrow included (before the rewrite that turns it into today). */
    @Test public void voiceCommandsUseIt() {
        for (String[] row : ASKS) {
            VoiceCommand c = VoiceCommand.parse(row[0]);
            if (row[0].endsWith("tonight")) { assertEquals(row[0], "moto14:sky", c.target); assertTrue(row[0], c.message.endsWith(" 20-23|1|" + row[1])); continue; } // the hours of the night, not the whole day
            assertEquals(row[0], VoiceCommand.Type.WEATHER, c.type);
            assertEquals(row[0], row[1], c.target);
            assertEquals(row[0], row[2], c.message);
        }
        for (String t : new String[]{"weather the storm", "i'm feeling under the weather", "whether it rains"})
            assertNotEquals(t, VoiceCommand.Type.WEATHER, VoiceCommand.parse(t).type);
    }
}
