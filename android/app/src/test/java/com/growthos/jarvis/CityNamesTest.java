package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import java.time.Instant;
import java.time.ZoneId;
import org.junit.Test;

/** Cities said in Telugu or Hindi, under the name the weather service knows. */
public class CityNamesTest {
    @Test public void nativeNames() {
        String[][] all = {{"హైదరాబాద్", "hyderabad"}, {"విజయవాడ", "vijayawada"}, {"విశాఖపట్నం", "visakhapatnam"}, {"వైజాగ్", "visakhapatnam"}, {"నెల్లూరు", "nellore"}, {"కర్నూలు", "kurnool"}, {"వరంగల్", "warangal"}, {"బెంగళూరు", "bengaluru"}, {"ఢిల్లీ", "delhi"}, {"గోవా", "goa"},
                {"लंदन", "london"}, {"हैदराबाद", "hyderabad"}, {"दिल्ली", "delhi"}, {"लखनऊ", "lucknow"}, {"इंदौर", "indore"}, {"न्यूयॉर्क", "new york"}, {"ముంబై", "mumbai"}, {"चेन्नई", "chennai"}};
        for (String[] c : all) assertEquals(c[0], c[1], CityNames.english(TeluguScript.has(c[0]) ? TeluguScript.latin(c[0]) : HindiScript.latin(c[0])));
    }

    @Test public void othersStay() {
        assertEquals("Hyderabad", CityNames.english("Hyderabad"));
        assertEquals("karol bagh", CityNames.english("karol bagh"));
        assertEquals("visakhapatnam", CityNames.english("Vizag"));
        assertNull(CityNames.english(null));
    }

    @Test public void theClockKnowsThemToo() {
        assertNotNull(WorldClock.zone("landan"));
        assertEquals(ZoneId.of("Asia/Kolkata"), WorldClock.zone("vijayavada"));
        String said = WorldClock.say("landan", Instant.parse("2026-12-31T06:00:00Z"), ZoneId.of("Asia/Kolkata"));
        assertEquals(said, true, said.contains("London") && !said.contains("Landan"));
        VoiceCommand c = VoiceCommand.parse("లండన్ లో టైమ్ ఎంత");
        assertEquals(VoiceCommand.Type.WORLD_TIME, c.type);
    }
}
