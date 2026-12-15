package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import java.util.Arrays;
import org.junit.Test;

/** "remind me at lunch to eat", "mute everything until morning", "silent mode for the meeting", and one verb for two jobs. */
public class DayWordsTest {
    private static String said(String t) { VoiceCommand c = VoiceCommand.parse(t); return c.type + "|" + c.target + "|" + c.message; }

    @Test public void partsOfTheDay() {
        assertEquals("REMINDER|13:00|eat", said("remind me at lunch to eat"));
        assertEquals("REMINDER|20:00|take medicine", said("remind me after dinner to take medicine"));
        assertEquals("QUIET_FOR|dnd|07:00", said("mute everything until morning"));
        assertEquals("QUIET_FOR|dnd|+60", said("silent mode for the meeting"));
    }

    @Test public void scheduleSaidAnyWay() {
        assertEquals("CALENDAR|tomorrow|", said("whats my schedule tomorrow"));
        assertEquals("CALENDAR|today|", said("whats my plan today"));
        assertEquals("CALENDAR|today|", said("ivala naa schedule enti"));
        assertEquals("CALENDAR|tomorrow|", said("repu naa meetings enti"));
        assertEquals("FIND_PHONE||", said("mera phone kho gaya"));
        assertEquals("INFO|moto14:status|heat", said("naa phone heat avtundi"));
        assertEquals("REMINDER_PLAN|tomorrow 10:00|meeting", said("yaad dilana kal 10 baje meeting hai"));
    }

    @Test public void whatsWithoutApostrophe() {
        assertEquals("NEXT_ALARM||", said("whats my next alarm"));
        assertEquals("INFO|now_playing|", said("whats playing"));
        assertEquals("SEND_MESSAGE|ravi|hi", said("whats app ravi hi"));
        assertEquals("OPEN_APP|whatsapp|", said("open whats app"));
    }

    @Test public void callsAndSound() {
        assertEquals("OPEN_CHAT|ravi|location", said("send my eta to ravi"));
        assertEquals("OPEN_CHAT|amma|location", said("share my eta with amma"));
        assertEquals("INFO|moto14:caller|", said("read the caller name"));
        assertEquals("VOLUME|up|", said("play it louder"));
        assertEquals("VOLUME|up|", said("turn the music up a bit"));
    }

    @Test public void weatherAndReminderWords() {
        assertEquals("WEATHER||", said("read me the weather"));
        assertEquals("AUTOMATION_SAVE|time:daily 07:00|read me the weather", said("every morning at 7 read me the weather"));
        assertEquals("REMINDER_LIST||", said("what reminders do i have today"));
    }

    @Test public void routineFromNowOn() {
        assertEquals("ROUTINE_SAVE|bye|turn off wifi", said("from now on when i say bye turn off wifi"));
        assertEquals("ROUTINE_SAVE|good night|turn on dnd", said("from now on, when i say good night, turn on dnd"));
    }

    @Test public void oneVerbTwoJobs() {
        assertEquals(Arrays.asList("set an alarm for 6", "set a timer for 10 minutes"), MultiTask.parts("set an alarm for 6 and a timer for 10 minutes"));
        assertEquals(Arrays.asList(), MultiTask.parts("add milk and a dozen eggs"));
    }
}
