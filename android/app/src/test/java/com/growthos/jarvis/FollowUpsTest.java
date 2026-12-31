package com.growthos.jarvis;

import static org.junit.Assert.*;
import java.util.List;
import org.junit.Test;

/** "make it 7" and friends: changing what Jarvis just did, on the phone. */
public class FollowUpsTest {
    private static final VoiceCommand ALARM_6AM = new VoiceCommand(VoiceCommand.Type.ALARM, "06:00");
    private static final VoiceCommand ALARM_6PM = new VoiceCommand(VoiceCommand.Type.ALARM, "18:00");

    private static String plan(List<VoiceCommand> steps) {
        if (steps == null) return null;
        StringBuilder b = new StringBuilder();
        for (VoiceCommand c : steps) b.append(b.length() == 0 ? "" : ", ").append(c.type).append(' ').append(c.target).append(c.message.isEmpty() ? "" : " " + c.message);
        return b.toString();
    }

    @Test public void movesAnAlarmKeepingTheHalfOfTheDay() {
        assertEquals("ALARM_CONTROL cancel:06:00, ALARM 07:00", plan(FollowUps.adjust(ALARM_6AM, "make it 7")));
        assertEquals("ALARM_CONTROL cancel:18:00, ALARM 19:00", plan(FollowUps.adjust(ALARM_6PM, "make it 7")));
        assertEquals("ALARM_CONTROL cancel:06:00, ALARM 07:30", plan(FollowUps.adjust(ALARM_6AM, "change it to 7:30")));
        assertEquals("ALARM_CONTROL cancel:06:00, ALARM 19:00", plan(FollowUps.adjust(ALARM_6AM, "make it 7 pm")));
        assertEquals("ALARM_CONTROL cancel:06:00, ALARM 06:30", plan(FollowUps.adjust(ALARM_6AM, "no, 6:30")));
        assertEquals("ALARM_CONTROL cancel:06:00, ALARM 07:00", plan(FollowUps.adjust(ALARM_6AM, "actually seven")));
        assertEquals("ALARM_CONTROL cancel:06:00, ALARM 07:00", plan(FollowUps.adjust(ALARM_6AM, "I meant 7")));
        assertEquals("ALARM_CONTROL cancel:06:00, ALARM 07:00", plan(FollowUps.adjust(ALARM_6AM, "7 baje kar do")));
        assertEquals("ALARM_CONTROL cancel:06:00, ALARM 07:00", plan(FollowUps.adjust(ALARM_6AM, "7 ki marchu")));
        assertEquals("ALARM_CONTROL cancel:18:00, ALARM 07:00", plan(FollowUps.adjust(ALARM_6PM, "make it subah 7")));
    }

    @Test public void unclearOrSameIsLeftToTheAi() {
        assertNull("12 alone: noon or midnight?", FollowUps.adjust(ALARM_6AM, "make it 12"));
        assertNull("nothing changes", FollowUps.adjust(ALARM_6AM, "make it 6"));
        assertNull("not a follow-up", FollowUps.adjust(ALARM_6AM, "turn on the torch"));
        assertNull("not a follow-up", FollowUps.adjust(ALARM_6AM, "call 7 people"));
        assertNull("nothing done before", FollowUps.adjust(null, "make it 7"));
        assertNull("a torch has no number", FollowUps.adjust(new VoiceCommand(VoiceCommand.Type.TORCH, "on"), "make it 7"));
        assertNull("timers can't be changed once started", FollowUps.adjust(new VoiceCommand(VoiceCommand.Type.TIMER, "300"), "make it 10 minutes"));
    }

    @Test public void aTimerCanOnlyBeAddedNotMoved() {
        VoiceCommand five = new VoiceCommand(VoiceCommand.Type.TIMER, "300");
        assertEquals(600, FollowUps.newTimer(five, "make it 10 minutes"));
        assertEquals(-1, FollowUps.newTimer(five, "make it 5 minutes"));
        assertEquals(-1, FollowUps.newTimer(five, "turn on the torch"));
        assertEquals(-1, FollowUps.newTimer(ALARM_6AM, "make it 10 minutes"));
    }

