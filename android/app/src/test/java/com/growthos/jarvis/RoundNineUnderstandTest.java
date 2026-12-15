package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.Test;

/** Round 9: spoken commands that used to fail or go to the wrong place, heard the way phones really write them. */
public class RoundNineUnderstandTest {

    private static void is(String heard, VoiceCommand.Type type, String target) {
        VoiceCommand c = VoiceCommand.parse(heard);
        assertEquals(heard, type, c.type);
        assertEquals(heard, target, c.target);
    }

    @Test public void hesitationsAndWakeWordsAreDropped() {
        is("um open camera", VoiceCommand.Type.OPEN_APP, "camera");
        is("jarvis um open youtube", VoiceCommand.Type.OPEN_APP, "youtube");
        is("uh what's the time", VoiceCommand.Type.TIME, "");
        is("ok jarvis open settings", VoiceCommand.Type.OPEN_APP, "settings");
        is("please jarvis open youtube", VoiceCommand.Type.OPEN_APP, "youtube");
        is("jarvis jarvis open youtube", VoiceCommand.Type.OPEN_APP, "youtube");
        is("okay google open youtube", VoiceCommand.Type.OPEN_APP, "youtube");
        is("so open youtube", VoiceCommand.Type.OPEN_APP, "youtube");
        is("okay so set an alarm for 6", VoiceCommand.Type.ALARM, "06:00");
        is("jarvis, please, could you open youtube?", VoiceCommand.Type.OPEN_APP, "youtube");
        // A message keeps its own words, minus the hesitation.
        VoiceCommand m = VoiceCommand.parse("send a message to ravi saying um i'm late");
        assertEquals(VoiceCommand.Type.SEND_MESSAGE, m.type);
        assertEquals("i'm late", m.message);
    }

    @Test public void tidyKeepsNumbersAndEndings() {
        assertEquals("pay 99.50 rupees", HeardCleanup.tidy("Pay 99.50 rupees."));
        assertEquals("set an alarm for 6:30 pm", HeardCleanup.tidy("Set an alarm for 6:30 p.m."));
        assertEquals("wake me up at 7 am", HeardCleanup.tidy("Wake me at 7 a. m."));
        assertEquals("", HeardCleanup.tidy(null));
        // "stop jarvis" still ends the conversation after tidying
        assertTrue(VoiceCommand.isEndSession(HeardCleanup.tidy("OK Jarvis, stop.")));
    }

    @Test public void amPmWithDotsSetsTheAlarm() {
        is("set an alarm for six thirty a.m.", VoiceCommand.Type.ALARM, "06:30");
        is("set an alarm for 6:30 p.m.", VoiceCommand.Type.ALARM, "18:30");
        is("set an alarm for 6.30 p.m.", VoiceCommand.Type.ALARM, "18:30");
        is("wake me up at 7 a.m. tomorrow", VoiceCommand.Type.ALARM, "07:00");
        is("remind me at 5 p.m. to call mom", VoiceCommand.Type.REMINDER, "17:00");
    }

    @Test public void clockIdiomsAndPartsOfTheDay() {
        is("set an alarm for 10 to 7", VoiceCommand.Type.ALARM, "06:50");
        is("set an alarm for twenty past six", VoiceCommand.Type.ALARM, "06:20");
        is("wake me up at five past 6", VoiceCommand.Type.ALARM, "06:05");
        is("set an alarm for 7 tonight", VoiceCommand.Type.ALARM, "19:00");
        is("set alarm for 6:30 tomorrow morning", VoiceCommand.Type.ALARM, "06:30");
        is("set an alarm for midnight", VoiceCommand.Type.ALARM, "00:00");
        is("wake me up at noon", VoiceCommand.Type.ALARM, "12:00");
        // Maths is not a clock, and a message's words are not changed.
        assertEquals("what is 10 to 7", Spoken.minutesPastTo("what is 10 to 7"));
        assertEquals("meet me at 7 tonight", VoiceCommand.parse("send message to ravi saying meet me at 7 tonight").message);
    }

