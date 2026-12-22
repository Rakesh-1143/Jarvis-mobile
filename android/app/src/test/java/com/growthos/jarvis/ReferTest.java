package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;

/** The decision logic of {@link Refer}: corrections, undo, "more", "the same to Priya", "the other one". */
public class ReferTest {
    private static final VoiceCommand OPEN_CLOCK = new VoiceCommand(VoiceCommand.Type.OPEN_APP, "clock");
    private static final VoiceCommand CALL_RAHUL = new VoiceCommand(VoiceCommand.Type.CALL, "rahul kumar");
    private static final VoiceCommand MSG_RAHUL = VoiceCommand.message("rahul", "i'm late");

    private static Refer.Fix read(String said, VoiceCommand last) {
        return Refer.read(said, VoiceCommand.parse(said).type, last, 5_000, true, "clock", 5_000, null, -1, 0, null);
    }

    @Test public void wrongAppCorrections() {
        Refer.Fix f = Refer.appFix(Refer.clean("not clock, Claude"), "clock");
        assertEquals(Refer.Kind.APP, f.kind);
        assertEquals("claude", f.words);
        assertFalse(f.loose); // anchored on the app just opened
        assertEquals("claude", Refer.appFix("claude not clock", "clock").words);
        assertEquals("claude", Refer.appFix("no not the clock app claude", "clock").words);
        assertEquals("", Refer.appFix("galat app", "clock").words);
        assertEquals("", Refer.appFix("arre galat app khol diya", "clock").words);
        assertEquals("", Refer.appFix("ye wala nahi", "clock").words);
        assertEquals("claude", Refer.appFix(Refer.clean("nahi, Claude bola"), "clock").words);
        assertTrue(Refer.appFix("nahi claude bola", "clock").loose); // only when Claude really is an app
        assertEquals("claude", Refer.appFix("maine claude bola tha", "clock").words);
        assertEquals("claude", Refer.appFix("galat app claude kholo", "clock").words);
        assertEquals("claude", Refer.appFix("no open claude", "clock").words);
        assertEquals("claude", Refer.appFix("no i want claude", "the clock app").words);
        // not corrections
        assertNull(Refer.appFix("kya bola", "clock")); // "what did you say"
        assertNull(Refer.appFix("no thanks", "clock"));
        assertNull(Refer.appFix("not clock clock", "clock"));
        assertNull(Refer.appFix("no 7", "clock"));
        assertNull(Refer.appFix("open youtube", "clock"));
    }

    @Test public void appCorrectionOnlyRightAfterOpeningAnApp() {
        assertEquals(Refer.Kind.APP, read("not clock, Claude", OPEN_CLOCK).kind);
        assertEquals(Refer.Kind.APP, read("galat app", OPEN_CLOCK).kind);
        // after a call, "galat app" is no app correction
        assertNull(read("galat app", CALL_RAHUL));
        // too late, or no app opened just now
        assertNull(Refer.read("galat app", VoiceCommand.Type.UNKNOWN, OPEN_CLOCK, Refer.SOON_MS + 1, true, "clock", 5_000, null, -1, 0, null));
        assertNull(Refer.read("galat app", VoiceCommand.Type.UNKNOWN, OPEN_CLOCK, 5_000, true, "", 5_000, null, -1, 0, null));
        // conversation mode (no wake word): only within 30 seconds
        assertNotNull(Refer.read("galat app", VoiceCommand.Type.UNKNOWN, OPEN_CLOCK, 20_000, false, "clock", 20_000, null, -1, 0, null));
        assertNull(Refer.read("galat app", VoiceCommand.Type.UNKNOWN, OPEN_CLOCK, 40_000, false, "clock", 40_000, null, -1, 0, null));
        // "no, I said Claude" is already a CORRECT command: left to it
        assertNull(read("no i said claude", OPEN_CLOCK));
    }

