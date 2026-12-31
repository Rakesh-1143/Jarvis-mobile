package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** "call X <when> <more>": the extra words stay after the name in the reminder, and names may be three words long. */
public class RoundTwelveWordingTest {
    private static void reminder(String heard, String message) {
        VoiceCommand c = VoiceCommand.parse(heard);
        assertEquals(heard, true, c.type == VoiceCommand.Type.REMINDER || c.type == VoiceCommand.Type.REMINDER_PLAN);
        assertEquals(heard + " (message)", message, c.message.trim());
    }

    @Test
    public void extraWordsFollowTheName() {
        assertEquals("remind me tomorrow to call ravi about the meeting", Phrasings.rewrite("call ravi tomorrow about the meeting"));
        assertEquals("remind me tonight to call amma urgently", Phrasings.rewrite("call amma tonight urgently"));
        reminder("call ravi tomorrow about the meeting", "call ravi about the meeting");
        reminder("call amma tonight urgently", "call amma urgently");
        reminder("call ravi at 5 pm about the project", "call ravi about the project");
        reminder("call amma tomorrow at 7 am urgently", "call amma urgently");
        reminder("call ravi tomorrow at 9 sharp", "call ravi");
        reminder("call amma tonight", "call amma");
    }

    @Test
    public void threeWordNamesGetAReminder() {
        assertEquals("remind me at 5 pm to call ravi kumar reddy", Phrasings.rewrite("call ravi kumar reddy at 5 pm"));
        reminder("call ravi kumar reddy at 5 pm", "call ravi kumar reddy");
        reminder("ring ravi kumar reddy tomorrow morning", "call ravi kumar reddy");
        reminder("call ravi kumar tomorrow", "call ravi kumar");
    }

    @Test
    public void notNamesStayAsTheyWere() {
        assertEquals(VoiceCommand.Type.CALL, VoiceCommand.parse("call ravi kumar reddy").type);
        assertEquals("call 9848012345", VoiceCommand.parse("call 9848012345 at 5").message); // a reminder then, with the whole number
        assertEquals("call mom and dad at 5", Phrasings.rewrite("call mom and dad at 5"));
        assertEquals("call ravi kumar reddy garu at 5", Phrasings.rewrite("call ravi kumar reddy garu at 5"));
        assertEquals("phone silent mode on at 10", Phrasings.rewrite("phone silent mode on at 10"));
    }
}
