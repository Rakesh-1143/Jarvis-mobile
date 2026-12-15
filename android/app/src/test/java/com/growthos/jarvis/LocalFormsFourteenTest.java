package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** Hindi and Telugu ways of asking for the newer phone features. */
public class LocalFormsFourteenTest {
    private static String p(String s) {
        VoiceCommand v = VoiceCommand.parse(s);
        return v.type + "|" + v.target + "|" + v.message;
    }

    @Test public void skyAsksInHindiAndTelugu() {
        assertEquals("INFO|moto14:sky|sunset|0|", p("suraj kab dhalega"));
        assertEquals("INFO|moto14:sky|sunset|0|", p("sunset kab hai"));
        assertEquals("INFO|moto14:sky|aqi|0|", p("pollution kitna hai"));
        assertEquals("INFO|moto14:sky|aqi|0|", p("aaj hawa kaisi hai"));
        assertEquals("INFO|moto14:sky|week|0|", p("is hafte ka mausam"));
        assertEquals("INFO|moto14:sky|weekend|0|", p("weekend ka mausam kaisa rahega"));
        assertEquals("INFO|moto14:sky|week|0|", p("ee vaaram weather ela undi"));
    }

    @Test public void cameraTimerAndPhoneAsks() {
        assertEquals("INFO|moto14:timedphoto|selfie|5", p("selfie lo 5 second baad"));
        assertEquals("TIMER|600|", p("anda ubalne ka timer"));
        assertEquals("INFO|moto14:page|secure", p("mera phone safe hai kya"));
        assertEquals("INFO|moto14:page|longshot", p("lamba screenshot lo"));
    }

    @Test public void troubleFoodFestivalsAndFocusInHindiAndTelugu() {
        assertEquals("INFO|moto14:fix|internet", p("internet slow hai"));
        assertEquals("INFO|moto14:fix|bluetooth", p("bluetooth connect nahi ho raha"));
        assertEquals("INFO|moto14:fix|charging", p("phone charge nahi ho raha"));
        assertEquals("INFO|moto14:food|food", p("khana mangao"));
        assertEquals("INFO|moto14:fest|Diwali", p("diwali kitne din baad hai"));
        assertEquals("QUIET_FOR|dnd|+60", p("mujhe padhai karni hai"));
        assertEquals("BRIGHTNESS|up|", p("screen bahut dark hai"));
        assertEquals("INFO|moto14:page|calls", p("unknown numbers block karo"));
    }
}
