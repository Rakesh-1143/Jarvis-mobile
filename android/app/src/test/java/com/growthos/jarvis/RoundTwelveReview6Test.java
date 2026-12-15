package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** Round 12 review: reminders without a task, "call me boss please", alarms vs calls, and travel-time questions that are no trip. */
public class RoundTwelveReview6Test {

    private static String said(String s) {
        VoiceCommand c = VoiceCommand.parse(s);
        return c.type + " [" + c.target + "] [" + (c.message == null ? "" : c.message) + "]";
    }

    @Test public void reminderWithoutAmPmOrTaskPicksTheNextHourLikeOneWithATask() {
        assertEquals("REMINDER [05:00] [reminder]", said("remind me at 5"));
        assertEquals(VoiceCommand.parse("remind me at 5 to call mom").when, VoiceCommand.parse("remind me at 5").when);
        assertEquals("REMINDER [17:00] [call mom]", said("remind me at 5 pm to call mom"));
        assertEquals("REMINDER_PLAN [dow:5 15:00] [reminder]", said("remind me on friday at 3 pm"));
    }

    @Test public void todayIsNeverTheTask() {
        assertEquals("REMINDER [17:00] [reminder]", said("remind me at 5 pm today"));
        assertEquals("REMINDER [05:00] [reminder]", said("remind me today at 5"));
    }

    @Test public void callMeBossKeepsTheNameWithAPoliteEnding() {
        assertEquals("SET_NAME [boss] []", said("call me boss"));
        assertEquals("SET_NAME [boss] []", said("call me boss please"));
        assertEquals("SET_NAME [boss] []", said("call me boss now"));
        assertEquals("TOGGLE [wifi] [on]", said("turn on wifi boss"));
        assertEquals("TIME", VoiceCommand.parse("what time is it boss").type.name());
        assertEquals("OPEN_APP [youtube] []", said("open youtube please boss"));
        assertEquals("CALL [mom] []", said("call mom boss"));
    }

    @Test public void ringingAnAlarmIsNeverACall() {
        assertEquals("ALARM", VoiceCommand.parse("ring the alarm at 6 am").type.name());
        assertEquals("REMINDER [06:00] [call ravi]", said("ring ravi at 6 am"));
        assertEquals("RINGER [silent] []", said("phone silent"));
        assertEquals("SEND_MESSAGE [ravi] [main late hoon]", said("baad mein ravi ko message karo ki main late hoon"));
    }

    @Test public void namesWithATimeBecomeReminders() {
        assertEquals("CALL [mom and dad at 5] []", said("call mom and dad at 5"));
        assertEquals("REMINDER [17:00] [call ravi on whatsapp]", said("call ravi on whatsapp at 5 pm"));
        assertEquals("REMINDER [05:00] [call the plumber]", said("call the plumber at 5"));
    }

    @Test public void travelTimeOnlyForAPlace() {
        assertEquals("MAP_SEARCH [dir:home] []", said("how long will it take to get home"));
        assertEquals("MAP_SEARCH [dir:home] []", said("how long does it take to go home"));
        assertEquals("MAP_SEARCH [dir:home] []", said("how long to get back home"));
        assertEquals("MAP_SEARCH [dir:the airport] []", said("how long to get to the airport"));
        for (String s : new String[]{"how long does it take to get pregnant", "how long would it take to get a passport",
                "how long will it take to get ready", "how long will it take to get there", "how long to go"}) {
            assertEquals(s, "UNKNOWN", VoiceCommand.parse(s).type.name());
        }
    }
}