    @Test public void alarmAndTimerWordings() {
        is("wake me at 6", VoiceCommand.Type.ALARM, "06:00");
        is("set my alarm for 6", VoiceCommand.Type.ALARM, "06:00");
        is("set alarm on 6 am", VoiceCommand.Type.ALARM, "06:00");
        is("wake me up tomorrow morning at 6", VoiceCommand.Type.ALARM, "06:00");
        is("set a timer for a minute and a half", VoiceCommand.Type.TIMER, "90");
        is("set timer for one and a half minutes", VoiceCommand.Type.TIMER, "90");
        is("set a timer for two and a half hours", VoiceCommand.Type.TIMER, String.valueOf(150 * 60));
        is("alright open youtube", VoiceCommand.Type.OPEN_APP, "youtube");
    }

    @Test public void volumeWordings() {
        is("turn down the volume", VoiceCommand.Type.VOLUME, "down");
        is("volume 50", VoiceCommand.Type.VOLUME_SET, "50");
        is("volume to 30 percent", VoiceCommand.Type.VOLUME_SET, "30");
        is("put the volume at 80", VoiceCommand.Type.VOLUME_SET, "80");
        is("increase volume to 70", VoiceCommand.Type.VOLUME_SET, "70");
        is("decrease the volume by a little", VoiceCommand.Type.VOLUME, "down");
        is("set volume to max", VoiceCommand.Type.VOLUME, "max");
        is("set volume to zero", VoiceCommand.Type.VOLUME_SET, "0");
        is("unmute the phone", VoiceCommand.Type.VOLUME, "unmute");
        assertEquals(null, SpokenDevice.parse("volume 500"));
    }

    @Test public void torchBrightnessAndSettings() {
        is("put the torch on", VoiceCommand.Type.TORCH, "on");
        is("light on", VoiceCommand.Type.TORCH, "on");
        is("phone light off", VoiceCommand.Type.TORCH, "off");
        is("turn the brightness up", VoiceCommand.Type.BRIGHTNESS, "up");
        is("connect to wifi", VoiceCommand.Type.SETTINGS, "wifi");
        is("connect to bluetooth", VoiceCommand.Type.SETTINGS, "bluetooth");
        is("connect to wi-fi", VoiceCommand.Type.SETTINGS, "wifi");
        is("make a call to ravi", VoiceCommand.Type.CALL, "ravi");
        VoiceCommand m = VoiceCommand.parse("message ravi i'm late");
        assertEquals(VoiceCommand.Type.SEND_MESSAGE, m.type);
        assertEquals("ravi", m.target);
        assertEquals("i'm late", m.message);
    }

    @Test public void appsByOtherNames() {
        is("open what's app", VoiceCommand.Type.OPEN_APP, "whatsapp");
        is("go to youtube", VoiceCommand.Type.OPEN_APP, "youtube");
        is("take me to the airport", VoiceCommand.Type.NAVIGATE, "the airport");
        assertFalse(AppMatcher.isKnownApp("bed"));
        List<AppMatcher.App> apps = new ArrayList<>();
        apps.add(new AppMatcher.App("WhatsApp", "com.whatsapp"));
        apps.add(new AppMatcher.App("YouTube", "com.google.android.youtube"));
        apps.add(new AppMatcher.App("YT Music", "com.google.android.apps.youtube.music"));
        apps.add(new AppMatcher.App("Google Pay", "com.google.android.apps.nbu.paisa.user"));
        apps.add(new AppMatcher.App("PhonePe", "com.phonepe.app"));
        assertEquals("Google Pay", AppMatcher.match("g pay", apps).label);
        assertEquals("Google Pay", AppMatcher.match("gpay", apps).label);
        assertEquals("YouTube", AppMatcher.match("yt", apps).label);
        assertEquals("WhatsApp", AppMatcher.match("wats app", apps).label);
        assertEquals("PhonePe", AppMatcher.match("phone pe", apps).label);
        List<AppMatcher.App> gpay = new ArrayList<>();
        gpay.add(new AppMatcher.App("GPay", "com.google.android.apps.nbu.paisa.user"));
        assertEquals("GPay", AppMatcher.match("google pay", gpay).label);
    }

