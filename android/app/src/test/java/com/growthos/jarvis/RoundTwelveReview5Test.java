package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;

import org.junit.Test;

/**
 * Round 12 fifth review: "call me back" / "call me a cab" / "call me later" never rename the user, "call ravi today
 * itself" is a reminder, Hindi "ravi ko abhi call karo" calls now, the when said after "call karo" or with "shaam ko"
 * still makes a reminder, and message text keeps its own words.
 */
public class RoundTwelveReview5Test {
    private static VoiceCommand is(String said, VoiceCommand.Type type, String target, String message) {
        VoiceCommand c = VoiceCommand.parse(said);
        assertEquals(said, type, c.type);
        if (target != null) assertEquals(said, target, c.target);
        if (message != null) assertEquals(said, message, c.message.trim());
        return c;
    }

    private static void notName(String said) {
        assertNotEquals(said, VoiceCommand.Type.SET_NAME, VoiceCommand.parse(said).type);
        assertNotEquals(said, VoiceCommand.Type.CALL, VoiceCommand.parse(said).type);
    }

    @Test public void callMeWithATimeIsAnAlarmEvenWithBack() {
        is("call me at 5 pm", VoiceCommand.Type.ALARM, "17:00", null);
        is("call me back at 5 pm", VoiceCommand.Type.ALARM, "17:00", null);
        is("ring me back in 10 minutes", VoiceCommand.Type.TIMER, "600", null);
        is("call me at 5 30 pm", VoiceCommand.Type.ALARM, "17:30", null);
    }

    @Test public void callMeThatIsNotANameNeverRenamesTheUser() {
        for (String s : new String[]{"call me back", "ring me back", "call me back later", "call me a cab", "call me a taxi",
                "call me later", "call me at 9876543210", "call me on 9876543210", "call me when you are free", "call me tomorrow", "ring me"}) {
            notName(s);
        }
        assertEquals("book a cab", HeardGaps.fix("call me a cab"));
        is("call me an uber", VoiceCommand.Type.RIDE, "uber", null);
        is("call me ravi", VoiceCommand.Type.SET_NAME, "ravi", null);
        is("call me ravi from now on", VoiceCommand.Type.SET_NAME, "ravi", null);
        is("call me sir", VoiceCommand.Type.SET_NAME, "sir", null);
    }

    @Test public void callTodayItselfIsAReminderWithOnlyTheName() {
        is("call ravi today itself", VoiceCommand.Type.REMINDER, "18:00", "call ravi");
        is("call ravi today only", VoiceCommand.Type.REMINDER, "18:00", "call ravi");
        is("call ravi today please", VoiceCommand.Type.REMINDER, "18:00", "call ravi");
        is("call ravi", VoiceCommand.Type.CALL, "ravi", null);
    }

    @Test public void hindiCallNowStaysACall() {
        is("ravi ko abhi call karo", VoiceCommand.Type.CALL, "ravi", null);
        is("ravi ko turant call karo", VoiceCommand.Type.CALL, "ravi", null);
        is("ravi ko jaldi phone karo", VoiceCommand.Type.CALL, "ravi", null);
        is("hey jarvis ravi ko abhi call karo", VoiceCommand.Type.CALL, "ravi", null);
        is("ravi ko call karo", VoiceCommand.Type.CALL, "ravi", null);
        // Inside a message, "abhi" stays.
        assertEquals("ravi ko bolo ki amma ko abhi call karo", HeardGaps.fix("ravi ko bolo ki amma ko abhi call karo"));
    }

    @Test public void hindiWhenSaidLastOrWithKoIsAReminder() {
        is("ravi ko call karo 5 baje", VoiceCommand.Type.REMINDER, "05:00", "call ravi");
        is("ravi ko call karna kal shaam 6 baje", VoiceCommand.Type.REMINDER_PLAN, "tomorrow 18:00", "call ravi");
        is("ravi ko call karo kal subah", VoiceCommand.Type.REMINDER_PLAN, "tomorrow 08:00", "call ravi");
        is("ravi ko shaam ko call karna", VoiceCommand.Type.REMINDER, "18:00", "call ravi");
        is("ravi ko kal shaam ko call karna", VoiceCommand.Type.REMINDER_PLAN, "tomorrow 18:00", "call ravi");
        is("ravi ko raat ko call karo", VoiceCommand.Type.REMINDER, "20:00", "call ravi");
        // A bare number after the call is not a time.
        assertEquals("ravi ko call karo 5", HeardGaps.fix("ravi ko call karo 5"));
    }

    @Test public void hindiMessageLaterKeepsItsWords() {
        VoiceCommand c = is("ek ghanta baad ravi ko message karo ki main aa raha hoon", VoiceCommand.Type.SEND_LATER, "ravi", "main aa raha hoon");
        assertEquals("in 3600", c.when);
        is("baad mein ravi ko message karo ki main late hoon", VoiceCommand.Type.SEND_MESSAGE, null, "main late hoon");
    }

    @Test public void teluguTensOnlyJoinTensAndUnits() {
        assertEquals("iravai nimishalu", HeardGaps.fix("iravai nimishalu"));
        assertEquals("iravai", HeardGaps.fix("iravai"));
        is("iravai aidu nimishalu timer pettu", VoiceCommand.Type.TIMER, "1500", null);
        is("iravai nimishalu timer pettu", VoiceCommand.Type.TIMER, "1200", null);
    }
}
