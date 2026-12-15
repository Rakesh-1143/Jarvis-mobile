package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

/** Round 10: cancelling, stopping and snoozing an alarm with no time said. */
public class RoundTenAlarmTest {

    @Test public void noTimeCancelAsksWhichAlarm() {
        for (String s : new String[]{"cancel the alarm", "delete my alarm", "remove the alarm", "cancel alarm", "please cancel my alarm",
                "alarm cancel karo", "alarm hatao", "alarm hata do", "alarm teeseyi", "alarm cancel cheyyi", "alarm delete kar do"}) {
            assertEquals(s, VoiceCommand.Type.UNKNOWN, VoiceCommand.parse(s).type);
            assertEquals(s, AskMissing.Kind.CANCEL_ALARM, AskMissing.bare(s));
        }
        assertEquals("Which alarm, Boss? Say the time.", AskMissing.question(AskMissing.Kind.CANCEL_ALARM));
    }

    @Test public void answerWithTimeCancelsThatOneAlarm() {
        String cmd = AskMissing.complete(AskMissing.Kind.CANCEL_ALARM, "6 am");
        assertEquals("cancel my alarm for 6 am", cmd);
        VoiceCommand c = VoiceCommand.parse(cmd);
        assertEquals(VoiceCommand.Type.ALARM_CONTROL, c.type);
        assertEquals("cancel:06:00", c.target);
        assertEquals("cancel:07:30", VoiceCommand.parse(AskMissing.complete(AskMissing.Kind.CANCEL_ALARM, "the one at 7 30 am")).target);
        assertEquals("cancel:06:00", VoiceCommand.parse(AskMissing.complete(AskMissing.Kind.CANCEL_ALARM, "cancel my 6 am alarm")).target);
    }

    @Test public void vagueAnswerNeverCancelsAll() {
        assertNull(AskMissing.complete(AskMissing.Kind.CANCEL_ALARM, "all of them"));
        assertNull(AskMissing.complete(AskMissing.Kind.CANCEL_ALARM, "delete all my alarms"));
        assertNull(AskMissing.complete(AskMissing.Kind.CANCEL_ALARM, "hmm"));
        assertNull(AskMissing.complete(AskMissing.Kind.CANCEL_ALARM, "cancel the alarm"));
        assertEquals("stop the alarm", AskMissing.complete(AskMissing.Kind.CANCEL_ALARM, "the ringing one"));
    }

    @Test public void stopAndSnoozeStillWork() {
        assertEquals("dismiss", VoiceCommand.parse("turn off my alarm").target);
        assertEquals("dismiss", VoiceCommand.parse("alarm band karo").target);
        assertEquals("dismiss", VoiceCommand.parse("alarm off karo").target);
        assertEquals("snooze", VoiceCommand.parse("snooze the alarm").target);
        assertEquals(VoiceCommand.Type.ALARM_CONTROL, VoiceCommand.parse("alarm snooze karo").type);
        assertEquals("snooze", VoiceCommand.parse("alarm snooze karo").target);
        assertEquals("cancel:06:00", VoiceCommand.parse("cancel my 6 am alarm").target);
        assertNull(AskMissing.bare("cancel my 6 am alarm"));
        assertEquals("all", VoiceCommand.parse("delete all my alarms").target);
        assertNull(AskMissing.bare("delete all my alarms"));
    }
}
