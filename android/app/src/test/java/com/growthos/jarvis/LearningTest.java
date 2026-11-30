package com.growthos.jarvis;

import static org.junit.Assert.*;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.After;
import org.junit.Test;

public class LearningTest {
    @After public void reset() { AppMatcher.learned = Collections.emptyMap(); }

    @Test public void learnsAndForgetsAppNames() {
        Learning.Book b = new Learning.Book();
        assertTrue(b.learnName("The Cloud app", "com.anthropic.claude", "Claude"));
        assertEquals("com.anthropic.claude", b.pkgFor("cloud"));
        b.learnName("cloud", "com.other", "Other"); // newest wins, no duplicates
        assertEquals(1, b.names.size());
        assertEquals("com.other", b.pkgFor("my cloud"));
        assertTrue(b.forgetName("cloud"));
        assertNull(b.pkgFor("cloud"));
        assertFalse(b.learnName("", "x", "X"));
    }

    @Test public void keepsAtMostTheLimit() {
        Learning.Book b = new Learning.Book();
        for (int i = 0; i < Learning.MAX_NAMES + 5; i++) b.learnName("name " + i, "p" + i, "P");
        assertEquals(Learning.MAX_NAMES, b.names.size());
        assertNull(b.pkgFor("name 0"));
        assertEquals("p" + (Learning.MAX_NAMES + 4), b.pkgFor("name " + (Learning.MAX_NAMES + 4)));
    }

    @Test public void learnedNameWinsInAppMatcher() {
        List<AppMatcher.App> apps = Arrays.asList(new AppMatcher.App("Cloud Storage", "com.cloud"), new AppMatcher.App("Claude", "com.anthropic.claude"));
        assertEquals("com.cloud", AppMatcher.match("cloud", apps).packageName);
        Learning.Book b = new Learning.Book();
        b.learnName("cloud", "com.anthropic.claude", "Claude");
        AppMatcher.learned = b.nameMap();
        assertEquals("com.anthropic.claude", AppMatcher.match("open the cloud app".replace("open ", ""), apps).packageName);
        // A learned app that is no longer installed falls back to normal matching.
        AppMatcher.learned = Collections.singletonMap("cloud", "com.gone");
        assertEquals("com.cloud", AppMatcher.match("cloud", apps).packageName);
    }

    @Test public void screenJobTips() {
        Learning.Book b = new Learning.Book();
        List<String> log = Arrays.asList("Opened YouTube", "Tapped [3] \"Search\"", "Typed \"lofi\" and pressed enter", "Tapped [9] \"Play\" (failed)", "Asked the owner: which? Owner said: first");
        assertTrue(b.learnJob("play lofi on youtube", true, log));
        String hint = b.jobHint("please play lofi on youtube");
        assertNotNull(hint);
        assertTrue(hint, hint.contains("Tapped \"Search\""));
        assertFalse(hint, hint.contains("[3]"));
        assertFalse(hint, hint.contains("(failed)"));
        assertFalse(hint, hint.contains("Owner said"));
        assertNull(b.jobHint("set an alarm for six"));
        b.learnJob("play lofi on youtube", false, Arrays.asList("Opened YouTube", "Scrolled down (failed)"));
        hint = b.jobHint("play lofi on youtube");
        assertTrue(hint, hint.contains("worked") && hint.contains("did not work"));
        b.learnJob("play lofi on youtube", true, log); // worked again: newer than the failure
        assertFalse(b.jobHint("play lofi on youtube").contains("did not work"));
        assertEquals(2, b.jobs.size());
    }

    @Test public void countsMisses() {
        Learning.Book b = new Learning.Book();
        b.miss("open hotstar");
        b.miss("Open Hotstar");
        b.miss("call sita");
        assertEquals(2, b.misses.size());
        assertEquals("open hotstar", b.topMisses(1).get(0).what.toLowerCase());
        assertEquals(2, b.topMisses(1).get(0).count);
        assertTrue(Learning.isMiss("app not found: hotstar"));
        assertTrue(Learning.isMiss("not understood"));
        assertFalse(Learning.isMiss("opened YouTube"));
    }

    @Test public void savesAndLoads() {
        Learning.Book b = new Learning.Book();
        b.learnName("cloud", "com.anthropic.claude", "Claude");
        b.learnJob("open settings and tap wifi", true, Arrays.asList("Opened Settings", "Tapped [2] \"Wi\tFi\""));
        b.miss("open hotstar");
        b.miss("open hotstar");
        Learning.Book c = Learning.Book.parse(b.lines());
        assertEquals("com.anthropic.claude", c.pkgFor("cloud"));
        assertEquals(1, c.jobs.size());
        assertEquals(2, c.jobs.get(0).steps.size());
        assertEquals(2, c.misses.get(0).count);
        assertEquals(b.lines(), c.lines());
        // Broken lines are skipped.
        assertTrue(Learning.Book.parse(Arrays.asList("M\tx\thi", "junk", "N\tonly")).isEmpty());
    }

    @Test public void speaksWhatWasLearned() {
        Learning.Book b = new Learning.Book();
        assertTrue(Learning.speak(b).contains("haven't learned"));
        b.learnName("cloud", "com.anthropic.claude", "Claude");
        assertTrue(Learning.speak(b).contains("cloud means Claude"));
    }
}
