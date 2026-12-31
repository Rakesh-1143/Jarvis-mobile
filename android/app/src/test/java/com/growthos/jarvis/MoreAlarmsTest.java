package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.time.LocalDateTime;
import org.junit.Test;

/** A second alarm in case the first is slept through, and an alarm for some days only. */
public class MoreAlarmsTest {
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 24, 14, 0); // a Thursday

    private static String two(String t) {
        StringBuilder b = new StringBuilder();
        for (String s : MultiTask.parts(t)) { VoiceCommand v = VoiceCommand.parse(s); b.append(b.length() == 0 ? "" : " ").append(v.type == VoiceCommand.Type.ALARM ? v.target : v.type.toString()); }
        return b.toString();
    }

    @Test public void bothAreSet() {
        for (String t : new String[]{"wake me up at 6 if not 6 30", "6 ki lepu lekapothe 6 30 ki", "wake me up at 6 or 6 30", "subah 6 baje jagao nahi to 6 30 baje", "wake me up at 6 and if i don't wake up at 6 30",
                "udayam 6 ki lepu lekapothe 6 30 ki lepu", "set alarm for 6 am otherwise 6 30 am"}) assertEquals(t, "06:00 06:30", two(t));
        assertEquals("06:00 07:00", two("6 ki 7 ki rendu alarms pettu"));
        assertEquals("18:00 19:00", two("wake me up at 6 or 7 pm"));
        for (String t : new String[]{"wake me up at 6", "wake me up at 6 if not call ravi", "remind me at 6 or 7 to eat", "6 ki lepu"}) assertNull(t, MoreAlarms.two(t));
    }

    private static AskUnclear.Ask ask(String t) { return AskUnclear.of(t, VoiceCommand.parse(t), NOW); }

    @Test public void forSomeDaysAReminderIsOffered() {
        String[][] all = {{"set an alarm for the next 3 days at 6 am", "Saturday, 26 December|remind me every day at 6:00 am until 26 december 2026 to wake up"}, {"wake me up at 6 for 5 days", "Monday, 28 December|remind me every day at 6:00 am until 28 december 2026 to wake up"},
                {"set an alarm for 6 am tomorrow and day after", "Saturday, 26 December|"}, {"3 rojulu 6 ki alarm pettu", "Saturday, 26 December|"}, {"kal se 3 din tak subah 6 baje alarm lagao", "Sunday, 27 December|"}, {"set an alarm for 6 am until sunday", "Sunday, 27 December|"}};
        for (String[] s : all) {
            AskUnclear.Ask a = ask(s[0]);
            String[] want = s[1].split("\\|", -1);
            assertEquals(s[0], "The clock can't end an alarm by itself, Boss. Shall I remind you every day at 6:00 AM until ", a.question.substring(0, a.question.indexOf(" until ") + 7));
            // days are counted from the first ring: at 6 in the morning that is tomorrow
            assertNull(s[0], a.complete("no"));
            if (!want[1].isEmpty()) assertEquals(s[0], want[1].replaceAll("until .*", "until"), a.complete("yes").replaceAll("until .*", "until"));
        }
        assertNull(ask("set an alarm for 6 am"));
        assertNull(ask("set an alarm for 6 am every day"));
        assertNull(MoreAlarms.span("remind me every day at 6 for 3 days to walk", NOW));
        assertNull(MoreAlarms.span("wake me up in 3 days", NOW));
    }
}