    @Test public void wrongPersonCorrections() {
        Refer.Fix f = read("no, call Rahul Sharma not Rahul Kumar", CALL_RAHUL);
        assertEquals(Refer.Kind.PERSON, f.kind);
        assertEquals("rahul sharma", f.words);
        f = read("not rahul kumar, rahul sharma", CALL_RAHUL);
        assertEquals("rahul sharma", f.words);
        assertFalse(f.loose); // anchored on the wrong name
        assertEquals("", read("wrong person", CALL_RAHUL).words);
        assertEquals("", read("galat number", CALL_RAHUL).words);
        assertEquals("rahul sharma", read("nahi rahul sharma ko call karo", CALL_RAHUL).words);
        assertEquals("rahul sharma", read("rahul sharma ko bola tha", CALL_RAHUL).words);
        // "no I said Rahul Sharma" parses as CORRECT; after a call it is about the person
        assertEquals(VoiceCommand.Type.CORRECT, VoiceCommand.parse("no i said rahul sharma").type);
        assertEquals("rahul sharma", read("no i said rahul sharma", CALL_RAHUL).words);
        assertEquals("priya", read("no i meant priya", MSG_RAHUL).words);
        // the same person, or no name
        assertNull(read("no call rahul kumar", CALL_RAHUL));
        assertNull(read("no", CALL_RAHUL)); // a bare "no" is the doubt in Learning
        assertNull(read("not now", CALL_RAHUL));
    }

    @Test public void remembersOnlyRealMixUps() {
        assertTrue(Refer.learnable("rahul", "Rahul Kumar", "Rahul Sharma"));
        assertTrue(Refer.learnable("raul", null, "Rahul Sharma"));
        assertFalse(Refer.learnable("rahul kumar", "Rahul Kumar", "Rahul Sharma")); // named in full: keep that contact reachable
        assertFalse(Refer.learnable("rahul sharma", "Rahul Kumar", "Rahul Sharma"));
        assertFalse(Refer.learnable("him", "Rahul Kumar", "Rahul Sharma"));
        assertFalse(Refer.learnable("", "Rahul Kumar", "Rahul Sharma"));
        assertTrue(Refer.clearCorrection("no, call Rahul Sharma not Rahul Kumar"));
        assertTrue(Refer.clearCorrection("rahul sharma ko bola tha"));
        assertFalse(Refer.clearCorrection("nahi bhai")); // loose: done (asked first), never remembered
        String saved = Refer.withName("", "Rahul", "Rahul Sharma");
        assertEquals("Rahul Sharma", Refer.nameFor(saved, "rahul"));
        assertNull(Refer.nameFor(saved, "rahul kumar"));
        saved = Refer.withName(saved, "rahul", "Rahul Verma");
        assertEquals("Rahul Verma", Refer.nameFor(saved, "Rahul"));
        assertEquals(1, Refer.parseNames(saved).size());
        for (int i = 0; i < 40; i++) saved = Refer.withName(saved, "name" + i, "Person " + i);
        assertEquals(Refer.MAX_NAMES, Refer.parseNames(saved).size());
        assertEquals("Person 39", Refer.nameFor(saved, "name39"));
    }

    @Test public void undoPhrasings() {
        for (String s : new String[]{"wapas karo", "wapas kar do", "pehle jaisa karo", "pehle jaisa", "jaisa tha waisa karo", "undo karo", "revert that",
                "change it back", "set it back", "go back to how it was", "sorry undo that", "never mind undo that", "galti se wapas karo", "like before"}) {
            VoiceCommand c = Refer.undoWords(Refer.clean(s));
            assertNotNull(s, c);
            assertEquals(s, VoiceCommand.Type.UNDO, c.type);
        }
        VoiceCommand off = Refer.undoWords(Refer.clean("never mind, turn it off"));
        assertEquals(VoiceCommand.Type.IT_SWITCH, off.type);
        assertEquals("off", off.target);
        assertEquals("off", Refer.undoWords("isko band karo").target);
        assertEquals("off", Refer.undoWords("wapas band kar do").target);
        assertEquals("on", Refer.undoWords("usko on karo").target);
        for (String s : new String[]{"never mind", "wapas jao", "wapas call karo", "go back", "turn on wifi", "sorry"}) assertNull(s, Refer.undoWords(Refer.clean(s)));
    }

