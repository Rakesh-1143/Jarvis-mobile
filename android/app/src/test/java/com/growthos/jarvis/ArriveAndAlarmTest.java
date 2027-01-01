package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class ArriveAndAlarmTest {
    @Test public void anActionOnArrivalOffersAReminder() {
        assertEquals("do|in|once|home|turn on wifi", PlaceReminder.parse("when i reach home turn on wifi")[2]);
        assertEquals("Boss, when you reach home I can remind you, but I can't do things by myself there yet. Say: remind me to turn on wifi when I reach home.",
                PlaceReminder.words("home", "turn on wifi"));
        assertEquals(VoiceCommand.Type.ROUTINE_SAVE, VoiceCommand.parse("when i say good night turn on do not disturb").type);
    }

    @Test public void teluguAlarmWithTheDayAfterTheWord() {
        VoiceCommand v = VoiceCommand.parse("alarm pettu repu udayam 6 ki");
        assertEquals(VoiceCommand.Type.ALARM, v.type);
        assertEquals("06:00", v.target);
    }

    @Test public void aHugeNumberRangeIsNotAGame() {
        assertNull(FunVoice.parse("pick a number between 1 and 99999999999999999999"));
    }

    @Test public void aTimerHasToFitTheClock() {
        assertEquals(VoiceCommand.Type.UNKNOWN, VoiceCommand.parse("set a timer for 0 minutes").type);
        assertEquals(VoiceCommand.Type.UNKNOWN, VoiceCommand.parse("set a timer for 100 hours").type);
        assertEquals("300", VoiceCommand.parse("set a timer for 5 minutes").target);
    }
}
