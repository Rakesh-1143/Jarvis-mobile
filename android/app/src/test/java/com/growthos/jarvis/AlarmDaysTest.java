package com.growthos.jarvis;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;

import java.util.Arrays;
import org.junit.Test;

/** Alarms that ring on several days of the week, asked for in any of the three languages or by the AI. */
public class AlarmDaysTest {
    private static String read(String said) {
        VoiceCommand c = VoiceCommand.parse(said);
        return c.type == VoiceCommand.Type.ALARM ? c.target + "|" + c.message : c.type.name();
    }

    private static void reads(String... pairs) { for (int i = 0; i < pairs.length; i += 2) assertEquals(pairs[i], pairs[i + 1], read(pairs[i])); }

    @Test public void severalDays() {
        reads("alarm for 6 am every monday and wednesday", "06:00|weekly:24", "set an alarm for 6 am every monday, wednesday and friday", "06:00|weekly:246",
                "set an alarm at 6:30 am on monday tuesday and thursday", "06:30|weekly:235", "wake me at 5:30 am on mondays and fridays", "05:30|weekly:26",
                "wake me up at 7 on saturday and sunday", "07:00|weekends", "set a repeating alarm for 6 am on monday and friday", "06:00|weekly:26",
                "every monday 6 am alarm", "06:00|weekly:2", "wake me up at 9 on sundays", "09:00|weekly:1");
    }

    @Test public void fromOneDayToAnother() {
        reads("wake me up at 6 from monday to friday", "06:00|weekdays", "set alarm 6 am monday to saturday", "06:00|weekly:234567", "alarm at 7 am from tuesday to thursday", "07:00|weekly:345",
                "every weekday 6 am alarm", "06:00|weekdays", "i have to wake up at 6 am on weekdays", "06:00|weekdays",
                "every day except sunday 6 am alarm", "06:00|weekly:234567", "wake me up every day at 6 except sunday", "06:00|weekly:234567", "wake me up at 6 every day except saturday and sunday", "06:00|weekdays");
    }

    @Test public void hindiAndTelugu() {
        reads("har somvar aur budhvar subah 6 baje alarm lagao", "06:00|weekly:24", "monday wednesday friday 6 baje ka alarm lagao", "06:00|weekly:246", "somvar se shukravar subah 6 baje alarm lagao", "06:00|weekdays",
                "somavaram budhavaram 6 ki alarm pettu", "06:00|weekly:24", "prati somavaram 6 ki alarm pettu", "06:00|weekly:2", "somavaram nunchi shanivaram varaku 5 ki alarm pettu", "05:00|weekly:234567");
    }

    @Test public void saidShorterOrAnotherWay() {
        reads("set alarm for 6 am mon wed fri", "06:00|weekly:246", "alarm for 6 am on tues and thurs", "06:00|weekly:35", "wake us up at 6 on tuesday and friday", "06:00|weekly:36",
                "set alarm for 6 am all days except sunday", "06:00|weekly:234567", "wake me up at 6 except on sunday", "06:00|weekly:234567", "office days 7 am alarm", "07:00|weekdays",
                "wake me up at 6 only on weekdays", "06:00|weekdays", "wake me up on weekdays only at 6", "06:00|weekdays",
                "monday nunchi friday varaku 6 ki lepu", "06:00|weekdays", "somvar se shanivar tak 6 baje jaga dena", "06:00|weekly:234567");
    }

    @Test public void onceOrSomethingElse() {
        reads("alarm for 6 am", "06:00|", "set an alarm for 6 am tomorrow", "06:00|", "alarm at 6 every day", "06:00|daily");
        for (String said : new String[]{"cancel my alarm on monday and tuesday", "don't wake me up on saturday and sunday", "don't wake me up on sunday", "why did my alarm not ring on monday and tuesday", "is my alarm on from monday to friday",
                "set an alarm for 6 am on monday", "remind me every monday and thursday at 7 pm to take out the trash"}) assertNotEquals(said, VoiceCommand.Type.ALARM, VoiceCommand.parse(said).type);
    }

    @Test public void twoTimes() {
        assertEquals(Arrays.asList("wake me up at 6 on weekdays", "alarm at 8 on weekends"), MultiTask.parts("Wake me up at 6 on weekdays and at 8 on weekends"));
        assertEquals(Arrays.asList("set an alarm for 5 am every monday and wednesday", "alarm at 7 am every friday"), MultiTask.parts("set an alarm for 5 am every monday and wednesday and 7 am every friday"));
        assertNull(AlarmDays.two("wake me up at 6 on weekdays and 8 friends will come"));
    }

    @Test public void saysTheDays() {
        assertEquals(" every Monday and Wednesday", AlarmDays.words("weekly:24"));
        assertEquals(" every Monday, Wednesday and Friday", AlarmDays.words("weekly:246"));
        assertEquals(" every day but Sunday", AlarmDays.words("weekly:234567"));
        assertEquals(" on weekdays", AlarmDays.words("weekdays"));
        assertEquals("", AlarmDays.words(null));
        assertArrayEquals(new int[]{2, 4}, AlarmDays.of("weekly:24"));
        assertArrayEquals(new int[]{2, 3, 4, 5, 6}, AlarmDays.of("weekdays"));
        assertNull(AlarmDays.of("on"));
        assertEquals("set an alarm for 6 AM every Monday and Wednesday", PlanCheck.describe(VoiceCommand.parse("alarm for 6 am every monday and wednesday")));
    }

    @Test public void daysFromTheAi() {
        String[] days = {"", "", "daily", "daily", "Weekdays", "weekdays", "weekends", "weekends", "monday wednesday", "weekly:24", "Monday, Friday", "weekly:26", "every monday", "weekly:2", "tuesday to thursday", "weekly:345", "tomorrow", ""};
        for (int i = 0; i < days.length; i += 2) assertEquals(days[i], days[i + 1], VoiceCommand.fromBrain("ALARM", "6:00", days[i]).message);
    }
}
