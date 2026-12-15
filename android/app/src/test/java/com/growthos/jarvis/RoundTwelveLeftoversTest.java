package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** Round 12 leftovers: calls with a part of the day, "call me at 5 pm", Hindi call-later and message-later, Telugu 25. */
public class RoundTwelveLeftoversTest {
    private static void is(String said, VoiceCommand.Type type, String target, String message) {
        VoiceCommand c = VoiceCommand.parse(said);
        assertEquals(said, type, c.type);
        if (target != null) assertEquals(said, target, c.target);
        if (message != null) assertEquals(said, message, c.message.trim());
    }

    @Test public void callWithAPartOfTheDayIsAReminder() {
        is("call ravi in the morning", VoiceCommand.Type.REMINDER, "09:00", "call ravi");
        is("call ravi today", VoiceCommand.Type.REMINDER, "18:00", "call ravi");
        is("call ravi tonight", VoiceCommand.Type.REMINDER, "20:00", "call ravi");
        is("call ravi this evening", VoiceCommand.Type.REMINDER, "18:00", "call ravi");
        is("call ravi at night", VoiceCommand.Type.REMINDER, "20:00", "call ravi");
        is("call ravi kumar today", VoiceCommand.Type.REMINDER, "18:00", "call ravi kumar");
        is("call ravi", VoiceCommand.Type.CALL, "ravi", null);
        assertEquals("remind me this evening to call ravi", Phrasings.rewrite("call ravi today"));
        assertEquals("remind me in the morning to call amma", Phrasings.rewrite("call amma in the morning"));
    }

    @Test public void callMeWithATimeIsAnAlarm() {
        is("ring me at 6 am", VoiceCommand.Type.ALARM, "06:00", null);
        is("wake me at 6", VoiceCommand.Type.ALARM, "06:00", null);
        is("call me at 5 pm", VoiceCommand.Type.ALARM, "17:00", null);
        is("call me tomorrow at 7 am", VoiceCommand.Type.ALARM, "07:00", null);
        is("call me in 10 minutes", VoiceCommand.Type.TIMER, "600", null);
        is("call me ravi", VoiceCommand.Type.SET_NAME, "ravi", null);
        assertEquals("wake me up at 5 pm", HeardGaps.fix("call me at 5 pm"));
        assertEquals("call me boss", HeardGaps.fix("call me boss"));
    }

    @Test public void hindiCallLaterIsAReminder() {
        is("ravi ko 5 baje call karo", VoiceCommand.Type.REMINDER, "05:00", "call ravi");
        is("kal subah ravi ko call karna", VoiceCommand.Type.REMINDER_PLAN, "tomorrow 08:00", "call ravi");
        is("kal subah 9 baje ravi ko call karna", VoiceCommand.Type.REMINDER_PLAN, "tomorrow 09:00", "call ravi");
        is("ravi ko shaam 6 baje phone karna", VoiceCommand.Type.REMINDER, "18:00", "call ravi");
        is("kal ravi ko call karna", VoiceCommand.Type.REMINDER_PLAN, "tomorrow 09:00", "call ravi");
        is("ravi ko call karo", VoiceCommand.Type.CALL, "ravi", null);
        assertEquals("remind me at 5 to call ravi", HeardGaps.fix("ravi ko 5 baje call karna hai"));
        assertEquals("remind me tomorrow at 5 to call ravi", HeardGaps.fix("kal ravi ko 5 baje call karna hai"));
        assertEquals("ravi ko kitne baje call karna hai", HeardGaps.fix("ravi ko kitne baje call karna hai"));
    }

    @Test public void hindiMessageLaterIsScheduledAndAskedFirst() {
        is("ek ghanta baad ravi ko message karo ki main aa raha hoon", VoiceCommand.Type.SEND_LATER, "ravi", "main aa raha hoon");
        assertEquals("in 3600", VoiceCommand.parse("ek ghanta baad ravi ko message karo ki main aa raha hoon").when);
        assertEquals("in 600", VoiceCommand.parse("10 minute baad ravi ko message bhejo ki main aa raha hoon").when);
        assertEquals("in 1800", VoiceCommand.parse("aadha ghanta baad amma ko message karo ki khana kha liya").when);
        is("ravi ko message karo ki main aa raha hoon", VoiceCommand.Type.SEND_MESSAGE, "ravi", "main aa raha hoon");
    }

    @Test public void teluguTensAndUnitsAreOneNumber() {
        assertEquals("25", HeardGaps.fix("iravai aidu"));
        assertEquals("timer 32 nimishalu", HeardGaps.fix("timer muppai rendu nimishalu"));
        is("timer iravai aidu nimishalu", VoiceCommand.Type.TIMER, "1500", null);
    }
}
