package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.After;
import org.junit.Test;

/** "open Claude" heard as "open clock": ask which, remember the answer; a nickname never opens a sound-alike app. */
public class AppChoiceTest {
    private static final AppMatcher.App CLAUDE = new AppMatcher.App("Claude", "com.anthropic.claude");
    private static final AppMatcher.App CLOCK = new AppMatcher.App("Clock", "com.google.android.deskclock");
    private static final AppMatcher.App CALENDAR = new AppMatcher.App("Calendar", "com.google.android.calendar");
    private static final AppMatcher.App CALCULATOR = new AppMatcher.App("Calculator", "com.google.android.calculator");
    private static final AppMatcher.App GPAY = new AppMatcher.App("Google Pay", "com.google.android.apps.nbu.paisa.user");
    private static final AppMatcher.App YOUTUBE = new AppMatcher.App("YouTube", "com.google.android.youtube");

    @After public void forget() { AppMatcher.learned = java.util.Collections.emptyMap(); }

    private static List<AppMatcher.App> apps(AppMatcher.App... a) { return new ArrayList<>(Arrays.asList(a)); }

    @Test public void nicknameNeverOpensASoundAlike() {
        List<AppMatcher.App> noClaude = apps(CLOCK, CALENDAR, CALCULATOR, YOUTUBE);
        for (String w : new String[]{"cloud", "claude", "claud", "clod", "cloude", "clawed"}) {
            assertNull(w, AppMatcher.match(w, noClaude));
            assertNull(w, AppMatcher.matchSpoken(w, noClaude));
            assertNull(w, AppMatcher.tolerant(w, noClaude));
            assertTrue(w, AppMatcher.aliasMissing(w, noClaude));
        }
        assertFalse(AppMatcher.aliasMissing("cloud", apps(CLOCK, CLAUDE)));
        assertEquals("Claude", AppMatcher.match("cloud", apps(CLOCK, CLAUDE)).label);
        assertEquals("Clock", AppMatcher.match("clock", noClaude).label);
        assertEquals("Clock", AppMatcher.match("alarm", noClaude).label);
        assertEquals("Calculator", AppMatcher.match("calci", noClaude).label);
    }

    @Test public void asksWhenGuessesNameTwoLookAlikes() {
        List<AppMatcher.App> both = apps(CLOCK, CLAUDE, CALENDAR, CALCULATOR, YOUTUBE);
        AppChoice.Decision d = AppChoice.decide("open clock", Arrays.asList("open clock", "open cloud", "open claude"), both);
        assertNotNull(d);
        assertTrue(d.ask());
        assertEquals("Clock", d.first.label);
        assertEquals("Claude", d.second.label);
        assertEquals("Claude or Clock, Boss?", AppChoice.question(d.first, d.second, false));
        assertEquals("clock or cloud", d.key);
        AppChoice.Decision cal = AppChoice.decide("open calendar", Arrays.asList("open calendar", "open calculator"), both);
        assertNotNull(cal);
        assertTrue(cal.ask());
    }

    @Test public void oneAppMeansNoQuestion() {
        List<AppMatcher.App> both = apps(CLOCK, CLAUDE, YOUTUBE);
        assertNull(AppChoice.decide("open clock", Arrays.asList("open clock", "open clocks"), both));
        assertNull(AppChoice.decide("open claude", Arrays.asList("open claude", "open cloud"), both));
        assertNull(AppChoice.decide("open claude", Arrays.asList("open claude"), both));
        assertEquals("Claude", AppMatcher.match(VoiceCommand.parse("open claude").target, both).label);
        assertEquals("Clock", AppMatcher.match(VoiceCommand.parse("open clock").target, both).label);
        // No Claude installed: "open clock" with a "cloud" guess opens the Clock as before.
        assertNull(AppChoice.decide("open clock", Arrays.asList("open clock", "open cloud"), apps(CLOCK, YOUTUBE)));
        // Two apps that sound nothing alike are not a choice; a far-off 4th guess is never looked at.
        assertNull(AppChoice.decide("open clock", Arrays.asList("open clock", "open youtube"), both));
        assertNull(AppChoice.decide("open clock", Arrays.asList("open clock", "open clocks", "open clock app", "open claude"), both));
    }

    @Test public void neverAsksAboutMoneyApps() {
        AppMatcher.App gallery = new AppMatcher.App("Gallery", "com.oneplus.gallery");
        assertNull(AppChoice.decide("open gallery", Arrays.asList("open gallery", "open google pay"), apps(gallery, GPAY)));
    }

    @Test public void learnedChoiceOpensWithoutAsking() {
        List<AppMatcher.App> both = apps(CLOCK, CLAUDE);
        Map<String, String> m = new HashMap<>();
        m.put(AppChoice.pairKey("clock", "cloud"), CLAUDE.packageName);
        AppMatcher.learned = m;
        AppChoice.Decision d = AppChoice.decide("open clock", Arrays.asList("open clock", "open cloud"), both);
        assertNotNull(d);
        assertFalse(d.ask());
        assertEquals("Claude", d.open.label);
        // The owner's own taught words win too.
        Map<String, String> t = new HashMap<>();
        t.put("cloud", CLAUDE.packageName);
        AppMatcher.learned = t;
        d = AppChoice.decide("open clock", Arrays.asList("open clock", "open cloud"), both);
        assertEquals("Claude", d.open.label);
    }

    @Test public void readsTheAnswer() {
        assertEquals("Claude", AppChoice.answer(Arrays.asList("claude"), CLOCK, CLAUDE).label);
        assertEquals("Claude", AppChoice.answer(Arrays.asList("cloud"), CLOCK, CLAUDE).label);
        assertEquals("Claude", AppChoice.answer(Arrays.asList("open claude please"), CLOCK, CLAUDE).label);
        assertEquals("Clock", AppChoice.answer(Arrays.asList("the clock"), CLOCK, CLAUDE).label);
        assertEquals("Claude", AppChoice.answer(Arrays.asList("first"), CLOCK, CLAUDE).label);
        assertEquals("Clock", AppChoice.answer(Arrays.asList("second one"), CLOCK, CLAUDE).label);
        assertNull(AppChoice.answer(Arrays.asList("hmm"), CLOCK, CLAUDE));
        assertNull(AppChoice.answer(Arrays.asList("no"), CLOCK, CLAUDE));
    }
}
