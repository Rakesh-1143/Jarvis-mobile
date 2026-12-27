package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** What Google's real-time voice is told about a job that the phone did in live mode. */
public class LiveTalkTest {
    private static String told(VoiceCommand.Type step, String said) { return LiveTalk.told(step, said, "Live mode on, Boss. Just talk to me."); }

    @Test public void theTalkGoesOnFromWhatThePhoneSaid() {
        assertEquals("The phone told the owner: The torch is on, Boss.", told(VoiceCommand.Type.TORCH, "The torch is on, Boss."));
        assertEquals("The phone told the owner: It is 28 degrees in Hyderabad, Boss.", told(VoiceCommand.Type.WEATHER, "It is 28 degrees in Hyderabad, Boss."));
        assertEquals("an online answer", "The phone told the owner: India won by six runs.", told(VoiceCommand.Type.UNKNOWN, "India won by six runs."));
        assertEquals("done without a word", "Done.", told(VoiceCommand.Type.SCROLL, "Live mode on, Boss. Just talk to me."));
        assertEquals("Done.", told(null, ""));
    }

    @Test public void whatThePhoneReadsOutStaysOnThePhone() {
        String secret = "Ravi says: the doctor called, come home soon.";
        for (VoiceCommand.Type t : new VoiceCommand.Type[]{VoiceCommand.Type.READ_NOTIFICATIONS, VoiceCommand.Type.MESSAGES_FROM, VoiceCommand.Type.READ_NOTES, VoiceCommand.Type.CALENDAR, VoiceCommand.Type.EMAIL,
                VoiceCommand.Type.READ_SCREEN, VoiceCommand.Type.SCREEN_LOOK, VoiceCommand.Type.SCREEN_TASK, VoiceCommand.Type.EXPENSE_TOTAL, VoiceCommand.Type.REPEAT, null}) {
            assertFalse(t + "", told(t, secret).contains("doctor"));
            assertTrue(t + "", told(t, secret).startsWith("The phone answered the owner itself."));
        }
        assertFalse("nor a long number", told(VoiceCommand.Type.CALL, "Calling 9848022338, Boss.").contains("9848022338"));
    }

    @Test public void aLongAnswerIsCut() {
        String told = told(VoiceCommand.Type.NEWS, "India won the match today. ".repeat(40));
        assertTrue(told, told.length() < 350 && told.endsWith("…"));
    }
}
