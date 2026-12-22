package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import org.junit.Test;

/** Review 13: follow-ups (Refer / FixLast), find's way back on endless feeds, numbers with a unit letter. */
public class Review13Test {
    private static final VoiceCommand OPEN_CLOCK = new VoiceCommand(VoiceCommand.Type.OPEN_APP, "clock");
    private static final VoiceCommand CALL_RAHUL = new VoiceCommand(VoiceCommand.Type.CALL, "rahul kumar");
    private static final VoiceCommand MSG_RAHUL = VoiceCommand.message("rahul", "i'm late");

    private static Refer.Fix read(String said, VoiceCommand last, boolean woke) {
        return Refer.read(said, VoiceCommand.parse(said).type, last, 5_000, woke, "clock", 5_000, null, -1, 0, null);
    }

    private static String src(String file) throws Exception {
        return new String(Files.readAllBytes(Paths.get("src/main/java/com/growthos/jarvis/" + file)), StandardCharsets.UTF_8);
    }

    /** "Hey Jarvis, no, open YouTube" a minute after opening Clock used to teach "clock = YouTube". */
    @Test public void looseNoOpenOnlyOpensAndTeachesNothing() throws Exception {
        Refer.Fix f = read("no, open youtube", OPEN_CLOCK, true);
        assertNotNull(f);
        assertEquals("youtube", f.words);
        assertFalse(Refer.teachesApp(f, "no, open youtube"));
        assertFalse(Refer.teachesApp(read("nahi youtube kholo", OPEN_CLOCK, true), "nahi youtube kholo"));
        // clear corrections still teach
        assertTrue(Refer.teachesApp(read("not clock, Claude", OPEN_CLOCK, true), "not clock, Claude"));
        assertTrue(Refer.teachesApp(read("galat app claude kholo", OPEN_CLOCK, true), "galat app claude kholo"));
        assertTrue(Refer.teachesApp(read("galat app", OPEN_CLOCK, true), "galat app"));
        String fix = src("FixLast.java");
        assertTrue(fix.contains("teach ? VoiceCommand.Type.CORRECT : VoiceCommand.Type.OPEN_APP"));
    }

    /** "no, play music" / "no, what's the time" after opening an app are new commands, not app names. */
    @Test public void noThenAnotherCommandIsNoAppCorrection() {
        assertNull(read("no, play music", OPEN_CLOCK, true));
        assertNull(read("no, what's the time", OPEN_CLOCK, true));
        assertNull(read("no, call mom", OPEN_CLOCK, true));
        // app names that read as something else alone still count
        assertEquals("google maps", read("no, open google maps", OPEN_CLOCK, true).words);
        assertEquals("youtube", read("no youtube", OPEN_CLOCK, true).words);
    }

    /** After a call, "no, message Priya hello" used to become "call Priya"; "no, open YouTube" a contact named so. */
    @Test public void noThenAnotherKindOfActionIsANewCommand() {
        assertNull(read("no, message priya hello", CALL_RAHUL, true));
        assertNull(read("no, call priya", MSG_RAHUL, true));
        assertNull(read("no, open youtube", CALL_RAHUL, true));
        assertNull(read("no, what's the weather", CALL_RAHUL, true));
        // real corrections still read
        assertEquals("mom", read("no, call mom", CALL_RAHUL, true).words);
        assertEquals("rahul sharma", read("no call rahul sharma not rahul kumar", CALL_RAHUL, true).words);
        assertEquals("priya", read("no i said priya", MSG_RAHUL, true).words);
        assertEquals("priya", read("no, message priya", MSG_RAHUL, true).words);
    }

    /** "also message Priya" heard without the wake word (a TV) must name a real contact before it goes anywhere. */
    @Test public void sameToSomeoneElseWithoutWakeWordNeedsAContact() throws Exception {
        Refer.Fix strict = read("also message priya", MSG_RAHUL, false);
        assertNotNull(strict);
        assertFalse(strict.loose);
        assertTrue(Refer.needsContact(strict, true));
        assertFalse(Refer.needsContact(strict, false)); // said with "Hey Jarvis": the usual "Send it, Boss?" decides
        Refer.Fix loose = read("and priya", MSG_RAHUL, true);
        assertTrue(Refer.needsContact(loose, false));
        assertFalse(Refer.needsContact(read("more", new VoiceCommand(VoiceCommand.Type.VOLUME, "up"), true), true));
        assertTrue(src("FixLast.java").contains("Refer.needsContact(f, s.sessionListen) && !isContact(run.target)"));
        // and only within the short window: never an old message long after
        assertNull(Refer.read("also message priya", VoiceCommand.Type.UNKNOWN, MSG_RAHUL, Refer.QUIET_MS + 1, false, "", 0, null, -1, 0, null));
        assertNull(Refer.read("also message priya", VoiceCommand.Type.UNKNOWN, MSG_RAHUL, Refer.SOON_MS + 1, true, "", 0, null, -1, 0, null));
    }

    /** "Forget what you learned" clears the contacts the owner said they meant too (kept apart from Learning). */
    @Test public void forgettingLearningForgetsPreferredContacts() throws Exception {
        String org = src("OrganizerCommands.java");
        int reset = org.indexOf("case RESET_LEARNING: {");
        assertTrue(reset > 0);
        assertTrue(org.indexOf("FixLast.forgetNames(s)", reset) > reset);
        assertTrue(src("AssistantSetupActivity.java").contains("Learning.clear(this); FixLast.forgetNames(this);"));
        assertTrue(src("FixLast.java").contains("remove(KEY_NAMES)"));
    }

    /** Turned round at the top of an endless feed: the way down gets the usual few scrolls, not the long way back. */
    @Test public void findWayBackDownAnEndlessFeedIsCapped() {
        assertEquals(AgentFind.MAX_SCROLLS, AgentFind.backLimit("down", 0));
        assertEquals(AgentFind.MAX_SCROLLS, AgentFind.backLimit("down", 3));
        assertEquals(AgentFind.BACK_SCROLLS + 2, AgentFind.backLimit("up", 2)); // the bottom was reached: bounded above
        // an endless feed (the screen always changes) gives up at the limit
        assertEquals(AgentFind.GIVE_UP, AgentFind.decide(false, AgentFind.MAX_SCROLLS, 1, 2, AgentFind.backLimit("down", 0)));
    }

    /** "1.5x" speed, "1080p" quality and "2x" zoom still have their number; "row 6a" is still not "row 6". */
    @Test public void unitLetterKeepsTheNumber() {
        assertTrue(AgentFind.numbersAgree("1 5x", "1 5"));
        assertTrue(AgentFind.numbersAgree("1080p", "1080"));
        assertTrue(AgentFind.numbersAgree("playback speed 2x", "2"));
        assertTrue(AgentFind.numbersAgree("1 5x", "1 5x"));
        assertFalse(AgentFind.numbersAgree("row 6a", "row 6"));
        assertFalse(AgentFind.numbersAgree("15x", "1 5")); // 1.5 is not 15
        assertFalse(AgentFind.numbersAgree("1 5", "15"));
        assertFalse(AgentFind.numbersAgree("chat row 6", "chat row 60"));
        assertFalse(AgentFind.numbersAgree("720p", "1080"));
    }
}
