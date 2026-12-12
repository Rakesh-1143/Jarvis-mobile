package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Round 10: everyday spoken commands that used to come back unknown or do the wrong thing. */
public class RoundTenCommandsTest {

    private static void is(String said, VoiceCommand.Type type, String target) {
        VoiceCommand c = VoiceCommand.parse(said);
        assertEquals(said, type, c.type);
        if (target != null) assertEquals(said, target, c.target);
    }

    private static void is(String said, VoiceCommand.Type type, String target, String message) {
        is(said, type, target);
        assertEquals(said, message, VoiceCommand.parse(said).message);
    }

    @Test public void musicControlsInEnglish() {
        is("play previous track", VoiceCommand.Type.MEDIA, "previous");
        is("previous track", VoiceCommand.Type.MEDIA, "previous");
        is("back to previous song", VoiceCommand.Type.MEDIA, "previous");
        is("play next track", VoiceCommand.Type.MEDIA, "next");
        is("skip to the next song", VoiceCommand.Type.MEDIA, "next");
        is("unpause", VoiceCommand.Type.MEDIA, "play");
        is("start the music", VoiceCommand.Type.MEDIA, "play");
        is("play the music again", VoiceCommand.Type.MEDIA, "play");
        is("play something", VoiceCommand.Type.MEDIA, "play");
        // Still work as before
        is("pause the music", VoiceCommand.Type.MEDIA, "pause");
        is("next song", VoiceCommand.Type.MEDIA, "next");
        is("resume", VoiceCommand.Type.MEDIA, "play");
    }

    @Test public void musicControlsInHindiAndTelugu() {
        is("gaana band karo", VoiceCommand.Type.MEDIA, "pause");
        is("gaana roko", VoiceCommand.Type.MEDIA, "pause");
        is("music band kar do", VoiceCommand.Type.MEDIA, "pause");
        is("music pause karo", VoiceCommand.Type.MEDIA, "pause");
        is("agla gaana", VoiceCommand.Type.MEDIA, "next");
        is("agla gaana chalao", VoiceCommand.Type.MEDIA, "next");
        is("next song chalao", VoiceCommand.Type.MEDIA, "next");
        is("song next karo", VoiceCommand.Type.MEDIA, "next");
        is("pichla gaana", VoiceCommand.Type.MEDIA, "previous");
        is("gaana bajao", VoiceCommand.Type.MEDIA, "play");
        is("gaana chalao", VoiceCommand.Type.MEDIA, "play");
        is("music chalao", VoiceCommand.Type.MEDIA, "play");
        is("pata marchu", VoiceCommand.Type.MEDIA, "next");
        // The Gaana app still opens when it is asked for as an app
        is("gaana app kholo", VoiceCommand.Type.OPEN_APP, "gaana");
        is("open gaana app", VoiceCommand.Type.OPEN_APP, "gaana");
        is("arijit singh ke gaane bajao", VoiceCommand.Type.SEARCH, "youtube");
    }

    @Test public void volumeWordings() {
        is("turn it down", VoiceCommand.Type.VOLUME, "down");
        is("turn the music down", VoiceCommand.Type.VOLUME, "down");
        is("increase the music volume", VoiceCommand.Type.VOLUME, "up");
        is("increase volume to max", VoiceCommand.Type.VOLUME, "max");
        is("turn it up", VoiceCommand.Type.VOLUME, "up");
    }

    @Test public void callBackAndCalls() {
        is("call back the last caller", VoiceCommand.Type.CALL_BACK, "");
        is("call back the last number", VoiceCommand.Type.CALL_BACK, "");
        is("call the last person who called", VoiceCommand.Type.CALL_BACK, "");
        is("call last dialed number", VoiceCommand.Type.CALL_BACK, "");
        is("redial the last number", VoiceCommand.Type.CALL_BACK, "");
        is("return the missed call", VoiceCommand.Type.CALL_BACK, "");
        is("redial", VoiceCommand.Type.CALL_BACK, "");
        is("call amma and put it on speaker", VoiceCommand.Type.CALL, "amma");
        is("call amma on her mobile", VoiceCommand.Type.CALL, "amma");
        is("call amma on speaker", VoiceCommand.Type.CALL, "amma");
        is("start a video call with amma", VoiceCommand.Type.WHATSAPP_CALL, "amma", "video");
        is("ravi ki call chey speaker lo", VoiceCommand.Type.CALL, "ravi");
        is("amma ki call cheyyi", VoiceCommand.Type.CALL, "amma");
        is("call ravi", VoiceCommand.Type.CALL, "ravi");
    }