    @Test public void movesAReminder() {
        VoiceCommand at6 = new VoiceCommand(VoiceCommand.Type.REMINDER, "18:00", "call amma");
        assertEquals("REMINDER_DELETE call amma newest, REMINDER 19:00 call amma", plan(FollowUps.adjust(at6, "make it 7")));
        VoiceCommand in10 = new VoiceCommand(VoiceCommand.Type.REMINDER, "+600", "drink water");
        assertEquals("REMINDER_DELETE drink water newest, REMINDER +1200 drink water", plan(FollowUps.adjust(in10, "make it 20 minutes")));
        assertEquals("REMINDER_DELETE drink water newest, REMINDER 19:30 drink water", plan(FollowUps.adjust(in10, "change it to 7:30 pm")));
        assertNull("a bare hour after 'in 10 minutes' is unclear", FollowUps.adjust(in10, "make it 7"));
    }

    @Test public void changesNumbers() {
        assertEquals("VOLUME_SET 70", plan(FollowUps.adjust(new VoiceCommand(VoiceCommand.Type.VOLUME_SET, "50"), "make it 70")));
        assertEquals("VOLUME_SET 30", plan(FollowUps.adjust(new VoiceCommand(VoiceCommand.Type.VOLUME_SET, "50"), "actually 30 percent")));
        assertEquals("BRIGHTNESS set:80", plan(FollowUps.adjust(new VoiceCommand(VoiceCommand.Type.BRIGHTNESS, "set:40"), "make it 80")));
        assertNull(FollowUps.adjust(new VoiceCommand(VoiceCommand.Type.BRIGHTNESS, "up"), "make it 80"));
        assertEquals("STREAM_VOLUME ring:20", plan(FollowUps.adjust(new VoiceCommand(VoiceCommand.Type.STREAM_VOLUME, "ring:50"), "make it 20")));
        assertEquals("BATTERY_ALERT up:90", plan(FollowUps.adjust(new VoiceCommand(VoiceCommand.Type.BATTERY_ALERT, "up:80"), "make it 90")));
        assertEquals("SCREEN_TIMEOUT 120", plan(FollowUps.adjust(new VoiceCommand(VoiceCommand.Type.SCREEN_TIMEOUT, "30"), "make it 2 minutes")));
        assertEquals("DAILY_BRIEFING 07:30", plan(FollowUps.adjust(new VoiceCommand(VoiceCommand.Type.DAILY_BRIEFING, "07:00"), "make it 7:30")));
        assertNull("over 100 percent", FollowUps.adjust(new VoiceCommand(VoiceCommand.Type.VOLUME_SET, "50"), "make it 150"));
    }

    @Test public void followUpWordsAreNotCommandsOnTheirOwn() {
        // These go through FollowUps only because the phone rules don't know them.
        for (String s : new String[]{"make it 7", "change it to 7:30", "actually 7", "no 6:30", "7 baje kar do", "make it 20 minutes"})
            assertEquals(s, VoiceCommand.Type.UNKNOWN, VoiceCommand.parse(s).type);
    }

    @Test public void sharedWithTheAi() {
        assertTrue(FollowUps.shareWithAi(VoiceCommand.Type.ALARM));
        assertTrue(FollowUps.shareWithAi(VoiceCommand.Type.CALL));
        assertFalse("message text stays on the phone", FollowUps.shareWithAi(VoiceCommand.Type.SEND_MESSAGE));
        assertFalse(FollowUps.shareWithAi(VoiceCommand.Type.NOTE));
        assertFalse(FollowUps.shareWithAi(VoiceCommand.Type.REMEMBER));
        assertFalse(FollowUps.shareWithAi(null));
    }
}
