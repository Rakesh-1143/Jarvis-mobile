package com.growthos.jarvis;

import static org.junit.Assert.*;
import org.junit.Test;

/** Hindi-English and Hindi/Telugu times of day, read on the phone without the AI. */
public class HinglishTest {
    private static void is(String said, VoiceCommand.Type type, String target, String message) {
        VoiceCommand c = VoiceCommand.parse(said);
        assertEquals(said, type, c.type);
        if (target != null) assertEquals(said, target, c.target);
        if (message != null) assertEquals(said, message, c.message);
    }

    @Test public void calls() {
        is("ravi ko call karo", VoiceCommand.Type.CALL, "ravi", null);
        is("mummy ko call karo", VoiceCommand.Type.CALL, "mummy", null);
        is("papa ko phone lagao", VoiceCommand.Type.CALL, "papa", null);
        is("usko call karo", VoiceCommand.Type.CALL, "him", null);
        is("wapas call karo", VoiceCommand.Type.CALL_BACK, null, null);
        is("ravi ko video call karo", VoiceCommand.Type.WHATSAPP_CALL, "ravi", "video");
    }

    @Test public void messagesKeepTheUsersOwnWords() {
        is("amma ko message bhejo ki main aa raha hoon", VoiceCommand.Type.SEND_MESSAGE, "amma", "main aa raha hoon");
        is("ravi ko bolo ki main late hoon", VoiceCommand.Type.SEND_MESSAGE, "ravi", "main late hoon");
        // Time words inside the message are not changed ("kal" stays "kal", "5 minute" stays as said).
        is("priya ko message bhejo ki kal 5 minute mein aa rahi hoon", VoiceCommand.Type.SEND_MESSAGE, "priya", "kal 5 minute mein aa rahi hoon");
        is("amma ko whatsapp message bhejo", VoiceCommand.Type.SEND_MESSAGE, "amma", "");
    }

    @Test public void alarmsGetTheRightHalfOfTheDay() {
        is("alarm laga do 7 baje", VoiceCommand.Type.ALARM, "07:00", null);
        is("subah 7 baje alarm lagao", VoiceCommand.Type.ALARM, "07:00", null);
        is("kal subah 7 baje ka alarm laga do", VoiceCommand.Type.ALARM, "07:00", null);
        is("subah 6:30 ka alarm lagao", VoiceCommand.Type.ALARM, "06:30", null);
        is("shaam saade 6 baje alarm lagao", VoiceCommand.Type.ALARM, "18:30", null);
        is("raat 9 baje alarm lagao", VoiceCommand.Type.ALARM, "21:00", null);
        is("raat 10 baje alarm lagao", VoiceCommand.Type.ALARM, "22:00", null);
        is("raat 12 baje alarm lagao", VoiceCommand.Type.ALARM, "00:00", null);
        is("dopahar 2 baje alarm lagao", VoiceCommand.Type.ALARM, "14:00", null);
        is("paune 7 baje alarm lagao", VoiceCommand.Type.ALARM, "06:45", null);
        is("sava 8 baje alarm laga do", VoiceCommand.Type.ALARM, "08:15", null);
        is("kal subah 6 baje mujhe utha dena", VoiceCommand.Type.ALARM, "06:00", null);
    }

    @Test public void teluguTimesOfDay() {
        is("repu udayam 7 ki alarm pettu", VoiceCommand.Type.ALARM, "07:00", null);
        is("sayantram 6 ki alarm pettu", VoiceCommand.Type.ALARM, "18:00", null);
        is("sayantram 5 gantalaki alarm pettu", VoiceCommand.Type.ALARM, "17:00", null);
        is("ratri 10 ki alarm pettu", VoiceCommand.Type.ALARM, "22:00", null);
        is("amma ki call cheyyi", VoiceCommand.Type.CALL, "amma", null);
        is("5 nimishalu timer pettu", VoiceCommand.Type.TIMER, "300", null);
    }

    @Test public void timersAndReminders() {
        is("5 minute ka timer lagao", VoiceCommand.Type.TIMER, "300", null);
        is("2 minute ka timer lagao", VoiceCommand.Type.TIMER, "120", null);
        is("aadha ghanta ka timer lagao", VoiceCommand.Type.TIMER, "1800", null);
        is("dedh ghanta ka timer lagao", VoiceCommand.Type.TIMER, "5400", null);
        is("1 ghante ka timer lagao", VoiceCommand.Type.TIMER, "3600", null);
        is("10 minute baad mujhe paani peene ki yaad dilana", VoiceCommand.Type.REMINDER, "+600", "paani peene");
        is("shaam 6 baje mujhe dawai lene ki yaad dilana", VoiceCommand.Type.REMINDER, "18:00", "dawai lene");
        is("kal subah 9 baje mujhe bill bharne ki yaad dilana", VoiceCommand.Type.REMINDER_PLAN, "tomorrow 09:00", "bill bharne");
    }

