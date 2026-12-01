package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.util.Calendar;
import org.junit.Test;

public class QuietTest {
    private static String said(String text) {
        VoiceCommand c = VoiceCommand.parse(text);
        return c.type + " [" + c.target + "] [" + c.message + "]";
    }
    private static long at(int hour, int minute) {
        Calendar c = Calendar.getInstance(); c.clear(); c.set(2026, Calendar.DECEMBER, 1, hour, minute, 0); return c.getTimeInMillis();
    }

    @Test public void understandsQuietTime() {
        assertEquals("QUIET_FOR [silent] [+120]", said("silent for 2 hours"));
        assertEquals("QUIET_FOR [silent] [+120]", said("put my phone on silent for two hours"));
        assertEquals("QUIET_FOR [dnd] [18:00]", said("don't disturb me until 6 pm"));
        assertEquals("QUIET_FOR [dnd] [+60]", said("turn on do not disturb for an hour"));
        assertEquals("QUIET_FOR [dnd] [+30]", said("dnd for half an hour"));
        assertEquals("QUIET_FOR [vibrate] [17:30]", said("vibrate till 5:30 pm"));
        assertEquals("QUIET_FOR [dnd] [+90]", said("meeting mode for 90 minutes"));
        assertEquals("QUIET_FOR [dnd] [+60]", said("i'm in a meeting for 1 hour"));
        assertEquals("QUIET_FOR [silent] [+45]", said("mute my phone for 45 minutes"));
        // Without an end time: the old commands
        assertEquals("DND [on] []", said("turn on do not disturb"));
        assertEquals("RINGER [silent] []", said("put my phone on silent"));
        assertNull(Quiet.parse("silent for a while"));
        assertNull(Quiet.parse("dnd for 30 hours")); // more than a day
    }

    @Test public void endTimes() {
        assertEquals(at(16, 15), Quiet.endAt("+120", at(14, 15)));
        assertEquals(at(18, 0), Quiet.endAt("18:00", at(14, 15)));
        Calendar c = Calendar.getInstance(); c.setTimeInMillis(Quiet.endAt("07:00", at(23, 0)));
        assertEquals(2, c.get(Calendar.DAY_OF_MONTH)); // tomorrow morning
        assertEquals("for 2 hours, until 4:15 PM", Quiet.describe("+120", at(16, 15)));
        assertEquals("for 1 hour 30 minutes, until 3:45 PM", Quiet.describe("+90", at(15, 45)));
        assertEquals("for 1 hour, until 3:15 PM", Quiet.describe("+60", at(15, 15)));
        assertEquals("for 45 minutes, until 3:00 PM", Quiet.describe("+45", at(15, 0)));
        assertEquals("until 6:00 PM", Quiet.describe("18:00", at(18, 0)));
        assertEquals("Do Not Disturb is on", Quiet.modeWords("dnd"));
    }

    @Test public void brainMappingIsChecked() {
        assertEquals("+60", VoiceCommand.fromBrain("QUIET_FOR", "silent", "+60").message);
        assertNull(VoiceCommand.fromBrain("QUIET_FOR", "loud", "+60"));
        assertNull(VoiceCommand.fromBrain("QUIET_FOR", "dnd", "forever"));
    }
}