    @Test public void undoPutsBackTheLevelFromBefore() {
        VoiceCommand set = new VoiceCommand(VoiceCommand.Type.VOLUME_SET, "80");
        VoiceCommand back = Refer.undo(set, set, "30");
        assertEquals(VoiceCommand.Type.VOLUME_SET, back.type);
        assertEquals("30", back.target);
        assertNull(Refer.undo(set, new VoiceCommand(VoiceCommand.Type.VOLUME_SET, "80"), "30")); // a level kept for another command
        assertNull(Refer.undo(set, set, null));
        VoiceCommand bright = new VoiceCommand(VoiceCommand.Type.BRIGHTNESS, "set:90");
        assertEquals("auto:on", Refer.undo(bright, bright, "auto:on").target);
        assertEquals("set:40", Refer.undo(bright, bright, "set:40").target);
        // the opposite still wins where there is one
        VoiceCommand wifi = new VoiceCommand(VoiceCommand.Type.TOGGLE, "wifi", "on");
        assertEquals("off", Refer.undo(wifi, null, null).message);
        assertNull(Refer.undo(CALL_RAHUL, null, null)); // a call is never "undone" by calling again
    }

    @Test public void moreAndLess() {
        VoiceCommand up = new VoiceCommand(VoiceCommand.Type.VOLUME, "up"), down = new VoiceCommand(VoiceCommand.Type.VOLUME, "down");
        assertEquals("up", Refer.more("more", up).target);
        assertEquals("up", Refer.more("a bit more", up).target);
        assertEquals("down", Refer.more("thoda aur", down).target);
        assertEquals("down", Refer.more("less", up).target);
        assertEquals("up", Refer.more("thoda kam", down).target);
        VoiceCommand set = new VoiceCommand(VoiceCommand.Type.VOLUME_SET, "50");
        assertEquals(VoiceCommand.Type.VOLUME, Refer.more("a little more", set).type);
        assertEquals("up", Refer.more("a little more", set).target);
        VoiceCommand bright = new VoiceCommand(VoiceCommand.Type.BRIGHTNESS, "set:50");
        assertEquals(VoiceCommand.Type.BRIGHTNESS, Refer.more("thoda kam", bright).type);
        assertEquals("down", Refer.more("thoda kam", bright).target);
        assertNull(Refer.more("more", new VoiceCommand(VoiceCommand.Type.TORCH, "on")));
        assertNull(Refer.more("more", new VoiceCommand(VoiceCommand.Type.VOLUME, "mute")));
        assertNull(Refer.more("more songs", up));
    }

    @Test public void theSameToSomeoneElse() {
        VoiceCommand c = Refer.alsoTo("also message priya", MSG_RAHUL);
        assertEquals(VoiceCommand.Type.SEND_MESSAGE, c.type);
        assertEquals("priya", c.target);
        assertEquals("i'm late", c.message);
        assertEquals("priya", Refer.alsoTo("priya ko bhi bhejo", MSG_RAHUL).target);
        assertEquals("priya", Refer.alsoTo("send it to priya too", MSG_RAHUL).target);
        assertEquals("priya", Refer.alsoTo("same to priya", MSG_RAHUL).target);
        assertEquals("priya", Refer.alsoTo("message priya too", MSG_RAHUL).target);
        assertTrue(Refer.strictAlso("priya ko bhi"));
        assertFalse(Refer.strictAlso("and priya")); // loose: only when Priya is a contact
        assertEquals("priya", Refer.alsoTo("and priya", MSG_RAHUL).target);
        assertNull(Refer.alsoTo("also call priya", MSG_RAHUL)); // another action: a new command (asked first)
        assertNull(Refer.alsoTo("message her too", MSG_RAHUL));
        assertNull(Refer.alsoTo("also message rahul", MSG_RAHUL));
        assertNull(Refer.alsoTo("also message priya", VoiceCommand.message("rahul", "")));
        assertNull(Refer.alsoTo("also message priya", VoiceCommand.message("rahul", "the otp is 4567"))); // never passed on
        // after a call
        VoiceCommand call = Refer.alsoTo("priya ko bhi", CALL_RAHUL);
        assertEquals(VoiceCommand.Type.CALL, call.type);
        assertEquals("priya", call.target);
        assertEquals("priya", Refer.alsoTo("also call priya", CALL_RAHUL).target);
        assertNull(Refer.alsoTo("also message priya", CALL_RAHUL));
        assertNull(Refer.alsoTo("send it to priya", CALL_RAHUL));
        assertNull(Refer.alsoTo("priya ko bhi", new VoiceCommand(VoiceCommand.Type.TORCH, "on")));
    }

