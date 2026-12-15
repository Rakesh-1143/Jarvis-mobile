package com.growthos.jarvis;

import static org.junit.Assert.*;

import org.junit.Test;

public class RoundElevenLastTest {
    private static String said(String t) { VoiceCommand c = VoiceCommand.parse(t); return c.type + " [" + c.target + "]"; }

    @Test public void playItAgainRepeatsTheSong() {
        String want = said("repeat this song");
        for (String t : new String[] {"play it again", "play it once more", "Jarvis play it again please", "gaana phir se chalao", "malli play cheyyi"})
            assertEquals(t, want, said(t));
        assertEquals("repeat this song", HeardGaps.fix("play it once more"));
        assertEquals("hey repeat this song", HeardGaps.fix("hey play it once more"));
        assertEquals("play it again sam", HeardGaps.fix("play it again sam"));
    }

    @Test public void appNotificationsOpenItsSettingsPage() {
        assertEquals("OPEN_SCREEN [notif:whatsapp]", said("turn off whatsapp notifications"));
        assertEquals("OPEN_SCREEN [notif:instagram]", said("instagram notifications band karo"));
        assertEquals("OPEN_SCREEN [notif:instagram]", said("mute instagram notifications"));
        assertNotEquals("OPEN_SCREEN [notif:all]", said("turn off all notifications"));
        assertFalse(said("turn off notifications").contains("notif:"));
        assertFalse(said("turn off my notifications").contains("notif:"));
        assertFalse(said("turn off app notifications").contains("notif:"));
    }

    @Test public void spokenWords() {
        assertEquals("Here are WhatsApp's notification settings, Boss.", NewAppNotifications.words("WhatsApp"));
        assertEquals("Here are Google Maps' notification settings, Boss.", NewAppNotifications.words("Google Maps"));
        assertEquals("Here are the notification settings, Boss.", NewAppNotifications.words(""));
    }
}
