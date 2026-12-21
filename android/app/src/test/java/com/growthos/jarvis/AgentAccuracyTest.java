package com.growthos.jarvis;

import static org.junit.Assert.*;
import java.util.Arrays;
import org.json.JSONObject;
import org.junit.Test;

/** The screen agent's usual ways of going wrong: dead taps, targets off screen, loops, and "open X and ..." chains. */
public class AgentAccuracyTest {
    private static JSONObject step(String json) throws Exception { return new JSONObject(json); }

    // ---------- a tap that did nothing (TapRetry) ----------

    @Test public void deadTapIsRetriedOnceWithAFingerTapOrTheParent() {
        assertEquals(TapRetry.CENTRE, TapRetry.plan(true, false, false, true, true)); // a real finger tap at its centre first
        assertEquals(TapRetry.PARENT, TapRetry.plan(true, false, false, false, true)); // no place on screen: the clickable parent
        assertEquals(TapRetry.NONE, TapRetry.plan(true, false, false, false, false));
    }

    @Test public void riskySwitchAndTextBoxTapsAreNeverRetried() {
        assertEquals(TapRetry.NONE, TapRetry.plan(false, false, false, true, true)); // asked first / reads like send, pay: never twice
        assertEquals(TapRetry.NONE, TapRetry.plan(true, true, false, true, true)); // a switch would flip back
        assertEquals(TapRetry.NONE, TapRetry.plan(true, false, true, true, true)); // a text box
    }

    @Test public void theModelIsToldWhenTheRetryAlsoDidNothing() {
        assertEquals(TapRetry.NO_EFFECT, TapRetry.after(TapRetry.CENTRE, 42, 42));
        assertEquals(TapRetry.WORKED, TapRetry.after(TapRetry.CENTRE, 42, 43));
        assertEquals(TapRetry.WORKED_PARENT, TapRetry.after(TapRetry.PARENT, 42, 43));
        assertFalse("planned steps stop after a dead tap", AgentQueue.lastStepOk(TapRetry.NO_EFFECT));
        assertTrue(AgentQueue.lastStepOk(TapRetry.WORKED));
        assertTrue(TapRetry.NO_EFFECT.contains("Don't tap that again"));
    }

    @Test public void parentMustBeARowNotTheWholePage() {
        assertTrue(TapRetry.smallEnough(1080, 200, 1080, 2400));
        assertFalse(TapRetry.smallEnough(1080, 2000, 1080, 2400));
        assertFalse(TapRetry.smallEnough(0, 200, 1080, 2400));
        assertEquals(50f, TapRetry.percent(540, 1080), 0.01f);
        assertTrue(TapRetry.percent(10, 0) < 0);
    }

    // ---------- target not on screen (AgentFind) ----------

    @Test public void findScrollsAFewTimesThenGivesUp() {
        assertEquals(AgentFind.FOUND, AgentFind.decide(true, 0, 0, 5)); // already there
        assertEquals(AgentFind.SCROLL, AgentFind.decide(false, 0, 0, 5));
        assertEquals(AgentFind.SCROLL, AgentFind.decide(false, 2, 4, 5));
        assertEquals(AgentFind.FOUND, AgentFind.decide(true, 3, 4, 5));
        assertEquals(AgentFind.GIVE_UP, AgentFind.decide(false, AgentFind.MAX_SCROLLS, 4, 5));
        assertEquals(AgentFind.END, AgentFind.decide(false, 2, 7, 7)); // the list stopped moving: its end
        assertEquals(AgentFind.SCROLL, AgentFind.decide(false, 1, 0, 0)); // unknown screens never count as the end
    }

    @Test public void findWordsDirectionAndNotes() {
        assertEquals("down", AgentFind.direction(""));
        assertEquals("down", AgentFind.direction("sideways"));
        assertEquals("up", AgentFind.direction(" UP "));
        assertEquals("Dark mode", AgentFind.words("  Dark   mode "));
        assertEquals("", AgentFind.words(null));
        assertEquals(60, AgentFind.words(new String(new char[90]).replace('\0', 'a')).length());
        assertTrue(AgentFind.note(AgentFind.FOUND, "dark mode", "Dark mode", 2).contains("found \"Dark mode\""));
        assertTrue(AgentFind.note(AgentFind.FOUND, "dark mode", "Dark mode", 0).contains("already on this screen"));
        assertTrue(AgentFind.note(AgentFind.END, "dark mode", "", 1).contains("end of the list"));
        assertTrue(AgentFind.note(AgentFind.GIVE_UP, "dark mode", "", 4).contains("not found"));
        assertTrue(AgentFind.PROMPT.startsWith("- find:"));
    }

    // ---------- loops (AgentLoop) ----------

    @Test public void sameStepOnTheSameScreenThreeTimesStops() throws Exception {
        AgentLoop l = new AgentLoop();
        JSONObject tap = step("{\"action\":\"tap\",\"id\":4}");
        assertNull(l.see(100, tap, "Profile"));
        assertNull(l.see(200, step("{\"action\":\"back\"}"), ""));
        assertNull(l.see(100, tap, "Profile"));
        assertNull(l.see(300, step("{\"action\":\"scroll\",\"direction\":\"down\"}"), ""));
        String why = l.see(100, tap, "Profile");
        assertNotNull(why);
        assertTrue(why, why.contains("tap Profile") && why.startsWith("Boss,"));
    }

