package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** What a short sentence means while an alarm, a timer, a call or music sounds. */
public class RingingTest {
    private static String want(String t) { int[] m = new int[1]; Ringing.Want w = Ringing.want(t, m); return w + (m[0] > 0 ? " " + m[0] : ""); }
    private static void all(String is, String... said) { for (String t : said) assertEquals(t, is, want(t)); }

    @Test public void stop() {
        all("STOP", "stop", "Stop it.", "ok stop", "stop stop", "make it stop", "turn it off", "quiet", "shut up", "enough", "band karo", "isko band karo", "chup", "aapu", "aapeyi", "adi aapu", "stop that sound", "ఆపు", "बंद करो", "bas");
        all("ALARM", "stop the alarm", "turn off the alarm", "alarm band karo", "alarm aapu", "cancel", "stop the timer", "stop ringing");
        all("RING", "silence the call", "mute the phone", "phone silent karo", "stop the call");
    }

    /** Seen with the Clock app of Android 11: "Stop" pressed the "Stopwatch" tab, and the timer ran on. */
    @Test public void onlyTheTimersOwnButton() {
        for (String yes : new String[]{"Pause", "Stop", "stop timer", "Delete", "Reset", "Pause, 4 minutes left"}) org.junit.Assert.assertTrue(yes, Ringing.timerButton(yes));
        for (String no : new String[]{"Stopwatch", "Paused", "Add timer", "Start", "Timer", ""}) org.junit.Assert.assertFalse(no, Ringing.timerButton(no));
        org.junit.Assert.assertFalse(Ringing.timerButton(null));
    }

    @Test public void upOrALittleLater() {
        all("UP", "i'm awake", "I'm up", "okay i'm up", "lechanu", "lechipoya", "uth gaya", "main uth gaya hoon");
        all("SNOOZE 5", "5 more minutes", "five more minutes", "give me 5 more minutes", "5 minutes more", "let me sleep 5 more minutes", "snooze for 5 minutes", "aur 5 minute", "5 minute aur sone do", "inko 5 nimishalu", "inka aidu nimishalu padukunta", "wake me up again in 5 minutes");
        all("SNOOZE", "snooze", "let me sleep", "later", "not now", "sone do", "thodi der aur", "konchem sepu padukunta");
    }

    @Test public void theClockAppsButtons() {
        for (String t : new String[]{"Stop", "DISMISS", "Turn off", "बंद करें", "ఆపివేయండి"}) assertEquals(t, "true false", Ringing.stopButton(t) + " " + Ringing.snoozeButton(t));
        for (String t : new String[]{"Snooze", "स्नूज़ करें", "తాత్కాలికంగా ఆపివేయండి"}) assertEquals(t, "false true", Ringing.stopButton(t) + " " + Ringing.snoozeButton(t));
        assertEquals("true true true", Ringing.moreButton("+1 min") + " " + Ringing.moreButton("Add 1 min") + " " + Ringing.endButton("Pause"));
        assertEquals("false false false", Ringing.moreButton("Dismiss alarm") + " " + Ringing.endButton("Dismiss alarm") + " " + Ringing.endButton("Snooze")); // an alarm that comes up later stays
    }

    @Test public void whenItRingsAgain() {
        java.time.LocalDateTime now = java.time.LocalDateTime.of(2026, 12, 31, 6, 0);
        assertEquals("Okay Boss, it rings again at 6:05 AM.", Ringing.snoozed(now.plusMinutes(5), now));
        assertEquals("Snoozed, Boss.", Ringing.snoozed(now.plusDays(1), now));
        assertEquals("Snoozed, Boss.", Ringing.snoozed(null, now));
    }

    @Test public void otherSentencesAreNotAboutTheSound() {
        all("null", "what time is it", "call amma", "stop navigation", "set a timer for 5 minutes", "turn off the light", "play a song", "stop reminding me to drink water", "cancel my order", "off the wifi", "remind me later", "", "wake me up at 7", "good night");
    }

    @Test public void theTimersTab() {
        for (String tab : new String[]{"Timer", " timers ", "Timer, tab 3 of 4", "Timer tab"}) assertEquals(tab, true, Ringing.timerTab(tab));
        for (String other : new String[]{"Timer 1", "Set a timer", "Timer sound", "Stopwatch", "", null}) assertEquals(String.valueOf(other), false, Ringing.timerTab(other));
    }
}
