package com.growthos.jarvis;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

/** "How much data have I used today": spoken from the phone's counters; "time to full charge" in more words. */
public class DataUsageTest {
    private static VoiceCommand p(String s) { return VoiceCommand.parse(s); }

    @Test public void asksForDataUsed() {
        for (String[] x : new String[][]{{"how much data have i used today", "today"}, {"how much data did i use", "today"},
                {"how much data did i use this month", "month"}, {"what's my data usage", "today"}, {"what is my mobile data usage this month", "month"},
                {"how much internet have i used today", "today"}, {"aaj kitna data use hua", "today"}, {"is mahine kitna data use hua", "month"},
                {"data entha vaadanu", "today"}}) {
            VoiceCommand v = p(x[0]);
            assertEquals(x[0], "INFO|moto14:data|" + x[1], v.type + "|" + v.target + "|" + v.message);
        }
        for (String x : new String[]{"my data usage", "show my data usage", "open data usage settings"})
            assertEquals(x, VoiceCommand.Type.SETTINGS, p(x).type);
        assertNull(DataUsage.parse("turn on mobile data"));
        assertArrayEquals(new String[]{"INFO", "moto14:data", "month"}, DataUsage.parse("how much data have i used this month"));
    }

    @Test public void saysSizesPlainly() {
        long mb = 1024 * 1024;
        assertEquals("less than 1 MB", DataUsage.size(200_000));
        assertEquals("350 MB", DataUsage.size(350 * mb));
        assertEquals("1.2 GB", DataUsage.size(1229 * mb));
        assertEquals("2 GB", DataUsage.size(2048 * mb));
        assertEquals("Boss, today you've used 350 MB of mobile data and 1.2 GB on Wi-Fi.", DataUsage.words(350 * mb, 1229 * mb, false));
        assertEquals("Boss, this month you've used 2 GB of mobile data.", DataUsage.words(2048 * mb, 0, true));
        assertEquals("Boss, today you've used 1.2 GB on Wi-Fi and almost no mobile data.", DataUsage.words(0, 1229 * mb, false));
        assertEquals("Boss, you've hardly used any data today.", DataUsage.words(0, 0, false));
    }

    @Test public void chargeTimeInMoreWords() {
        for (String x : new String[]{"how long to full charge", "time to full charge", "charge kab tak hoga", "battery kitni der mein full hogi",
                "how long until my phone is charged"})
            assertEquals(x, "moto14:status|chargetime", p(x).target + "|" + p(x).message);
    }
}
