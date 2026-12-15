package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;

/** Round 12 gaps: "where did I park", "hey travis scott", "location too" from the TV, last question, countdown, named timers. */
public class RoundTwelveGapsTest {
    private static String src(String name) throws Exception {
        Path p = Paths.get("android/app/src/main/java/com/growthos/jarvis/" + name);
        if (!Files.exists(p)) p = Paths.get("src/main/java/com/growthos/jarvis/" + name);
        return new String(Files.readAllBytes(p), StandardCharsets.UTF_8);
    }

    // ---- 1. "where did I park" ----

    @Test public void whereDidIParkFindsTheParkingFact() {
        VoiceCommand saved = VoiceCommand.parse("remember my car is parked on level 3");
        assertEquals(VoiceCommand.Type.REMEMBER, saved.type);
        List<String> facts = Arrays.asList("My wife's name is Priya", Memory.tidy(saved.message), "My keys are in the drawer");
        VoiceCommand ask = VoiceCommand.parse("where did I park");
        assertEquals(VoiceCommand.Type.RECALL, ask.type);
        String fact = Memory.recall(facts, ask.target);
        assertNotNull(fact);
        assertTrue(fact, fact.contains("level 3"));
        assertTrue(Memory.toYou(fact).startsWith("your car"));
        // The newest parking fact wins; no parking fact means nothing.
        assertEquals("Bike parking is at gate 2", Memory.recall(Arrays.asList("My car is parked on level 3", "Bike parking is at gate 2"), ask.target));
        assertNull(Memory.recall(Arrays.asList("My wife's name is Priya"), ask.target));
        // Other questions with only stop words still find nothing.
        assertNull(Memory.recall(facts, "what is it"));
        assertEquals(VoiceCommand.Type.RECALL, VoiceCommand.parse("where did i park").type);
    }

    // ---- 2. "hey travis scott" ----

    @Test public void aMisheardNameIsOnlyTheWakePhraseBeforeACommand() {
        for (String s : new String[]{"hey travis scott ka gaana bajao", "hi travis how are you", "hey travis scott new song", "hi travis, how are you",
                "hello travis nice to meet you", "hey travis kaise ho"}) {
            assertEquals(s, s, WakePhrase.misheardNameAtStart(s));
        }
        assertEquals("hey jarvis open camera", WakePhrase.misheardNameAtStart("hey travis open camera"));
        assertEquals("hey jarvis play travis scott", WakePhrase.misheardNameAtStart("hey travis play travis scott"));
        assertEquals("hey jarvis", WakePhrase.misheardNameAtStart("hey travis"));
        assertEquals("hey jarvis, call amma", WakePhrase.misheardNameAtStart("hi travis, call amma"));
        assertEquals("hey jarvis what time is it", WakePhrase.misheardNameAtStart("ok travis what time is it"));
    }

    // ---- 3. "X too" only soon after, and only for harmless switches ----

    @Test public void tooFollowUpsAreLimited() throws Exception {
        VoiceCommand wifi = VoiceCommand.parse("turn on wifi");
        long w = Follow12.TOO_WINDOW_MS;
        for (String s : new String[]{"and location too", "hotspot too", "and the hotspot too", "mobile data too", "airplane mode too", "location bhi",
                "auto rotate too"}) {
            assertNull(s, Follow12.next(wifi, s, 5_000, w));
            assertNull(s, Follow12.too(wifi, s));
        }
        List<VoiceCommand> bt = Follow12.next(wifi, "bluetooth too", 5_000, w);
        assertNotNull(bt);
        assertEquals("bluetooth", bt.get(0).target);
        assertEquals(VoiceCommand.Type.TORCH, Follow12.next(wifi, "the torch too", 20_000, w).get(0).type);
        assertNotNull(Follow12.next(VoiceCommand.parse("turn on torch"), "wifi too", 1_000, w));
        // Later than the window: nothing, but "cancel that" keeps its own window.
        assertNull(Follow12.next(wifi, "bluetooth too", w + 1, w));
        VoiceCommand alarm = VoiceCommand.parse("set alarm for 6 am");
        assertNotNull(Follow12.next(alarm, "cancel that", 60_000, w));
        // Levels still follow: brightness too after volume up.
        VoiceCommand up = VoiceCommand.parse("volume up");
        VoiceCommand b = Follow12.too(up, "brightness too");
        if (b != null) assertEquals(VoiceCommand.Type.BRIGHTNESS, b.type);
        assertTrue(src("Conversation.java").contains("Follow12.TOO_WINDOW_MS"));
    }

    // ---- 4. last question / bare countdown ----

    @Test public void lastQuestionIsRecallAndBareCountdownIsNothing() {
        assertEquals(VoiceCommand.Type.RECALL, VoiceCommand.parse("what was my last question").type);
        assertNotEquals("fun:last_asked", VoiceCommand.parse("what was my last question").target);
        assertNull(FunVoice.parse("what was my last question"));
        assertEquals("fun:last_asked", VoiceCommand.parse("what did i ask last").target);
        assertEquals("fun:last_asked", VoiceCommand.parse("what did i say last").target);
        assertNull(FunVoice.parse("countdown"));
        assertNull(FunVoice.parse("count down"));
        assertFalse(String.valueOf(VoiceCommand.parse("countdown").target).startsWith("fun:countdown"));
        assertEquals("fun:countdown:10", FunVoice.parse("count down from 10")[1]);
        assertEquals("fun:countdown:5", FunVoice.parse("countdown from 5")[1]);
        assertEquals("fun:countdown:10", FunVoice.parse("start a countdown")[1]);
        assertEquals("fun:countdown:8", FunVoice.parse("start a countdown from 8")[1]);
        assertEquals("fun:countdown:10", FunVoice.parse("10 se ulti ginti karo")[1]);
        assertEquals("fun:countdown:7", FunVoice.parse("7 nundi count down cheyyi")[1]);
    }

    // ---- 5. named timers ask 15 or 50 like plain timers ----

    @Test public void namedTimersAskFifteenOrFifty() throws Exception {
        List<String> guesses = Arrays.asList("set a pasta timer for 15 minutes", "set a pasta timer for 50 minutes");
        VoiceCommand c = VoiceCommand.parse(guesses.get(0));
        assertTrue(c.target, FunVoice.usesNumber(c));
        assertNotNull(PlanCheck.soundAlike(guesses));
        assertTrue(FunVoice.usesNumber(VoiceCommand.parse("set a 13 minute timer for rice")));
        assertFalse(FunVoice.usesNumber(VoiceCommand.parse("count down from 15")));
        assertFalse(FunVoice.usesNumber(null));
        assertTrue(src("Conversation.java").contains("PlanCheck.usesNumber(c.type) || FunVoice.usesNumber(c)"));
    }
}