    @Test public void hinglishAndTeluguMixes() {
        is("alarm 6 baje laga do", VoiceCommand.Type.ALARM, "06:00");
        is("dhai baje alarm lagao", VoiceCommand.Type.ALARM, "02:30");
        is("saade paanch baje ka alarm", VoiceCommand.Type.ALARM, "05:30");
        is("mujhe 6 baje utha dena", VoiceCommand.Type.ALARM, "06:00");
        is("volume 50 percent karo", VoiceCommand.Type.VOLUME_SET, "50");
        is("volume full karo", VoiceCommand.Type.VOLUME, "max");
        is("mute karo", VoiceCommand.Type.VOLUME, "mute");
        is("torch bujha do", VoiceCommand.Type.TORCH, "off");
        is("flash on karo", VoiceCommand.Type.TORCH, "on");
        is("spotify pe kesariya bajao", VoiceCommand.Type.SEARCH, "spotify");
        is("youtube par arijit singh ke gaane bajao", VoiceCommand.Type.SEARCH, "youtube");
        assertEquals("arijit singh songs", VoiceCommand.parse("youtube par arijit singh ke gaane bajao").message);
        is("spotify lo arijit songs pettu", VoiceCommand.Type.SEARCH, "spotify");
        is("volume 50 ki pettu", VoiceCommand.Type.VOLUME_SET, "50");
        is("volume konchem penchu", VoiceCommand.Type.VOLUME, "up");
        is("brightness konchem thagginchu", VoiceCommand.Type.BRIGHTNESS, "down");
        is("volume thoda badhao", VoiceCommand.Type.VOLUME, "up");
        is("thoda volume kam karo", VoiceCommand.Type.VOLUME, "down");
        VoiceCommand r = VoiceCommand.parse("5 minute baad yaad dilana paani peena");
        assertEquals(VoiceCommand.Type.REMINDER, r.type);
        assertEquals("paani peena", r.message);
    }

    // Review fixes: a message's own words are never rewritten, and number ranges stay numbers.
    @Test public void messageWordsAreNotRewrittenAsCommands() {
        assertEquals("send a message to ravi saying connect to wifi", HeardCleanup.tidy("send a message to ravi saying connect to wifi"));
        assertEquals("text ravi saying please make a call to mom", HeardCleanup.tidy("text ravi saying please make a call to mom"));
        assertEquals("tell amma to make a call to ravi", HeardCleanup.tidy("tell amma to make a call to ravi"));
        VoiceCommand c = VoiceCommand.parse("send a message to ravi saying connect to wifi");
        assertEquals(VoiceCommand.Type.SEND_MESSAGE, c.type);
        assertEquals("connect to wifi", c.message);
        // The commands themselves still work.
        assertEquals("open wifi settings", HeardCleanup.tidy("connect to wifi"));
        assertEquals("call ravi", HeardCleanup.tidy("make a call to ravi"));
    }

    @Test public void numberRangesAreNotClockTimes() {
        assertEquals("search hotels for 2 to 4 people", Spoken.numbers("search hotels for 2 to 4 people"));
        assertEquals("remind me for 2 to 3 days", Spoken.numbers("remind me for 2 to 3 days"));
        assertEquals("set volume up 5 to 10 percent", Spoken.numbers("set volume up 5 to 10 percent"));
        assertEquals("alarm for 6:50", Spoken.numbers("alarm for 10 to 7"));
        assertEquals("wake me up at 5:40 tomorrow", Spoken.numbers("wake me up at 20 to 6 tomorrow"));
    }

    @Test public void namesAndWordsAreNotEatenAsFiller() {
        assertEquals("text uma i'm late", HeardCleanup.tidy("text uma i'm late"));
        assertEquals("call hema", HeardCleanup.tidy("call hema"));
        assertEquals("hum log chalein", HeardCleanup.tidy("hum log chalein"));
        assertEquals("call uma", HeardCleanup.tidy("call umm uma"));
    }

    @Test public void aCountBeforeTonightIsNotATime() {
        assertEquals("remind me to take 2 tonight", HeardCleanup.tidy("remind me to take 2 tonight"));
        assertEquals("remind me to buy 2 tomorrow morning", HeardCleanup.tidy("remind me to buy 2 tomorrow morning"));
        assertEquals("set an alarm for 7 pm", HeardCleanup.tidy("set an alarm for 7 tonight"));
        assertEquals("wake me up at 5 am tomorrow", HeardCleanup.tidy("wake me up at 5 tomorrow morning"));
        assertEquals("remind me to call amma at 7 pm", HeardCleanup.tidy("remind me to call amma at 7 tonight"));
        VoiceCommand c = VoiceCommand.parse("set an alarm for 12:30 tonight");
        assertEquals(VoiceCommand.Type.ALARM, c.type);
        assertEquals("00:30", c.target);
    }
}
