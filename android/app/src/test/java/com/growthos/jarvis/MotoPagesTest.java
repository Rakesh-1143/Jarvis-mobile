package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class MotoPagesTest {
    private static String p(String s) {
        VoiceCommand v = VoiceCommand.parse(s);
        return v.type + "|" + v.target + "|" + v.message;
    }

    @Test public void motorolaFeaturesGoToTheMotoApp() {
        assertEquals("INFO|moto14:page|moto|attentive display", p("turn on attentive display"));
        assertEquals("INFO|moto14:page|moto|attentive display", p("keep the screen on while i look at it"));
        assertEquals("INFO|moto14:page|moto|power touch", p("turn on power touch"));
        assertEquals("INFO|moto14:page|moto|game mode", p("turn on gaming mode"));
        assertEquals("INFO|moto14:page|moto|three finger screenshot", p("turn on 3 finger screenshot"));
        assertEquals("SCREENSHOT||", p("three finger screenshot"));
        assertEquals("Boss, Power touch is in the Moto app, under Gestures. Switch it on there.", PhonePages.motoWords("power touch", true));
        assertEquals("Boss, Attentive display is a phone setting apps can't switch. Look for it in Settings, under Display.", PhonePages.motoWords("attentive display", false));
    }

    @Test public void soundNetworkAndLockPages() {
        assertEquals("INFO|moto14:page|sound", p("turn off keyboard sound"));
        assertEquals("INFO|moto14:page|network", p("switch to 5g"));
        assertEquals("INFO|moto14:page|network", p("switch sim for data"));
        assertEquals("INFO|moto14:page|network", p("turn on wifi calling"));
        assertEquals("INFO|moto14:page|smartlock", p("turn on smart lock"));
        assertEquals("INFO|moto14:page|bedtime", p("set a bedtime"));
        assertEquals("DND|on|", p("turn on bedtime mode"));
        assertEquals("RINGER|vibrate|", p("make my phone vibrate only"));
        assertEquals("OPEN_APP|google lens|", p("what is this plant"));
    }

    @Test public void castAndAccessibility() {
        assertEquals("INFO|moto14:page|cast", p("cast my screen to tv"));
        assertEquals("INFO|moto14:page|cast", p("connect to tv"));
        assertEquals("INFO|moto14:page|cast", p("turn on ready for"));
        assertEquals("INFO|moto14:page|cast", p("play youtube on tv"));
        assertEquals("SHARE_SCREEN||", p("share my screen"));
        assertEquals("SHARE_SCREEN|ravi|", p("share this screen with ravi"));
        assertEquals("INFO|moto14:page|access", p("turn on talkback"));
        assertEquals("INFO|moto14:page|access", p("color inversion"));
        assertEquals("BRIGHTNESS|max|", p("increase the brightness to max"));
    }
}
