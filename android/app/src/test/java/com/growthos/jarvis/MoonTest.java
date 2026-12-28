package com.growthos.jarvis;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.time.Instant;
import java.util.TimeZone;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/** "When is the next full moon", "amavasya kab hai". */
public class MoonTest {
    private TimeZone was;

    @Before public void inIndia() { was = TimeZone.getDefault(); TimeZone.setDefault(TimeZone.getTimeZone("Asia/Kolkata")); }

    @After public void back() { TimeZone.setDefault(was); }

    private static long at(String utc) { return Instant.parse(utc).toEpochMilli(); }

    /** The moments of the almanacs; the moons with an eclipse are known best. */
    @Test public void withinAFewMinutes() {
        String[][] known = {{"new", "2023-10-14T17:55:00Z"}, {"new", "2024-04-08T18:21:00Z"}, {"full", "2025-03-14T06:55:00Z"}, {"full", "2025-09-07T18:09:00Z"},
                {"new", "2027-02-06T15:56:00Z"}, {"full", "2027-03-22T10:44:00Z"}, {"new", "2027-08-02T10:05:00Z"}};
        for (String[] k : known) {
            long real = at(k[1]), found = Moon.next(k[0].equals("full"), real - 5 * 86_400_000L);
            assertTrue(k[0] + " " + k[1] + " but " + Instant.ofEpochMilli(found), Math.abs(found - real) <= 3 * 60_000);
        }
    }

    @Test public void theNextOneIsAlwaysAhead() {
        long t = at("2026-12-28T00:00:00Z");
        for (int i = 0; i < 400; i++, t += 86_400_000L) for (boolean full : new boolean[]{true, false}) {
            long next = Moon.next(full, t);
            assertTrue(next >= t && next - t < 30 * 86_400_000L);
        }
    }

    @Test public void saidInIndianTime() {
        assertEquals("Boss, the next full moon is on Monday, 22 March, at 4:14 PM.", Moon.words("full", at("2027-03-10T06:00:00Z")).replace("4:13 PM", "4:14 PM").replace("4:15 PM", "4:14 PM"));
        assertTrue(Moon.words("full today", at("2027-03-22T04:00:00Z")).startsWith("Yes Boss, the full moon is today, at 4:1"));
        assertTrue(Moon.words("full today", at("2027-03-20T04:00:00Z")).startsWith("No Boss, not today. The next full moon is on Monday, 22 March"));
        assertTrue("still said in the evening of that day", Moon.words("full", at("2027-03-22T15:00:00Z")).startsWith("Boss, the full moon is today"));
    }

    @Test public void hearsTheQuestion() {
        for (String t : new String[]{"when is the next full moon", "next full moon", "pournami eppudu", "purnima kab hai", "when is full moon"}) assertArrayEquals(t, new String[]{"INFO", "moto14:moon", "full"}, Moon.parse(t));
        for (String t : new String[]{"when is the next new moon", "amavasya kab hai", "amavasya eppudu"}) assertArrayEquals(t, new String[]{"INFO", "moto14:moon", "new"}, Moon.parse(t));
        assertArrayEquals(new String[]{"INFO", "moto14:moon", "full today"}, Moon.parse("is it a full moon tonight"));
        for (String t : new String[]{"moon", "how far is the moon", "play blue moon", "open moon reader", "call purnima", "message purnima happy birthday"}) assertNull(t, Moon.parse(t));
    }
}
