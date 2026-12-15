package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

/** Plain-language asks: trouble with the phone, focus time, "the sound is too low". */
public class PlainWordsTest {
    private static String p(String s) {
        VoiceCommand v = VoiceCommand.parse(s);
        return v.type + "|" + v.target + "|" + v.message;
    }

    @Test public void troubleOpensHelp() {
        assertEquals("INFO|moto14:fix|wifi", p("wifi is not working"));
        assertEquals("INFO|moto14:fix|wifi", p("i cant connect to wifi"));
        assertEquals("INFO|moto14:fix|internet", p("my internet is slow"));
        assertEquals("INFO|moto14:fix|internet", p("no internet"));
        assertEquals("INFO|moto14:fix|bluetooth", p("my earbuds keep disconnecting"));
        assertEquals("INFO|moto14:fix|data", p("mobile data not working"));
        assertEquals("INFO|moto14:fix|charging", p("my phone is not charging"));
        assertEquals("INFO|moto14:fix|wifi", p("wifi nahi chal raha"));
        assertNull(FixIt.parse("turn on wifi"));
    }

    @Test public void saysWhatItSeesFirst() {
        assertEquals("Boss, you're on Wi-Fi, but it isn't reaching the internet. Try turning Wi-Fi off and on, then forget the network and join again. If others have the same trouble, restart the router.",
                FixIt.words("wifi", "wifi-no-internet"));
        assertEquals("Boss, turning airplane mode on and off for a few seconds fixes most of this. If it's still slow, restart the phone, or switch between Wi-Fi and mobile data.",
                FixIt.words("internet", "unknown"));
    }

    @Test public void everydayWordsForFocusSoundAndScreen() {
        assertEquals("QUIET_FOR|dnd|+60", p("help me focus"));
        assertEquals("QUIET_FOR|dnd|+120", p("i want to study for 2 hours"));
        assertEquals("VOLUME|up|", p("the sound is too low"));
        assertEquals("VOLUME|down|", p("the sound is too loud"));
        assertEquals("BRIGHTNESS|up|", p("my screen is too dark"));
        assertEquals("MAP_SEARCH|dir:office|", p("i am leaving for work"));
        assertEquals("CALENDAR|today|", p("plan my day"));
    }

    @Test public void silentForTheNightAndRecording() {
        assertEquals("QUIET_FOR|silent|07:00", p("put my phone on silent for the night"));
        assertEquals("QUIET_FOR|dnd|07:00", p("dnd for the night"));
        assertEquals("WHATSAPP_CALL|dad|video", p("facetime dad"));
        assertEquals("OPEN_SCREEN|recorder|", p("start recording"));
        assertEquals("OPEN_SCREEN|screen_record|", p("start screen recording"));
    }
}
