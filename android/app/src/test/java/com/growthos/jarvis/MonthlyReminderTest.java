package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class MonthlyReminderTest {
    @Test public void monthlyIsSaidPlainlyNotSetWrong() {
        VoiceCommand v = VoiceCommand.parse("remind me on the 1st of every month to pay rent");
        assertEquals("moto14:monthly", v.target);
        assertEquals("1|pay rent", v.message);
        assertEquals("Boss, I can't repeat a reminder every month yet, only every day or every week. I can set the next one: say, remind me on the 1st to pay rent.",
                MonthlyReminder.words("1|pay rent"));
        assertEquals("Boss, I can't repeat a reminder every month yet, only every day or every week. I can set the next one: say, remind me on the 22nd to pay the emi.",
                MonthlyReminder.words("22|pay the emi"));
        assertNull(MonthlyReminder.parse("remind me on the 15th to pay rent"));
        assertEquals("CALENDAR", VoiceCommand.parse("do i have anything tomorrow").type.name());
        assertEquals(VoiceCommand.Type.REMINDER_PLAN, VoiceCommand.parse("remind me every day at 8 to take medicine").type);
    }
}
