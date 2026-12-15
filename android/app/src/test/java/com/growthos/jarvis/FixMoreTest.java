package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** More plain-language trouble: rotation, keyboard, notifications, call sound, an app that won't work, a stolen phone, steps. */
public class FixMoreTest {
    private static String fix(String t) { String[] r = FixIt.parse(t); return r == null ? null : r[2]; }

    @Test public void troubleKinds() {
        assertEquals("rotate", fix("my screen is not rotating"));
        assertEquals("rotate", fix("auto rotate is not working"));
        assertEquals("keyboard", fix("the keyboard is not showing"));
        assertEquals("notifications", fix("notifications are not coming"));
        assertEquals("notifications", fix("i'm not getting notifications"));
        assertEquals("calls", fix("i can't hear the caller"));
        assertEquals("calls", fix("nobody can hear me on calls"));
        assertEquals("calls", fix("they can't hear me"));
        assertEquals("stolen", fix("someone stole my phone"));
        assertEquals("stolen", fix("find my device"));
        assertEquals("stolen", fix("mera phone chori ho gaya"));
    }

    @Test public void appThatWontWork() {
        assertEquals("app:whatsapp", fix("whatsapp is not working"));
        assertEquals("app:instagram", fix("instagram keeps crashing"));
        assertEquals("app:youtube", fix("youtube nahi chal raha"));
        assertNull(fix("my brother is not working"));
        assertNull(fix("phone kaam nahi kar raha"));
        assertNull(fix("they hear me"));
    }

    @Test public void wordsSayWhatToDo() {
        assertTrue(FixIt.words("app:WhatsApp", "wifi").startsWith("Boss, this is WhatsApp's info page. Tap Force stop"));
        assertTrue(FixIt.words("app:WhatsApp", "none").endsWith("The phone has no connection right now."));
        assertTrue(FixIt.words("stolen", "").contains("android dot com slash find"));
        assertTrue(FixIt.words("rotate", "wifi").startsWith("Boss, auto-rotate"));
    }

    @Test public void lostPhoneRingsAndStepsOpenFitness() {
        assertEquals(VoiceCommand.Type.FIND_PHONE, VoiceCommand.parse("i lost my phone").type);
        assertEquals(VoiceCommand.Type.FIND_PHONE, VoiceCommand.parse("where is my phone").type);
        for (String t : new String[]{"how many steps did i walk today", "my steps today", "aaj kitne steps hue", "enni steps nadichanu"}) {
            VoiceCommand c = VoiceCommand.parse(t);
            assertEquals(t, "moto14:page", c.target);
            assertEquals(t, "steps", c.message);
        }
    }
}