    @Test public void theOtherOne() {
        assertEquals(1, Refer.choice("the other one", 2, 0));
        assertEquals(0, Refer.choice("and the other one", 2, 1));
        assertEquals(1, Refer.choice("dusra wala", 2, 0));
        assertEquals(1, Refer.choice("the second one", 3, 0));
        assertEquals(2, Refer.choice("the last one", 3, 0));
        assertEquals(0, Refer.choice("pehla wala", 2, 1));
        assertEquals(-1, Refer.choice("the third one", 2, 0));
        assertEquals(-1, Refer.choice("the other one", 3, 0)); // which other? not guessed
        assertEquals(-1, Refer.choice("the other day", 2, 0));
        List<String> two = Arrays.asList("Ravi Kumar", "Ravi Teja");
        VoiceCommand callRavi = new VoiceCommand(VoiceCommand.Type.CALL, "ravi");
        Refer.Fix f = Refer.read("and the other one", VoiceCommand.Type.UNKNOWN, callRavi, 5_000, true, "", 0, two, 0, 5_000, null);
        assertEquals(Refer.Kind.RUN, f.kind);
        assertEquals(VoiceCommand.Type.CALL, f.run.type);
        assertEquals("Ravi Teja", f.run.target);
        // "no, the second one" after a call: a correction (an ongoing call is asked about, never ended by itself)
        assertEquals(Refer.Kind.PERSON, Refer.read("no the second one", VoiceCommand.Type.UNKNOWN, callRavi, 5_000, true, "", 0, two, 0, 5_000, null).kind);
        // the "which one" question is too old
        assertNull(Refer.read("the other one", VoiceCommand.Type.UNKNOWN, callRavi, 5_000, true, "", 0, two, 0, Refer.SOON_MS + 1, null));
        // apps: "Claude or Clock?" then "the other one"
        f = Refer.read("the other one", VoiceCommand.Type.UNKNOWN, new VoiceCommand(VoiceCommand.Type.OPEN_APP, "Claude"), 5_000, true, "claude", 5_000,
                Arrays.asList("Claude", "Clock"), 0, 5_000, null);
        assertEquals(VoiceCommand.Type.OPEN_APP, f.run.type);
        assertEquals("Clock", f.run.target);
    }

    @Test public void neverSendsCallsOrPaysByItself() throws Exception {
        // Everything Refer gives back for a person is a CALL / SEND_MESSAGE, which always asks "Call X?" / "Send it?" first.
        for (VoiceCommand c : new VoiceCommand[]{Refer.alsoTo("also message priya", MSG_RAHUL), Refer.alsoTo("priya ko bhi", CALL_RAHUL),
                Refer.withTarget(CALL_RAHUL, "Rahul Sharma"), Refer.withTarget(MSG_RAHUL, "Priya")})
            assertTrue(c.type.name(), Refer.isPersonAction(c.type));
        // The phone side only hands commands to the usual runner: it never taps send, dials or opens a chat itself.
        String src = new String(Files.readAllBytes(Paths.get("src/main/java/com/growthos/jarvis/FixLast.java")), StandardCharsets.UTF_8);
        for (String banned : new String[]{"WhatsAppSender.arm", "PhoneActions.call(", "AppOpener.open", "Learning.learnApp", "MONEY"}) assertFalse(banned, src.contains(banned));
        // the call in progress is only ended after a spoken yes
        assertTrue(src.contains("Should I end this call, Boss?"));
        assertTrue(src.indexOf("Recipients.saidYes(r)") < src.indexOf("PhoneActions.callControl(s, \"end\")"));
    }
}