    @Test public void sameElementOnChangingScreensIsFine() throws Exception {
        AgentLoop l = new AgentLoop();
        JSONObject plus = step("{\"action\":\"tap\",\"id\":7}");
        for (int fp = 1; fp <= 6; fp++) assertNull(l.see(fp * 11, plus, "+")); // the count goes up each time: the screen changes
    }

    @Test public void askingNotingAndUnknownScreensAreNotCounted() throws Exception {
        AgentLoop l = new AgentLoop();
        for (int i = 0; i < 5; i++) {
            assertNull(l.see(100, step("{\"action\":\"note\",\"text\":\"price 20\"}"), ""));
            assertNull(l.see(100, step("{\"action\":\"ask\"}"), ""));
            assertNull(l.see(0, step("{\"action\":\"tap\",\"id\":1}"), "Like"));
        }
    }

    @Test public void bouncingBetweenTwoScreensStops() throws Exception {
        AgentLoop l = new AgentLoop();
        assertNull(l.see(1, step("{\"action\":\"tap\",\"id\":3}"), "Reels"));
        assertNull(l.see(2, step("{\"action\":\"back\"}"), ""));
        assertNull(l.see(1, step("{\"action\":\"tap\",\"id\":5}"), "Search"));
        assertNull(l.see(2, step("{\"action\":\"scroll\",\"direction\":\"down\"}"), ""));
        String why = l.see(1, step("{\"action\":\"tap\",\"id\":6}"), "Home");
        assertNotNull(why);
        assertTrue(why.contains("back and forth"));
    }

    @Test public void visitingDifferentScreensIsNotABounce() {
        assertFalse(AgentLoop.bouncing(Arrays.asList(1, 2, 1, 3, 1, 4, 1))); // list, item 1, list, item 2...
        assertFalse(AgentLoop.bouncing(Arrays.asList(1, 2, 1, 2))); // too few
        assertTrue(AgentLoop.bouncing(Arrays.asList(9, 1, 2, 1, 2, 1)));
    }

    @Test public void stepKeysUseWordsOrSpot() throws Exception {
        assertEquals(AgentLoop.key(step("{\"action\":\"tap\",\"id\":3}"), "Like"), AgentLoop.key(step("{\"action\":\"tap\",\"id\":9}"), "like"));
        assertEquals(AgentLoop.key(step("{\"action\":\"tap\",\"x\":50,\"y\":20}"), ""), AgentLoop.key(step("{\"action\":\"tap\",\"x\":51,\"y\":21}"), ""));
        assertNotEquals(AgentLoop.key(step("{\"action\":\"type\",\"text\":\"a\"}"), "Search"), AgentLoop.key(step("{\"action\":\"type\",\"text\":\"b\"}"), "Search"));
        assertTrue(AgentLoop.counts("find"));
        assertFalse(AgentLoop.counts("done"));
    }

    // ---------- "open X and ..." (OpenThen) ----------

    @Test public void openThenSplitsTheAppFromTheJob() {
        assertArrayEquals(new String[] {"instagram", "go to my profile"}, OpenThen.split("open instagram and go to my profile"));
        assertArrayEquals(new String[] {"instagram", "go to my profile"}, OpenThen.split("Hey Jarvis, open Instagram then go to my profile there."));
        assertArrayEquals(new String[] {"youtube", "show my subscriptions"}, OpenThen.split("launch the youtube app and then show my subscriptions"));
        assertArrayEquals(new String[] {"amazon", "check my orders"}, OpenThen.split("open amazon, check my orders"));
        assertNull(OpenThen.split("open instagram"));
        assertNull(OpenThen.split("go to my profile"));
        assertNull(OpenThen.split(null));
    }

    @Test public void onlyJobsJarvisCantDoAloneGoToTheAgent() {
        VoiceCommand.Type OPEN = VoiceCommand.Type.OPEN_APP, UNK = VoiceCommand.Type.UNKNOWN;
        assertTrue(OpenThen.inApp(OPEN, UNK, false, "go to my profile"));
        assertTrue(OpenThen.inApp(OPEN, OPEN, false, "show my subscriptions")); // not an app
        assertTrue(OpenThen.inApp(OPEN, OPEN, true, "go to settings")); // that app's settings
        assertFalse(OpenThen.inApp(OPEN, OPEN, true, "open whatsapp")); // two apps
        assertFalse(OpenThen.inApp(OPEN, VoiceCommand.Type.DND, false, "turn on dnd")); // a phone command
        assertFalse(OpenThen.inApp(VoiceCommand.Type.SEARCH, UNK, false, "search cats")); // Jarvis's own search
        assertFalse(OpenThen.inApp(VoiceCommand.Type.SEND_MESSAGE, UNK, false, "send hi to ravi"));
        assertEquals("In Instagram: go to my profile", OpenThen.goal("Instagram", "go to my profile"));
    }

    @Test public void realSentencesAreReadTheRightWay() {
        String[] p = OpenThen.split("open instagram and go to my profile");
        assertTrue(OpenThen.inApp(VoiceCommand.parse("open instagram and go to my profile").type, VoiceCommand.parse(p[1]).type, false, p[1]));
        p = OpenThen.split("open gmail and turn on dnd");
        assertFalse(OpenThen.inApp(VoiceCommand.parse("open gmail and turn on dnd").type, VoiceCommand.parse(p[1]).type, false, p[1]));
        p = OpenThen.split("open whatsapp and send hi to ravi");
        assertFalse(p != null && OpenThen.inApp(VoiceCommand.parse("open whatsapp and send hi to ravi").type, VoiceCommand.parse(p[1]).type, false, p[1]));
    }
}
