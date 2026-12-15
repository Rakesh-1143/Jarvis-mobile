package com.growthos.jarvis;

import static org.junit.Assert.*;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

/**
 * Regression set: tricky things people really say, and exactly what Jarvis must understand on the phone
 * (no AI). Each row: what was said | type | target | message ("*" = not checked). A row that fails here is a
 * command Jarvis would get wrong, so fix the rule, never the row.
 */
public class TrickyUtterancesTest {
    private static final String[][] ROWS = {
            // Times: minutes, halves, quarters and the half of the day must never be lost
            {"wake me up at 5:45 am", "ALARM", "05:45", "*"},
            {"set an alarm for quarter to seven", "ALARM", "06:45", "*"},
            {"set an alarm for half past six", "ALARM", "06:30", "*"},
            {"alarm at 6.30 pm", "ALARM", "18:30", "*"},
            {"set alarm for 10 pm", "ALARM", "22:00", "*"},
            {"set an alarm for 7 in the morning", "ALARM", "07:00", "*"},
            {"wake me up at 6 in the evening", "ALARM", "18:00", "*"},
            {"subah 6:30 ka alarm lagao", "ALARM", "06:30", "*"},
            {"raat 12 baje alarm lagao", "ALARM", "00:00", "*"},
            {"dopahar 2 baje alarm lagao", "ALARM", "14:00", "*"},
            {"sayantram 6 ki alarm pettu", "ALARM", "18:00", "*"},
            {"ratri 10 ki alarm pettu", "ALARM", "22:00", "*"},
            {"repu udayam 7 ki alarm pettu", "ALARM", "07:00", "*"},
            // Lengths of time
            {"set a timer for 90 seconds", "TIMER", "90", "*"},
            {"set a timer for two minutes", "TIMER", "120", "*"},
            {"start a 10 minute timer", "TIMER", "600", "*"},
            {"aadha ghanta ka timer lagao", "TIMER", "1800", "*"},
            {"dedh ghanta ka timer lagao", "TIMER", "5400", "*"},
            {"5 nimishalu timer pettu", "TIMER", "300", "*"},
            // Reminders keep the words to remind
            {"remind me in 1 hour to call dad", "REMINDER", "+3600", "call dad"},
            {"remind me at 8 pm to take medicine", "REMINDER", "20:00", "take medicine"},
            {"remind me at 9 at night to lock the door", "REMINDER", "21:00", "lock the door"},
            {"10 minute baad mujhe paani peene ki yaad dilana", "REMINDER", "+600", "paani peene"},
            {"shaam 6 baje mujhe dawai lene ki yaad dilana", "REMINDER", "18:00", "dawai lene"},
            // People
            {"call amma", "CALL", "amma", "*"},
            {"call 9876543210", "CALL", "9876543210", "*"},
            {"give amma a call", "CALL", "amma", "*"},
            {"amma ki call cheyyi", "CALL", "amma", "*"},
            {"ravi ko call karo", "CALL", "ravi", "*"},
            {"usko call karo", "CALL", "him", "*"},
            {"call him back", "CALL_BACK", "*", "*"},
            {"whatsapp video call ravi", "WHATSAPP_CALL", "ravi", "video"},
            {"ravi ko video call karo", "WHATSAPP_CALL", "ravi", "video"},
            {"send hi to amma on whatsapp", "SEND_MESSAGE", "amma", "hi"},
            {"tell ravi i'll be late", "SEND_MESSAGE", "ravi", "i'll be late"},
            {"amma ko message bhejo ki main aa raha hoon", "SEND_MESSAGE", "amma", "main aa raha hoon"},
            {"priya ko message bhejo ki kal 5 minute mein aa rahi hoon", "SEND_MESSAGE", "priya", "kal 5 minute mein aa rahi hoon"},
            {"who called me", "MISSED_CALLS", "*", "*"},
            // Switches and settings
            {"turn on the flashlight", "TORCH", "on", "*"},
            {"turn the torch off", "TORCH", "off", "*"},
            {"torch band karo", "TORCH", "off", "*"},
            {"torch on cheyyi", "TORCH", "on", "*"},
            {"turn off bluetooth", "TOGGLE", "bluetooth", "off"},
            {"switch on wifi", "TOGGLE", "wifi", "on"},
            {"wifi chalu karo", "TOGGLE", "wifi", "on"},
            {"data band karo", "TOGGLE", "mobile data", "off"},
            {"turn on do not disturb", "DND", "on", "*"},
            {"put the phone on silent", "RINGER", "silent", "*"},
            {"phone vibrate pe rakho", "RINGER", "vibrate", "*"},
            {"volume to 50 percent", "VOLUME_SET", "50", "*"},
            {"set brightness to 30 percent", "BRIGHTNESS", "set:30", "*"},
            {"increase the volume", "VOLUME", "up", "*"},
            {"volume badhao", "VOLUME", "up", "*"},
            {"volume penchu", "VOLUME", "up", "*"},
            {"mute", "VOLUME", "mute", "*"},
            {"lock the phone", "LOCK", "*", "*"},
            // Questions
            {"what's the time", "TIME", "*", "*"},
            {"time kya hua", "TIME", "*", "*"},
            {"what's the date today", "DATE", "*", "*"},
            {"aaj kya date hai", "DATE", "*", "*"},
            {"how much battery is left", "BATTERY", "*", "*"},
            {"battery kitni hai", "BATTERY", "*", "*"},
            {"what's the weather in mumbai", "WEATHER", "mumbai", "*"},
            {"what is 15 percent of 2000", "CALCULATE", "*", "15 percent of 2000"},
            // Apps, music, search
            {"open whatsapp", "OPEN_APP", "whatsapp", "*"},
            {"youtube kholo", "OPEN_APP", "youtube", "*"},
            {"youtube open cheyyi", "OPEN_APP", "youtube", "*"},
            {"play believer on youtube", "SEARCH", "youtube", "believer"},
            {"play arijit singh songs", "SEARCH", "youtube", "arijit singh"},
            {"believer bajao", "SEARCH", "youtube", "believer"},
            {"search shoes on amazon", "SEARCH", "amazon", "shoes"},
            {"open youtube and search believer", "SEARCH", "youtube", "believer"},
            {"navigate to charminar", "NAVIGATE", "charminar", "*"},
            {"take a selfie", "PHOTO", "selfie", "*"},
            {"selfie lo", "PHOTO", "selfie", "*"},
            // Money, notes, lists
            {"i spent 250 rupees on lunch", "EXPENSE_ADD", "250", "lunch"},
            {"note that the parking is on level 2", "NOTE", "*", "the parking is on level 2"},
            {"read my notifications", "READ_NOTIFICATIONS", "*", "*"},
            {"clear all notifications", "NOTIF_CLEAR", "*", "*"},
            // Stopping, cancelling, undoing
            {"stop jarvis", "END_SESSION", "*", "*"},
            {"turn off jarvis", "STOP_LISTENING", "*", "*"},
            {"cancel", "CANCEL", "*", "*"},
            {"never mind", "CANCEL", "*", "*"},
            {"cancel karo", "CANCEL", "*", "*"},
            {"undo that", "UNDO", "*", "*"},
            {"turn it off", "IT_SWITCH", "off", "*"},
            {"do it again", "AGAIN", "*", "*"},
            // Words that look like commands but are not: must not do anything by themselves
            {"the weather is nice today", "UNKNOWN", "*", "*"},
            {"i love my mom", "UNKNOWN", "*", "*"},
            {"my phone is slow", "INFO", "moto14:status", "slow"}, // only answers (how much memory is free); closes nothing
            {"the band played well", "UNKNOWN", "*", "*"},
            {"i will do it tomorrow", "UNKNOWN", "*", "*"},
            {"make it 7", "UNKNOWN", "*", "*"},
            {"turn on the band", "UNKNOWN", "*", "*"},
            // Hindi-looking English stays English
            {"play coldplay band", "SEARCH", "youtube", "coldplay band"},
            {"play kal ho naa ho", "SEARCH", "youtube", "kal ho naa ho"},
    };

