package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.nio.file.Files;
import java.nio.file.Paths;
import org.junit.Test;

/** Round 12 new everyday features: stopwatch, countdown, "what did I ask last", "pick a number between". */
public class RoundTwelveFeaturesTest {
    private static String target(String t) {
        String[] r = FunVoice.parse(t);
        return r == null ? null : r[0] + " " + r[1];
    }

    @Test public void stopwatchPhrases() {
        for (String s : new String[]{"start the stopwatch", "start stopwatch", "start a stopwatch", "stopwatch start", "stopwatch shuru karo", "stopwatch start cheyyi", "start the stop watch"})
            assertEquals(s, "INFO fun:sw:start", target(s));
        for (String s : new String[]{"stop the stopwatch", "stop stopwatch", "stopwatch stop karo", "stopwatch band karo", "stopwatch aapu", "pause the stopwatch"})
            assertEquals(s, "INFO fun:sw:stop", target(s));
        for (String s : new String[]{"stopwatch kitna hua", "how much time on the stopwatch", "check the stopwatch", "stopwatch time", "stopwatch entha ayyindi", "how long has the stopwatch been running", "what's the stopwatch at"})
            assertEquals(s, "INFO fun:sw:check", target(s));
        for (String s : new String[]{"reset the stopwatch", "stopwatch reset karo"})
            assertEquals(s, "INFO fun:sw:reset", target(s));
        assertNull(FunVoice.parse("stopwatch"));
        assertNull(FunVoice.parse("open stopwatch"));
    }

    @Test public void stopwatchFlow() {
        String[] a = FunVoice.stopwatch("start", 0, 0, 1000);
        assertEquals("1000", a[1]);
        assertTrue(a[0].startsWith("Stopwatch started"));
        String[] c = FunVoice.stopwatch("check", 1000, 0, 1000 + 65_000);
        assertEquals("1 minute and 5 seconds so far on the stopwatch, Boss.", c[0]);
        String[] again = FunVoice.stopwatch("start", 1000, 0, 31_000);
        assertEquals("1000", again[1]);
        assertTrue(again[0].contains("already running: 30 seconds"));
        String[] st = FunVoice.stopwatch("stop", 1000, 0, 1000 + 3_725_000);
        assertEquals("Stopwatch stopped at 1 hour, 2 minutes and 5 seconds, Boss.", st[0]);
        assertEquals("0", st[1]);
        assertEquals("3725000", st[2]);
        assertTrue(FunVoice.stopwatch("check", 0, 3_725_000, 9_999_999)[0].contains("stopped at 1 hour"));
        assertTrue(FunVoice.stopwatch("stop", 0, 0, 5)[0].contains("isn't running"));
        String[] r = FunVoice.stopwatch("reset", 1000, 5, 9000);
        assertEquals("0", r[1]);
        assertEquals("0", r[2]);
        assertEquals("less than a second", FunVoice.duration(400));
    }

    @Test public void countdown() {
        assertEquals("INFO fun:countdown:10", target("count down from 10"));
        assertEquals("INFO fun:countdown:5", target("countdown from 5"));
        assertEquals("INFO fun:countdown:10", target("start a countdown"));
        assertEquals("INFO fun:countdown:10", target("10 se ulti ginti karo"));
        assertEquals("INFO fun:countdown:10", target("ulti ginti karo"));
        assertEquals("INFO fun:countdown:7", target("7 nundi count down cheyyi"));
        assertNull(FunVoice.parse("count down from 99"));
        assertNull(FunVoice.parse("count down from 1"));
        assertEquals("3. 2. 1. Go!", FunVoice.countdown(3));
    }

    @Test public void lastAsked() {
        for (String s : new String[]{"what did i ask you last", "what did i say last", "what did i last ask", "maine last kya bola", "maine abhi kya kaha tha", "maine kya poocha tha", "nenu last em adiganu", "nenu emi annanu"})
            assertEquals(s, "INFO fun:last_asked", target(s));
        assertNull(FunVoice.parse("kya bola")); // say that again, handled elsewhere
        String log = "10:40 \"what did i ask you last\" -> last asked\n10:39 \"(nothing)\" -> no speech\n10:32 \"set a timer for 5 minutes\" -> timer 5 min";
        assertEquals("Boss, at 10:32 you said: set a timer for 5 minutes.", FunVoice.lastAsked(log));
        assertTrue(FunVoice.lastAsked("").contains("don't have"));
        assertTrue(FunVoice.lastAsked(null).contains("don't have"));
    }

    @Test public void pickANumber() {
        assertEquals("INFO fun:number:1-10", target("pick a number between 1 and 10"));
        assertEquals("INFO fun:number:1-6", target("choose a number from 1 to 6"));
        assertEquals("INFO fun:number:1-100", target("pick a number"));
        assertEquals("INFO fun:number:1-10", target("think of a number between 10 and 1"));
        assertEquals("INFO fun:number:1-10", target("1 se 10 ke beech koi number batao"));
        assertEquals("INFO fun:number:1-10", target("1 nundi 10 lopu oka number cheppu"));
        String said = Quick.play("number:1-10", new java.util.Random(7));
        int n = Integer.parseInt(said.replaceAll("\\D", ""));
        assertTrue(n >= 1 && n <= 10);
    }

    @Test public void namedTimer() {
        String[][] ok = {{"set a 10 minute timer for rice", "600", "rice"}, {"10 minute timer for rice", "600", "rice"},
                {"set a timer for 10 minutes for the rice", "600", "rice"}, {"set a timer for 10 minutes called rice", "600", "rice"},
                {"set a pasta timer for 8 minutes", "480", "pasta"}, {"set a timer for 1 hour for eggs", "3600", "eggs"},
                {"rice ke liye 10 minute ka timer lagao", "600", "rice"}, {"rice kosam 10 nimishala timer pettu", "600", "rice"},
                {"set a timer for 30 seconds for tea", "30", "tea"}};
        for (String[] c : ok) {
            String[] r = FunVoice.parse(c[0]);
            assertEquals(c[0], "fun:timer:" + c[1], r[1]);
            assertEquals(c[0], c[2], r[2]);
        }
        assertNull(FunVoice.parse("set a timer for 10 minutes"));
        assertNull(FunVoice.parse("set a 5 minute timer"));
        assertNull(FunVoice.parse("set a timer for 5 minutes for me"));
        assertNull(FunVoice.parse("set a timer for 10 minutes and 30 seconds"));
        assertEquals("10 minutes", FunVoice.length(600));
        assertEquals("1 hour", FunVoice.length(3600));
        assertEquals("90 seconds", FunVoice.length(90));
    }

    @Test public void wiredThroughEverydayAndHinglish() throws Exception {
        assertEquals("fun:sw:start", Everyday.parse("start the stopwatch")[1]);
        assertEquals("start the stopwatch", Hinglish.english("stopwatch start karo"));
        String rel = "src/main/java/com/growthos/jarvis/EverydayJobs.java";
        java.nio.file.Path p = Files.exists(Paths.get(rel)) ? Paths.get(rel) : Paths.get("android/app/" + rel);
        String jobs = new String(Files.readAllBytes(p));
        assertTrue(jobs.contains("FunVoiceJobs.run("));
    }
}