    @Test public void ringerWordsAreNeverACall() {
        is("phone ko silent karo", VoiceCommand.Type.RINGER, "silent");
        is("phone silent cheyyi", VoiceCommand.Type.RINGER, "silent");
        is("silent lo pettu", VoiceCommand.Type.RINGER, "silent");
        is("vibrate lo pettu", VoiceCommand.Type.RINGER, "vibrate");
        is("silent pe daal do", VoiceCommand.Type.RINGER, "silent");
        is("vibrate pe daal do", VoiceCommand.Type.RINGER, "vibrate");
        is("switch to vibrate", VoiceCommand.Type.RINGER, "vibrate");
        is("switch to silent mode", VoiceCommand.Type.RINGER, "silent");
        is("switch to normal mode", VoiceCommand.Type.RINGER, "normal");
        is("ringer on", VoiceCommand.Type.RINGER, "normal");
        is("silent off", VoiceCommand.Type.RINGER, "normal");
        is("put phone on do not disturb", VoiceCommand.Type.DND, "on");
        // A timed quiet still keeps its length
        is("silent for 2 hours", VoiceCommand.Type.QUIET_FOR, null);
    }

    @Test public void cameraAndScreenshots() {
        is("open camera and take a photo", VoiceCommand.Type.PHOTO, "photo");
        is("open camera and click a photo", VoiceCommand.Type.PHOTO, "photo");
        is("open camera and take a selfie", VoiceCommand.Type.PHOTO, "selfie");
        is("take a photo with the front camera", VoiceCommand.Type.PHOTO, "selfie");
        is("open the camera and record a video", VoiceCommand.Type.VIDEO, "back");
        is("video record cheyyi", VoiceCommand.Type.VIDEO, "back");
        is("screenshot lo", VoiceCommand.Type.SCREENSHOT, "");
        is("screenshot le lo", VoiceCommand.Type.SCREENSHOT, "");
        is("screenshot lelo", VoiceCommand.Type.SCREENSHOT, "");
        is("screenshot khicho", VoiceCommand.Type.SCREENSHOT, "");
        is("capture the screen", VoiceCommand.Type.SCREENSHOT, "");
        is("take a selfie", VoiceCommand.Type.PHOTO, "selfie");
        is("open the camera", VoiceCommand.Type.OPEN_APP, "the camera");
    }

    @Test public void directionsAndBack() {
        is("get directions to charminar", VoiceCommand.Type.NAVIGATE, "charminar");
        is("start navigation to home", VoiceCommand.Type.NAVIGATE, "home");
        is("navigate cheyyi charminar ki", VoiceCommand.Type.NAVIGATE, "charminar");
        is("take me back", VoiceCommand.Type.BACK, "");
        is("take me home", VoiceCommand.Type.NAVIGATE, "home");
        is("navigate to the airport", VoiceCommand.Type.NAVIGATE, "the airport");
    }

    @Test public void dateBatteryAndData() {
        is("aaj kaun sa din hai", VoiceCommand.Type.DATE, "");
        is("aaj kaunsa din hai", VoiceCommand.Type.DATE, "");
        is("aaj ki date kya hai", VoiceCommand.Type.DATE, "");
        is("aaj ki tareekh kya hai", VoiceCommand.Type.DATE, "");
        is("date enti", VoiceCommand.Type.DATE, "");
        is("what is today", VoiceCommand.Type.DATE, "");
        is("is my phone charging", VoiceCommand.Type.BATTERY, "");
        is("is the phone charged", VoiceCommand.Type.BATTERY, "");
        is("battery kitna hai", VoiceCommand.Type.BATTERY, "");
        is("turn on data", VoiceCommand.Type.TOGGLE, "mobile data", "on");
        is("data on cheyyi", VoiceCommand.Type.TOGGLE, "mobile data", "on");
        is("net on karo", VoiceCommand.Type.TOGGLE, "mobile data", "on");
        is("net band karo", VoiceCommand.Type.TOGGLE, "mobile data", "off");
    }

    @Test public void messagesAndPhotos() {
        is("who messaged me", VoiceCommand.Type.READ_NOTIFICATIONS, "");
        is("read my sms", VoiceCommand.Type.READ_NOTIFICATIONS, "sms");
        is("whatsapp lo ravi ki hi pampu", VoiceCommand.Type.SEND_MESSAGE, "ravi", "hi");
        is("show me my photos", VoiceCommand.Type.OPEN_APP, "photos");
        is("reply to ravi saying ok", VoiceCommand.Type.SEND_MESSAGE, "ravi", "ok");
    }

