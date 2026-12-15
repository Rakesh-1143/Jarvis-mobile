package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.List;
import org.junit.Test;

/** Bugs found reviewing round 12 (wake phrase, Hindi chains, follow-ups, named timers, "what did I ask last"). */
public class RoundTwelveReviewTest {

    // ---- Hindi "phir / fir / aur" inside a song name is not a second job ----

    @Test public void songNamesWithPhirOrAurStayOneJob() {
        for (String s : new String[]{"play phir se ud chala", "play fir se", "play aur ek gaana", "start and stop the stopwatch"})
            assertTrue(s + " -> " + MultiTask.parts(s), MultiTask.parts(s).isEmpty());
    }

    @Test public void realHindiChainsStillSplit() {
        assertEquals(2, MultiTask.parts("torch on aur volume full karo").size());
        assertEquals(2, MultiTask.parts("call rahul phir open whatsapp").size());
        assertEquals(2, MultiTask.parts("wifi aur bluetooth on karo").size());
        assertEquals(2, MultiTask.parts("play lag ja gale aur torch on karo").size());
    }

    // ---- "service" is an everyday word, not always a misheard "Jarvis" ----

    @Test public void serviceInOrdinarySpeechIsNotTheName() {
        assertNull(WakePhrase.afterSoftWake("okay service center number batao"));
        assertNull(WakePhrase.afterSoftWake("ok service is down"));
        assertFalse(WakePhrase.soundsLike("ok service is down"));
        assertFalse(WakePhrase.soundsLike("hello service team please check"));
        assertEquals("hey service provider is bad", WakePhrase.misheardNameAtStart("hey service provider is bad"));
        assertEquals("okay service center ka number do", WakePhrase.misheardNameAtStart("okay service center ka number do"));
    }

    @Test public void serviceAsMisheardNameStillWorks() {
        assertEquals("hey jarvis stop", WakePhrase.misheardNameAtStart("ok service stop"));
        assertEquals("open camera", WakePhrase.afterSoftWake("hey service, open camera"));
        assertEquals("open camera", WakePhrase.afterSoftWake("hey service open camera"));
        assertEquals("", WakePhrase.afterSoftWake("hello service"));
        assertEquals("open camera", WakePhrase.afterSoftWake("hey travis open camera"));
    }

    // ---- named timers: "the", "new", "another" are no names ----

    @Test public void plainTimersAreNotNamedTheOrNew() {
        VoiceCommand c = VoiceCommand.parse("set the timer for 10 minutes");
        assertEquals(VoiceCommand.Type.TIMER, c.type);
        assertEquals("600", c.target);
        c = VoiceCommand.parse("start the timer for 5 minutes");
        assertEquals(VoiceCommand.Type.TIMER, c.type);
        assertEquals("300", c.target);
        for (String s : new String[]{"set a new timer for 5 minutes", "set another timer for 5 minutes", "set a quick timer for 5 minutes",
                "set my timer for 5 minutes", "set a timer for 5 minutes for the", "set a timer for 5 minutes for us", "set a timer for 5 minutes for later"}) {
            String[] r = FunVoice.parse(s);
            assertNotNull(s, r);
            assertEquals(s, "TIMER", r[0]);
            assertEquals(s, "300", r[1]);
            assertEquals(VoiceCommand.Type.TIMER, VoiceCommand.parse(s).type);
        }
    }

    @Test public void realTimerNamesStillWork() {
        assertEquals("fun:timer:600", FunVoice.parse("set a timer for 10 minutes for the oven")[1]);
        assertEquals("oven", FunVoice.parse("set a timer for 10 minutes for the oven")[2]);
        assertEquals("pasta", FunVoice.parse("set a pasta timer for 8 minutes")[2]);
        assertEquals("egg", FunVoice.parse("set an egg timer for 5 minutes")[2]);
        assertNull(FunVoice.parse("set a timer for 5 minutes for me"));
    }

    // ---- "cancel that" long after the alarm was set ----

    @Test public void cancelThatOnlyRightAfterTheAction() {
        VoiceCommand alarm = VoiceCommand.parse("set alarm for 6 am");
        List<VoiceCommand> now = Follow12.next(alarm, "cancel that", 20_000);
        assertNotNull(now);
        assertEquals(VoiceCommand.Type.ALARM_CONTROL, now.get(0).type);
        assertNull(Follow12.next(alarm, "cancel that", 10 * 60_000L));
        VoiceCommand reminder = VoiceCommand.parse("remind me to buy milk at 5 pm");
        assertNull(Follow12.next(reminder, "cancel that", Follow12.CANCEL_WINDOW_MS + 1));
        // "bluetooth too" is harmless and still works later
        assertNotNull(Follow12.next(VoiceCommand.parse("turn on wifi"), "and the bluetooth too", 10 * 60_000L));
    }

    // ---- "what did I ask last" ----

    @Test public void lastAskedSkipsTheTvAndOtherVoices() {
        String log = "10:40 \"they told him to call mom\" -> ignored in conversation mode (not a command)\n"
                + "10:39 \"somebody else\" -> ignored: not the owner's voice (match 0.20, needs 0.50)\n"
                + "10:32 \"open camera\" -> opened Camera";
        assertEquals("Boss, at 10:32 you said: open camera.", FunVoice.lastAsked(log));
    }

    @Test public void lastAskedNeverReadsOutASecret() {
        String log = "10:40 \"remember my atm pin is 4321\" -> refused to store a secret\n10:32 \"open camera\" -> opened Camera";
        String said = FunVoice.lastAsked(log);
        assertFalse(said, said.contains("4321"));
        assertTrue(said, said.contains("10:40"));
        said = FunVoice.lastAsked("10:41 \"type my password hunter2\" -> typed\n");
        assertFalse(said, said.contains("hunter2"));
    }
}
