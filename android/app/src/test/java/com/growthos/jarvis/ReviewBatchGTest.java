package com.growthos.jarvis;

import static org.junit.Assert.*;

import java.util.List;
import org.junit.Test;

/** Review of batch G (Dec 21): reminder answers, airplane mode in a list, a screen with nothing to see, "after that". */
public class ReviewBatchGTest {

    /** Another command said instead of a time sets no reminder, and its words never join the owner's ("buy milk call mom"). */
    @Test public void anotherCommandAfterWhenSetsNoReminder() {
        for (String heard : new String[]{"remind me to buy milk", "mujhe yaad dilana ki doodh lana hai"})
            for (String other : new String[]{"call mom at 5", "message rahul at 5 pm", "turn off wifi in 10 minutes", "open youtube at 5",
                    "play music in 10 minutes", "lock the phone in 5 minutes", "text mom tomorrow", "call mom in 10 minutes",
                    "remind me to buy bread", "set an alarm for 6", "no", "cancel", "open youtube", "never mind"})
                assertNull(heard + " / " + other, AskMissing.complete(AskMissing.Kind.REMINDER_WHEN, heard, other));
    }

    /** "10 minutes", "half an hour", "an hour": from now, with the owner's words exactly. */
    @Test public void aBareDurationIsFromNow() {
        assertReminder("remind me to buy milk", "10 minutes", "+600", "buy milk");
        assertReminder("remind me to buy milk", "an hour", "+3600", "buy milk");
        assertReminder("remind me to call mom about the bill", "half an hour", "+1800", "call mom about the bill");
        assertReminder("remind me to buy milk", "at 5 pm", "17:00", "buy milk");
        assertReminder("mujhe yaad dilana ki doodh lana hai", "shaam 6 baje", "18:00", "doodh lana hai");
    }

    private static void assertReminder(String heard, String answer, String when, String what) {
        String whole = AskMissing.complete(AskMissing.Kind.REMINDER_WHEN, heard, answer);
        assertNotNull(heard + " / " + answer, whole);
        VoiceCommand c = VoiceCommand.parse(whole);
        assertEquals(whole, VoiceCommand.Type.REMINDER, c.type);
        assertEquals(whole, when, c.target);
        assertEquals(whole, what, c.message);
    }

    /** A bare "airplane mode" takes only an on/off verb from before it, never "call", "play", "open" or "close". */
    @Test public void airplaneModeTakesOnlyASwitchVerb() {
        for (String s : new String[]{"call mom and airplane mode", "play music and airplane mode", "open youtube and airplane mode", "close youtube and airplane mode"})
            for (String part : MultiTask.parts(s)) {
                VoiceCommand c = VoiceCommand.parse(part);
                assertFalse(s + " -> " + part, c.target.contains("airplane") && c.type != VoiceCommand.Type.SETTINGS && c.type != VoiceCommand.Type.TOGGLE);
                assertFalse(s + " -> " + part, c.message.contains("airplane"));
            }
        List<String> on = MultiTask.parts("turn on wifi and airplane mode");
        assertEquals(2, on.size());
        VoiceCommand second = VoiceCommand.parse(on.get(1));
        assertEquals(VoiceCommand.Type.TOGGLE, second.type);
        assertEquals("on", second.message);
        assertEquals(VoiceCommand.Type.TOGGLE, VoiceCommand.parse(MultiTask.parts("switch off bluetooth and the airplane mode").get(1)).type);
    }

    /** No picture and no text: Jarvis says it can't see the screen instead of asking the AI to guess. */
    @Test public void aScreenWithNothingToSeeIsNotGuessed() {
        assertNotNull(ScreenJobs.nothingToSee(false, ""));
        assertNotNull(ScreenJobs.nothingToSee(false, "  "));
        assertNotNull(ScreenJobs.nothingToSee(false, null));
        assertNull(ScreenJobs.nothingToSee(false, "Inbox 3 unread"));
        assertNull(ScreenJobs.nothingToSee(true, ""));
    }

    /** "after that" inside a message's words stays in the message. */
    @Test public void afterThatInsideAMessageStaysInIt() {
        for (String s : new String[]{"tell mom I will call after that meeting", "tell mom i reached and after that i will sleep"}) {
            VoiceCommand c = VoiceCommand.parse(s);
            assertEquals(s, VoiceCommand.Type.SEND_MESSAGE, c.type);
            assertTrue(s, c.message.contains("after that"));
            assertTrue(s, VoiceCommand.stepTexts(s).isEmpty());
            assertTrue(s, MultiTask.parts(s).isEmpty());
        }
        assertEquals(2, VoiceCommand.stepTexts("turn on wifi and after that lock the phone").size());
    }
}
