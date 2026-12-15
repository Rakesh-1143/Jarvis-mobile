package com.growthos.jarvis;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.Test;

/** Screen time for one app, sleep timer, focus mode for a while, "uber to the airport". */
public class AppUsageTest {
    private static VoiceCommand p(String s) { return VoiceCommand.parse(s); }

    @Test public void asksForOneAppsScreenTime() {
        for (String[] x : new String[][]{{"how long have i used instagram today", "instagram"}, {"how much time did i spend on youtube today", "youtube"},
                {"instagram screen time", "instagram"}, {"screen time for whatsapp", "whatsapp"}, {"aaj instagram kitna chalaya", "instagram"},
                {"youtube pe kitna time bitaya", "youtube"}, {"ivala youtube entha sepu chusanu", "youtube"}, {"which apps did i use most today", ""},
                {"my most used apps", ""}, {"where did my time go today", ""}})
            assertArrayEquals(x[0], new String[]{"INFO", "moto14:usage", x[1]}, AppUsage.parse(x[0]));
        for (String x : new String[]{"how much did i spend on petrol", "how long have i used my phone today", "how much screen time today",
                "what's the time now", "how long have i been on hold", "how long is the movie"})
            assertNull(x, AppUsage.parse(x));
        VoiceCommand v = p("how long have i used instagram today");
        assertEquals("moto14:usage", v.target);
        assertEquals(VoiceCommand.Type.EXPENSE_TOTAL, p("how much did i spend on food this month").type);
    }

    @Test public void addsUpTimeInFront() {
        AppUsage.Tally t = new AppUsage.Tally(1000);
        t.add("a", 1, 500); // came to the front before midnight: counted from midnight
        t.add("a", 2, 61000);
        t.add("b", 1, 70000);
        t.add("b", 1, 80000); // a second screen of the same app
        t.add("c", 1, 130000); // a new app in front ends b
        t.add("c", 2, 190000);
        t.add("b", 1, 200000); // still in front now
        Map<String, Long> sum = t.finish(260000);
        assertEquals(60000L, (long) sum.get("a"));
        assertEquals(120000L, (long) sum.get("b"));
        assertEquals(60000L, (long) sum.get("c"));
    }

    @Test public void saysItPlainly() {
        assertEquals("1 hour 20 minutes", AppUsage.length(80 * 60000L));
        assertEquals("2 hours", AppUsage.length(120 * 60000L));
        assertEquals("less than a minute", AppUsage.length(20000));
        assertEquals("Boss, you haven't used Instagram today.", AppUsage.oneWords("Instagram", 0));
        assertEquals("Boss, you've used YouTube for 45 minutes today.", AppUsage.oneWords("YouTube", 45 * 60000L));
        List<String[]> top = new ArrayList<>(Arrays.asList(new String[]{"WhatsApp", "1320000"}, new String[]{"Instagram", "3900000"},
                new String[]{"Clock", "20000"}, new String[]{"YouTube", "2400000"}, new String[]{"Maps", "600000"}));
        assertEquals("Boss, today you used Instagram most, 1 hour 5 minutes, then YouTube, 40 minutes, and then WhatsApp, 22 minutes.", AppUsage.topWords(top));
        assertEquals("Boss, you've hardly used any apps today.", AppUsage.topWords(new ArrayList<>()));
    }

    @Test public void sleepTimerFocusModeAndRides() {
        for (String x : new String[]{"sleep timer 20 minutes", "set a sleep timer for 20 minutes"}) {
            assertEquals(x, VoiceCommand.Type.AUTOMATION_SAVE, p(x).type);
            assertEquals(x, "once:in:1200", p(x).target);
            assertEquals(x, "stop the music", p(x).message);
        }
        assertEquals(VoiceCommand.Type.TIMER, p("set a timer for 30 minutes").type);
        for (String[] x : new String[][]{{"start focus mode for an hour", "+60"}, {"focus mode for 30 minutes", "+30"}, {"study mode for 2 hours", "+120"}})
            assertEquals(x[0], "QUIET_FOR|dnd|" + x[1], p(x[0]).type + "|" + p(x[0]).target + "|" + p(x[0]).message);
        for (String[] x : new String[][]{{"ola to station", "station on ola"}, {"uber to the airport", "the airport on uber"}, {"rapido to office", "office on rapido"}})
            assertEquals(x[0], "RIDE|" + x[1], p(x[0]).type + "|" + p(x[0]).message);
    }
}