    @Test public void moreEverydayWordings() {
        is("mute the music", VoiceCommand.Type.MEDIA, "pause");
        is("turn off the music", VoiceCommand.Type.MEDIA, "pause");
        is("music off", VoiceCommand.Type.MEDIA, "pause");
        is("take a quick photo", VoiceCommand.Type.PHOTO, "photo");
        is("what month is it", VoiceCommand.Type.DATE, "");
        is("silent", VoiceCommand.Type.RINGER, "silent");
        is("vibrate", VoiceCommand.Type.RINGER, "vibrate");
        is("lock", VoiceCommand.Type.LOCK, "");
        is("bhaiya ko whatsapp call karo", VoiceCommand.Type.WHATSAPP_CALL, "bhaiya", "voice");
        is("amma ki whatsapp lo video call cheyyi", VoiceCommand.Type.WHATSAPP_CALL, "amma", "video");
        is("last message padho", VoiceCommand.Type.READ_NOTIFICATIONS, "", "last");
        is("notification padho", VoiceCommand.Type.READ_NOTIFICATIONS, "");
        is("message padh ke sunao", VoiceCommand.Type.READ_NOTIFICATIONS, "");
        is("open maps and navigate to charminar", VoiceCommand.Type.NAVIGATE, "charminar");
        is("charminar kaise jaye", VoiceCommand.Type.NAVIGATE, "charminar");
        is("charminar ka rasta batao", VoiceCommand.Type.NAVIGATE, "charminar");
        is("airport kitni door hai", VoiceCommand.Type.MAP_SEARCH, "dir:airport");
        is("reply ok to ravi", VoiceCommand.Type.SEND_MESSAGE, "ravi", "ok");
        // A longer reply that happens to contain "to" is still a reply in the open chat.
        is("reply going to college", VoiceCommand.Type.REPLY, null);
    }

    @Test public void hindiWeatherAlarmAndDistance() {
        is("aaj ka mausam kaisa hai", VoiceCommand.Type.WEATHER, "");
        is("kal ka mausam", VoiceCommand.Type.WEATHER, "", "tomorrow");
        is("aaj 5 baje alarm lagao", VoiceCommand.Type.ALARM, "05:00");
        is("kal subah 6 baje alarm laga do", VoiceCommand.Type.ALARM, "06:00");
        is("camera on karo", VoiceCommand.Type.OPEN_APP, "camera");
        is("how far is it to charminar", VoiceCommand.Type.MAP_SEARCH, "dir:charminar");
        is("how far is hyderabad", VoiceCommand.Type.MAP_SEARCH, "dir:hyderabad");
        is("charging status", VoiceCommand.Type.BATTERY, "");
        is("what day of the week is it", VoiceCommand.Type.DATE, "");
        is("music band", VoiceCommand.Type.MEDIA, "pause");
    }

    @Test public void voiceCommandDidNotGrow() throws Exception {
        java.nio.file.Path p = java.nio.file.Paths.get("src/main/java/com/growthos/jarvis/VoiceCommand.java");
        if (!java.nio.file.Files.exists(p)) p = java.nio.file.Paths.get("android/app/src/main/java/com/growthos/jarvis/VoiceCommand.java");
        if (!java.nio.file.Files.exists(p)) return; // run from elsewhere: nothing to read
        assertEquals(true, java.nio.file.Files.readAllLines(p).size() <= 922);
    }
    @Test public void oneBareWordOnlyCountsAfterAClearHeyJarvis() {
        for (String w : new String[]{"silent", "vibrate", "lock"}) assertTrue(w, VoiceCommand.parse(w).loose);
        assertEquals(VoiceCommand.Type.RINGER, VoiceCommand.parse("silent").type);
        assertFalse(VoiceCommand.parse("switch to silent").loose);
        assertFalse(VoiceCommand.parse("phone ko silent karo").loose);
        assertFalse(VoiceCommand.parse("lock it").loose);
    }
    @Test public void wordsThatAreNoPlaceAreNoDirections() {
        for (String w : new String[]{"main kaise jaun", "ab kaise jaye", "aur kitna door hai", "abhi kitna door hai", "wo kitni door hai", "find the way to make pasta"}) {
            VoiceCommand c = VoiceCommand.parse(w);
            assertTrue(w + " -> " + c.type + " " + c.target, c.type != VoiceCommand.Type.NAVIGATE && c.type != VoiceCommand.Type.MAP_SEARCH);
        }
        is("charminar kaise jaye", VoiceCommand.Type.NAVIGATE, "charminar");
        is("get directions to charminar", VoiceCommand.Type.NAVIGATE, "charminar");
        is("show me the way to charminar", VoiceCommand.Type.NAVIGATE, "charminar");
        assertTrue(VoiceCommand.parse("airport kitni door hai").type != VoiceCommand.Type.UNKNOWN);
        // "reply later to mom" is not a message saying "later".
        assertTrue(VoiceCommand.parse("reply later to mom").type != VoiceCommand.Type.SEND_MESSAGE);
    }

    @Test public void messageNameThenWordsWithoutSaying() {
        assertEquals("message amma saying hi", HeardCleanup.tidy("whatsapp amma hi"));
        assertEquals("message ravi saying on the way", HeardCleanup.tidy("message ravi on the way"));
        assertEquals("message amma saying good morning", HeardCleanup.tidy("text amma good morning"));
        assertEquals("whatsapp ravi kumar hi", HeardCleanup.tidy("whatsapp ravi kumar hi")); // two-word name: left alone
        assertEquals("message me hi", HeardCleanup.tidy("message me hi"));
        assertEquals("message ravi saying hi there", HeardCleanup.tidy("message ravi saying hi there"));
    }
}