    @Test public void switchesAndSettings() {
        is("torch jalao", VoiceCommand.Type.TORCH, "on", null);
        is("torch on karo", VoiceCommand.Type.TORCH, "on", null);
        is("torch band karo", VoiceCommand.Type.TORCH, "off", null);
        is("wifi chalu karo", VoiceCommand.Type.TOGGLE, "wifi", "on");
        is("wifi band kar do", VoiceCommand.Type.TOGGLE, "wifi", "off");
        is("bluetooth on karo", VoiceCommand.Type.TOGGLE, "bluetooth", "on");
        is("hotspot band karo", VoiceCommand.Type.TOGGLE, "hotspot", "off");
        is("location chalu karo", VoiceCommand.Type.TOGGLE, "location", "on");
        is("data band karo", VoiceCommand.Type.TOGGLE, "mobile data", "off");
        is("dnd on karo", VoiceCommand.Type.DND, "on", null);
        is("volume badhao", VoiceCommand.Type.VOLUME, "up", null);
        is("awaaz kam karo", VoiceCommand.Type.VOLUME, "down", null);
        is("brightness badhao", VoiceCommand.Type.BRIGHTNESS, "up", null);
        is("brightness kam karo", VoiceCommand.Type.BRIGHTNESS, "down", null);
        is("phone silent pe rakho", VoiceCommand.Type.RINGER, "silent", null);
        is("phone vibrate pe rakho", VoiceCommand.Type.RINGER, "vibrate", null);
        is("phone lock karo", VoiceCommand.Type.LOCK, null, null);
        is("screen lock kar do", VoiceCommand.Type.LOCK, null, null);
    }

    @Test public void questionsAppsAndMusic() {
        is("time kya hua", VoiceCommand.Type.TIME, null, null);
        is("kitne baje hain", VoiceCommand.Type.TIME, null, null);
        is("aaj kya date hai", VoiceCommand.Type.DATE, null, null);
        is("battery kitni hai", VoiceCommand.Type.BATTERY, null, null);
        is("battery kitni bachi hai", VoiceCommand.Type.BATTERY, null, null);
        is("aaj mausam kaisa hai", VoiceCommand.Type.WEATHER, null, null);
        is("youtube kholo", VoiceCommand.Type.OPEN_APP, "youtube", null);
        is("instagram kholo", VoiceCommand.Type.OPEN_APP, "instagram", null);
        is("camera chalao", VoiceCommand.Type.OPEN_APP, "camera", null);
        is("believer bajao", VoiceCommand.Type.SEARCH, "youtube", "believer");
        is("arijit singh ke gaane bajao", VoiceCommand.Type.SEARCH, "youtube", "arijit singh");
        is("pizza near me dhundo", VoiceCommand.Type.SEARCH, "", "pizza near me");
        is("selfie lo", VoiceCommand.Type.PHOTO, "selfie", null);
        is("photo le lo", VoiceCommand.Type.PHOTO, "photo", null);
        is("phir se bolo", VoiceCommand.Type.REPEAT, null, null);
        is("cancel karo", VoiceCommand.Type.CANCEL, null, null);
        is("ruko", VoiceCommand.Type.CANCEL, null, null);
    }

    @Test public void englishThatLooksHindiIsNotChanged() {
        // "band" (music) and "do" are English too: whole-sentence rules only.
        is("play coldplay band", VoiceCommand.Type.SEARCH, "youtube", "coldplay band");
        is("open band", VoiceCommand.Type.OPEN_APP, "band", null);
        is("play kal ho naa ho", VoiceCommand.Type.SEARCH, "youtube", "kal ho naa ho");
        is("do it again", VoiceCommand.Type.AGAIN, null, null);
        is("set alarm for 7 am", VoiceCommand.Type.ALARM, "07:00", null);
        is("set an alarm for 6:30 pm", VoiceCommand.Type.ALARM, "18:30", null);
        is("set an alarm for 7 in the morning", VoiceCommand.Type.ALARM, "07:00", null);
        is("wake me up at 6 in the evening", VoiceCommand.Type.ALARM, "18:00", null);
        is("remind me at 9 at night to lock the door", VoiceCommand.Type.REMINDER, "21:00", "lock the door");
    }

    @Test public void timesOnly() {
        assertEquals("tomorrow 7 am alarm laga do", Hinglish.times("kal subah 7 baje alarm laga do"));
        assertEquals("6:30 pm", Hinglish.times("shaam saade 6 baje"));
        assertEquals("in 10 minutes", Hinglish.times("10 minute baad"));
        assertEquals("30 minutes", Hinglish.times("aadha ghanta"));
        assertEquals("tomorrow 7 am alarm pettu", Hinglish.times("repu udayam 7 ki alarm pettu"));
        assertEquals("7 am", Hinglish.times("7 in the morning"));
        assertEquals("tonight 9 pm", Hinglish.times("tonight at 9"));
        // "kal" with nothing to do is left alone (it can mean yesterday).
        assertEquals("kal kya hua", Hinglish.times("kal kya hua"));
    }

    @Test public void detection() {
        assertTrue(Hinglish.has("ravi ko call karo"));
        assertTrue(Hinglish.has("subah 7 baje"));
        assertFalse(Hinglish.has("call ravi"));
        assertFalse(Hinglish.has("play coldplay band"));
        assertFalse(Hinglish.has(null));
    }
}