    @Test public void everyRowIsUnderstoodExactly() {
        List<String> wrong = new ArrayList<>();
        for (String[] r : ROWS) {
            VoiceCommand c = VoiceCommand.parse(r[0]);
            boolean ok = c.type.name().equals(r[1]) && ("*".equals(r[2]) || r[2].equals(c.target)) && ("*".equals(r[3]) || r[3].equals(c.message));
            if (!ok) wrong.add("\"" + r[0] + "\" -> " + c.type + " [" + c.target + "] [" + c.message + "], expected " + r[1] + " [" + r[2] + "] [" + r[3] + "]");
        }
        assertTrue(wrong.size() + " of " + ROWS.length + " wrong:\n" + String.join("\n", wrong), wrong.isEmpty());
    }

    @Test public void severalJobsInOneSentence() {
        List<VoiceCommand> s = VoiceCommand.steps("turn on the torch and set a timer for 5 minutes");
        assertEquals(2, s.size());
        assertEquals(VoiceCommand.Type.TORCH, s.get(0).type);
        assertEquals(VoiceCommand.Type.TIMER, s.get(1).type);
        assertEquals("300", s.get(1).target);
        List<String> jobs = MultiTask.parts("set an alarm for 6, turn off wifi and play believer");
        assertEquals(3, jobs.size());
    }

    @Test public void theSetStaysLarge() { assertTrue("keep adding rows, never remove them", ROWS.length >= 95); }
}
