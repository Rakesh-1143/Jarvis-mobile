package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.time.LocalDateTime;
import org.junit.Test;

/** Changing, turning off and asking about an alarm that is already set. */
public class AlarmChangeTest {
    /** A Thursday, 10 at night. */
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 31, 22, 0), SIX = LocalDateTime.of(2027, 1, 1, 6, 0), TONIGHT = LocalDateTime.of(2026, 12, 31, 23, 30);

    private static String p(String t) { VoiceCommand c = VoiceCommand.parse(t); return AlarmChange.JOB.equals(c.target) ? c.message : c.type + "|" + c.target; }
    private static void reads(String... pairs) { for (int i = 0; i < pairs.length; i += 2) assertEquals(pairs[i], pairs[i + 1], p(pairs[i])); }
    private static String plan(String said, LocalDateTime next) { return at(p(said), next); }
    private static String at(String payload, LocalDateTime next) { AlarmChange.Plan q = AlarmChange.plan(payload, next, NOW); return q.off + "|" + q.set + "|" + q.words; }

    @Test public void anotherTime() {
        reads("change my alarm to 7", "to||7", "change my alarm to seven thirty", "to||7:30", "change my alarm to half past six", "to||6:30", "change my 6 am alarm to 7", "to|6 am|7", "change my alarm from 6 to 6:30", "to|6|6:30",
                "move the 6 am alarm to 7 am", "to|6 am|7 am", "make my alarm 7:30", "to||7:30", "set my alarm to 7 instead of 6", "to|6|7", "wake me up at 7 instead of 6", "to|6|7", "wake me up at 7 instead", "to||7",
                "alarm 7 ki marchu", "to||7", "alarm ni 7 ki marchu", "to||7", "6 gantala alarm 7 ki marchu", "to|6|7", "6 alarm ni 7 ki marchu", "to|6|7", "alarm ni edu gantalaki marchu", "to||7",
                "6 baje ka alarm 7 baje kar do", "to|6|7", "alarm ko 7 baje kar do", "to||7", "mera alarm 7 baje kar do", "to||7", "alarm ko saat baje kar do", "to||7");
    }

    @Test public void soonerOrLater() {
        reads("postpone my alarm by 30 minutes", "by||30", "push my alarm by an hour", "by||60", "make my alarm 10 minutes earlier", "by||-10", "wake me up 30 minutes later", "by||30", "alarm 10 minute aage badhao", "by||10",
                "alarm aadha ghanta late kar do", "by||30", "delay my 6 am alarm by 15 minutes", "by|6 am|15");
    }

    @Test public void turnedOff() {
        reads("cancel my next alarm", "off||", "turn off tomorrow's alarm", "off|tomorrow|", "cancel my alarm for tomorrow", "off|tomorrow|", "turn off my morning alarm", "off|morning|", "don't wake me up tomorrow", "off|tomorrow|",
                "repu alarm cancel chey", "off|tomorrow|", "repati alarm teesey", "off|tomorrow|", "udayam alarm teesey", "off|morning|", "kal ka alarm band karo", "off|tomorrow|", "subah ka alarm band karo", "off|morning|", "agla alarm cancel karo", "off||",
                "alarm band karo subah 6 baje ka", "ALARM_CONTROL|cancel:06:00", "raat 10 baje ka alarm hatao", "ALARM_CONTROL|cancel:22:00");
        assertEquals("6:00 am|6:30 pm|12:15 am|12:00 pm", AlarmChange.said("06:00") + "|" + AlarmChange.said("18:30") + "|" + AlarmChange.said("00:15") + "|" + AlarmChange.said("12:00"));
        assertEquals("18:30||Turning off your 6:30 PM alarm, Boss.", at("off|" + AlarmChange.said("18:30") + "|", SIX));
    }

    @Test public void asked() {
        reads("did i set an alarm for 6", "ask|6|", "do i have an alarm at 6", "ask|6|", "6 baje ka alarm laga hai kya", "ask|6|", "is my alarm on", "NEXT_ALARM|", "repu alarm undha", "NEXT_ALARM|", "kal ka alarm laga hai kya", "NEXT_ALARM|");
    }

    @Test public void otherAlarmSentencesStay() {
        reads("set an alarm for 7", "ALARM|07:00", "set my alarm for 6", "ALARM|06:00", "wake me up at 6", "ALARM|06:00", "stop the alarm", "ALARM_CONTROL|dismiss", "alarm band karo", "ALARM_CONTROL|dismiss", "snooze the alarm", "ALARM_CONTROL|snooze",
                "alarm laga do 7 baje", "ALARM|07:00", "alarm 6 baje ka laga do", "ALARM|06:00", "cancel all alarms", "ALARM_CONTROL|all", "make the alarm louder", p("make the alarm louder"), "alarm 7 baje kar do", "ALARM|07:00");
        assertNull(AlarmChange.parse("change my reminder to 7"));
        assertNull(AlarmChange.parse("change the alarm sound"));
        assertNull(AlarmChange.parse("change my alarm to 7 and turn off wifi"));
        assertNull(AlarmChange.parse("wake me up in 30 minutes"));
        assertNull(AlarmChange.parse("tell ravi to change his alarm to 7"));
    }

    @Test public void theNextAlarmMoves() {
        assertEquals("06:00|07:00|Your 6:00 AM alarm is now at 7:00 AM, Boss.", plan("change my alarm to 7", SIX));
        assertEquals("06:00|05:30|Your 6:00 AM alarm is now at 5:30 AM, Boss.", plan("make my alarm 30 minutes earlier", SIX));
        assertEquals("23:30|00:15|Your 11:30 PM alarm is now at 12:15 AM, Boss.", plan("postpone my alarm by 45 minutes", TONIGHT));
        assertEquals("|07:00|Boss, no other alarm was set, so I set one for 7:00 AM.", plan("change my alarm to 7", null));
        assertEquals("||Boss, you have no alarms set.", plan("postpone my alarm by 10 minutes", null));
        assertEquals("||Boss, your alarm is already at 6:00 AM.", plan("change my alarm to 6", SIX));
        assertEquals("|07:00|Alarm set for 7:00 AM, Boss. Your 11:30 PM alarm today stays.", plan("change tomorrow's alarm to 7 am", TONIGHT));
    }

    @Test public void morningOrEveningFromTheAlarmThatIsSet() {
        assertEquals("07:00", AlarmChange.near("7", "06:00", false));
        assertEquals("19:00", AlarmChange.near("7", "18:00", false));
        assertEquals("13:00", AlarmChange.near("1", "11:00", false));
        assertEquals("00:00", AlarmChange.near("12", "23:00", false));
        assertEquals("12:00", AlarmChange.near("12", "11:00", false));
        assertEquals("19:30", AlarmChange.near("7:30 pm", "06:00", false));
        assertEquals("23:30|23:45|Your 11:30 PM alarm is now at 11:45 PM, Boss.", plan("change my 11:30 alarm to 11:45", TONIGHT)); // the one that is set, not 11:30 in the morning
    }

    @Test public void onlyTheOneThatIsMeant() {
        assertEquals("06:00||Turning off your 6:00 AM alarm for tomorrow, Boss.", plan("turn off tomorrow's alarm", SIX));
        assertEquals("||Boss, your next alarm is at 11:30 PM today. Say the time of the one to turn off, like turn off the 6 AM alarm.", plan("turn off tomorrow's alarm", TONIGHT));
        assertEquals("||Boss, you have no alarms set.", plan("cancel my next alarm", null));
        AlarmChange.Plan late = AlarmChange.plan("off|tomorrow|", LocalDateTime.of(2027, 1, 1, 6, 0), LocalDateTime.of(2027, 1, 1, 0, 40)); // after midnight "tomorrow" is this morning
        assertEquals("06:00|Turning off your 6:00 AM alarm for today, Boss.", late.off + "|" + late.words);
    }

    @Test public void nothingRings() {
        assertEquals("Boss, no alarm is ringing. Your next alarm is at 6:00 AM tomorrow. To turn it off, say cancel my next alarm.", AlarmChange.quietWords("dismiss", SIX, SIX, NOW));
        assertEquals("Your 6:00 AM alarm for tomorrow is off, Boss.", AlarmChange.quietWords("dismiss", SIX, null, NOW)); // the only one: the Clock app turned it off
        assertEquals("Boss, no alarm is ringing, and none is set.", AlarmChange.quietWords("dismiss", null, null, NOW));
        assertEquals("Boss, no alarm is ringing.", AlarmChange.quietWords("snooze:5", SIX, SIX, NOW));
    }

    @Test public void sixInTheEvening() {
        LocalDateTime evening = LocalDateTime.of(2027, 1, 1, 18, 0);
        assertEquals("cancel:18:00", AlarmChange.meant("cancel the 6 o'clock alarm", "cancel:06:00", evening));
        assertEquals("cancel:06:00", AlarmChange.meant("cancel the 6 am alarm", "cancel:06:00", evening));
        assertEquals("cancel:06:00", AlarmChange.meant("cancel the 6 o'clock alarm", "cancel:06:00", SIX));
        assertEquals("dismiss", AlarmChange.meant("stop the alarm", "dismiss", evening));
    }

    @Test public void isOneSet() {
        assertEquals("||Yes Boss, your next alarm is at 6:00 AM tomorrow.", plan("did i set an alarm for 6", SIX));
        assertEquals("||Boss, your next alarm is at 6:00 AM tomorrow. The phone shows me only the next one.", plan("did i set an alarm for 7", SIX));
        assertEquals("||No Boss, no alarm is set.", plan("did i set an alarm for 6", null));
    }

    @Test public void anAlarmThatRepeatsIsOnlySkipped() {
        java.time.LocalDateTime now = java.time.LocalDateTime.of(2026, 12, 31, 22, 0), friday = java.time.LocalDateTime.of(2027, 1, 1, 6, 0);
        assertEquals("That alarm repeats, so only the next one is off. It rings again on Saturday. To end it, switch it off in the Clock app.", AlarmChange.repeats("06:00", friday, friday.plusDays(1), now));
        assertEquals("none left", "", AlarmChange.repeats("06:00", friday, null, now));
        assertEquals("another alarm", "", AlarmChange.repeats("06:00", friday, friday.plusHours(1), now));
        assertEquals("the one turned off was not the next", "", AlarmChange.repeats("07:00", friday, friday.plusDays(1), now));
        assertEquals("nothing turned off", "", AlarmChange.repeats("", friday, friday.plusDays(1), now));
    }

    @Test public void onADayOfTheWeek() { // tomorrow is a Friday
        reads("cancel my monday alarm", "off|monday|", "turn off my alarm for sunday", "off|sunday|", "don't wake me on sunday", "off|sunday|", "somvar ka alarm band karo", "off|monday|", "somavaram alarm teesey", "off|monday|",
                "change my monday alarm to 7", "to|monday|7", "cancel monday 6 am alarm", "off|monday|6 am", "make my friday alarm 7", "to|friday|7");
        assertEquals("06:00||Turning off your 6:00 AM alarm for tomorrow, Boss.", plan("cancel my friday alarm", SIX));
        assertEquals("06:00||Turning off your 6:00 AM alarm for tomorrow, Boss.", plan("cancel friday 6 am alarm", SIX));
        assertEquals("06:00|07:00|Your 6:00 AM alarm is now at 7:00 AM, Boss.", plan("change my friday alarm to 7", SIX));
        String other = "||Boss, the phone shows me only your next alarm, at 6:00 AM tomorrow, so I haven't changed anything. Say open the clock, and change the other one there.";
        for (String t : new String[]{"cancel my monday alarm", "change my monday alarm to 7", "cancel friday 7 am alarm", "don't wake me on sunday"}) assertEquals(t, other, plan(t, SIX));
        assertEquals("||Boss, you have no alarms set.", plan("change my monday alarm to 7", null));
        assertEquals("||Boss, you have no alarms set.", plan("cancel my monday alarm", null));
    }
}
