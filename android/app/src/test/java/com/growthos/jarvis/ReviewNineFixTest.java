package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.After;
import org.junit.Test;

/** Review of PR 171: learned app words vs known names, AI switch wording, type-and-send, mic busy. */
public class ReviewNineFixTest {
    private static final AppMatcher.App CLAUDE = new AppMatcher.App("Claude", "com.anthropic.claude");
    private static final AppMatcher.App CLOCK = new AppMatcher.App("Clock", "com.google.android.deskclock");
    private static final AppMatcher.App CHROME = new AppMatcher.App("Chrome", "com.android.chrome");
    private static final AppMatcher.App FIREFOX = new AppMatcher.App("Firefox", "org.mozilla.firefox");
    private static final AppMatcher.App NOTES = new AppMatcher.App("Keep Notes", "com.google.android.keep");

    @After public void forget() { AppMatcher.learned = java.util.Collections.emptyMap(); AppMatcher.takeContradicted(); }

    private static List<AppMatcher.App> apps(AppMatcher.App... a) { return new ArrayList<>(Arrays.asList(a)); }

    private static void learn(String words, AppMatcher.App app) {
        Map<String, String> m = new HashMap<>(AppMatcher.learned);
        m.put(words, app.packageName);
        AppMatcher.learned = m;
    }

    @Test public void learnedCloudAsClockNoLongerWinsOverClaude() {
        learn("cloud", CLOCK);
        assertEquals("Claude", AppMatcher.match("cloud", apps(CLOCK, CLAUDE)).label);
        assertEquals(Arrays.asList("cloud"), AppMatcher.takeContradicted()); // the bad entry is dropped by the caller
        assertTrue(AppMatcher.takeContradicted().isEmpty()); // once
        // The guesses then ask "Claude or Clock" instead of opening the Clock silently.
        AppChoice.Decision d = AppChoice.decide("open clock", Arrays.asList("open clock", "open cloud"), apps(CLOCK, CLAUDE));
        assertTrue(d != null && d.ask());
        AppMatcher.takeContradicted();
        // No Claude installed: the learned choice still stands.
        assertEquals("Clock", AppMatcher.match("cloud", apps(CLOCK)).label);
        assertTrue(AppMatcher.takeContradicted().isEmpty());
    }

    @Test public void learningKeptForWordsThatAreNotAKnownNameOrSoundNothingAlike() {
        learn("browser", FIREFOX); // taught on purpose: Firefox sounds nothing like "browser"
        assertEquals("Firefox", AppMatcher.match("browser", apps(CHROME, FIREFOX)).label);
        learn("notes", NOTES); // not a known name at all
        assertEquals("Keep Notes", AppMatcher.match("notes", apps(NOTES, CLOCK)).label);
        learn("cloud", CLAUDE); // agrees with the known name
        assertEquals("Claude", AppMatcher.match("cloud", apps(CLOCK, CLAUDE)).label);
        assertTrue(AppMatcher.takeContradicted().isEmpty());
        assertNull(AppMatcher.aliasInstead("cloud", CLAUDE, apps(CLOCK, CLAUDE)));
        assertEquals("Claude", AppMatcher.aliasInstead("cloud", CLOCK, apps(CLOCK, CLAUDE)).label);
    }

    @Test public void goAndMoveToCloudAreNotAnAiSwitch() {
        for (String s : new String[]{"go to claude", "go to cloud", "move to cloud", "go back to claude"}) {
            assertNull(s, AiVoice.parse(s));
            assertFalse(s, "moto14:ai".equals(VoiceCommand.parse(s).target));
        }
        assertEquals("use:CLAUDE", AiVoice.parse("switch to claude")[2]);
        assertEquals("use:CLAUDE", AiVoice.parse("move the ai to claude")[2]);
        assertEquals("use:GEMINI", AiVoice.parse("switch back to gemini")[2]);
        assertNull(AiVoice.parse("upload to cloud"));
        assertNull(AiVoice.parse("use cloud storage"));
    }

    @Test public void typeSendNeverTapsAPaymentButton() {
        int[] box = {0, 2000, 800, 2100};
        assertEquals(-1, TypeSend.pickSend(new String[]{"Send payment"}, new int[][]{{850, 2000, 950, 2100}}, box));
        assertEquals(-1, TypeSend.pickSend(new String[]{"Send money"}, new int[][]{{850, 2000, 950, 2100}}, box));
        assertEquals(1, TypeSend.pickSend(new String[]{"Payment send payment btn", "Send"}, new int[][]{{700, 2000, 800, 2100}, {900, 2000, 1000, 2100}}, box));
        assertEquals(0, TypeSend.pickSend(new String[]{"Send message"}, new int[][]{{850, 2000, 950, 2100}}, box));
    }

    @Test public void hintGivenBackAsTextIsAnEmptyBox() {
        assertTrue(TypeSend.emptyBox("Type a message", "Type a message", false));
        assertTrue(TypeSend.emptyBox(null, "Message", false));
        assertTrue(TypeSend.emptyBox("Message", null, true));
        assertFalse(TypeSend.emptyBox("see you", "Message", false));
    }

    @Test public void sendingWaitsForAYesAndNamesTheWholeText() {
        assertEquals("Send \"hi\", Boss?", TypeSend.question("hi"));
        assertEquals("Send \"old draft hi\", Boss?", TypeSend.question("old draft hi"));
        assertEquals("gone", TypeSend.sendTyped()); // nothing typed: nothing can be sent
    }

    @Test public void staleSilenceIsNotMicBusy() {
        assertTrue(MicBusy.silencedNow(true, true, true));
        assertFalse("paused: the flag is from before", MicBusy.silencedNow(false, true, true));
        assertFalse("recording stopped", MicBusy.silencedNow(true, false, true));
        assertFalse(MicBusy.silencedNow(true, true, false));
    }
}
