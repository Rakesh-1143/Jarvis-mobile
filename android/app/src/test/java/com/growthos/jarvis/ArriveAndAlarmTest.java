package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class ArriveAndAlarmTest {
    @Test public void anActionOnArrivalOffersADailyTime() {
        assertEquals("do:turn on wifi", PlaceReminder.parse("when i reach home turn on wifi")[2]);
        assertEquals("Boss, I can't tell when you get somewhere, because I don't use your location. Say a time instead, like: every day at 7 PM turn on wifi.",
                PlaceReminder.words("do:turn on wifi"));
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
        assertEquals("Boss, I can't repeat a reminder every month yet, only every day or every week. I can set the next one: say, remind me on the 1st to pay.",
                MonthlyReminder.words("0|pay"));
    }
}
