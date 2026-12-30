package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import java.util.List;
import org.junit.Test;

public class HearingScoreTest {
    @Test public void everyDefaultLineIsACommandJarvisKnows() {
        assertEquals(15, HearingScore.DEFAULTS.size());
        for (String l : HearingScore.DEFAULTS) {
            VoiceCommand c = HearingScore.understand(l);
            assertNotEquals(l, VoiceCommand.Type.UNKNOWN, c.type);
            assertTrue(l + " passes against itself", HearingScore.score(l, l).pass);
        }
    }

    @Test public void defaultsNeverSendPostOrPay() {
        for (String l : HearingScore.DEFAULTS) {
            VoiceCommand.Type t = HearingScore.understand(l).type;
            assertFalse(l, t == VoiceCommand.Type.SEND_MESSAGE || t == VoiceCommand.Type.SMS || t == VoiceCommand.Type.EMAIL || t == VoiceCommand.Type.MONEY
                    || t == VoiceCommand.Type.SEND_LATER || t == VoiceCommand.Type.REPLY || t == VoiceCommand.Type.SHARE_LINK);
        }
    }

    @Test public void heardWordsThatMeanTheSamePass() {
        assertTrue(HearingScore.score("hey Jarvis what is the time", "Hey Jarvis, what's the time?").pass);
        assertTrue(HearingScore.score("hey Jarvis open YouTube", "hey jarvis open youtube").pass);
        assertTrue(HearingScore.score("hey Jarvis open YouTube", "open YouTube").pass); // the engine dropped the name
        assertTrue(HearingScore.score("hey Jarvis turn on the torch", "hey jervis turn on the torch").pass);
        assertTrue(HearingScore.score("hey Jarvis set an alarm for 6 am", "hey Jarvis set an alarm for 6 a.m.").pass);
        assertTrue(HearingScore.score("hey Jarvis call amma", "Hey Jarvis call Amma").pass);
    }

    @Test public void wrongTargetOrTypeFails() {
        HearingScore.Verdict v = HearingScore.score("hey Jarvis open YouTube", "hey Jarvis open WhatsApp");
        assertFalse(v.pass);
        assertTrue(v.why, v.why.startsWith("wanted open_app"));
        assertFalse(HearingScore.score("hey Jarvis turn on the torch", "hey Jarvis turn off the torch").pass);
        assertFalse(HearingScore.score("hey Jarvis set an alarm for 6 am", "hey Jarvis set an alarm for 7 am").pass);
        assertFalse(HearingScore.score("hey Jarvis volume up", "hey Jarvis").pass); // only the wake phrase
        assertFalse(HearingScore.score("hey Jarvis call amma", "hey Jarvis call papa").pass);
    }

    @Test public void nothingHeardFails() {
        HearingScore.Verdict v = HearingScore.score("hey Jarvis volume up", "");
        assertFalse(v.pass);
        assertEquals("nothing heard", v.why);
        assertFalse(HearingScore.score("hey Jarvis volume up", null).pass);
    }

    @Test public void ownLinesJarvisCantReadNeedTheSameWords() {
        String own = "hey Jarvis blorp the flibbet";
        if (HearingScore.understand(own).type != VoiceCommand.Type.UNKNOWN) return; // the parser learned it: nothing to check here
        assertTrue(HearingScore.score(own, "Hey Jarvis, blorp the flibbet!").pass);
        assertFalse(HearingScore.score(own, "hey jarvis blob the fillet").pass);
    }

    @Test public void editedListIsCleanedAndCapped() {
        List<String> l = HearingScore.lines("  hey Jarvis   volume up \n\n\r\nhey Jarvis go home\n");
        assertEquals(2, l.size());
        assertEquals("hey Jarvis volume up", l.get(0));
        assertEquals(HearingScore.DEFAULTS, HearingScore.lines("  \n "));
        assertEquals(HearingScore.DEFAULTS, HearingScore.lines(null));
        StringBuilder many = new StringBuilder();
        for (int i = 0; i < 50; i++) many.append("line ").append(i).append('\n');
        assertEquals(HearingScore.MAX_LINES, HearingScore.lines(many.toString()).size());
        String longLine = new String(new char[300]).replace('\0', 'a');
        assertEquals(HearingScore.MAX_CHARS, HearingScore.lines(longLine).get(0).length());
    }

    @Test public void summaryLogLineAndFileNames() {
        assertEquals("12 of 15 understood", HearingScore.summary(12, 15));
        assertEquals("JARVIS_HEARING passed=12 total=15 mode=recorded engine=speaker", HearingScore.logLine(12, 15, "recorded", " engine=speaker"));
        assertEquals("JARVIS_HEARING passed=0 total=0 mode=none", HearingScore.logLine(0, 0, "none", null));
        assertEquals("rec_01.wav", HearingScore.fileName(0));
        assertEquals("rec_15.wav", HearingScore.fileName(14));
    }
}
