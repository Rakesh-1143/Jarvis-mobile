package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Round 11 new everyday features: what song is this, half volume / brightness, read my last notification. */
public class RoundElevenMoreFeaturesTest {

    private static void routes(String said, VoiceCommand.Type type, String target) {
        VoiceCommand c = VoiceCommand.parse(said);
        assertEquals(said, type, c.type);
        assertEquals(said, target, c.target);
    }

    @Test public void whatSongIsThisInEnglishHindiAndTelugu() {
        for (String s : new String[]{"what song is this", "which song is this", "what song is playing", "what's playing", "what is playing right now",
                "what am i listening to", "who sings this song", "song name", "what is the name of this song", "current song",
                "kaunsa gaana chal raha hai", "ye kaun sa gana hai", "konsa song baj raha hai", "gaane ka naam kya hai",
                "ee pata enti", "ee song peru enti"}) {
            assertTrue(s, NowPlaying.asks(s));
            routes(s, VoiceCommand.Type.INFO, "now_playing");
        }
    }

    @Test public void songQuestionNeverSwallowsOtherCommands() {
        for (String s : new String[]{"play this song", "what time is it", "play kaunsa gaana", "song", "what is this", "repeat this song", "shuffle music"})
            assertFalse(s, NowPlaying.asks(s));
        assertEquals(VoiceCommand.Type.INFO, VoiceCommand.parse("repeat this song").type);
        assertEquals("repeat_song:one", VoiceCommand.parse("repeat this song").target);
    }

    @Test public void songWords() {
        assertEquals("Boss, this is Kesariya by Arijit Singh on Spotify.", NowPlaying.words("Kesariya", "Arijit Singh", "Spotify", true, true));
        assertEquals("Boss, this is Kesariya on Spotify.", NowPlaying.words("Kesariya", "", "Spotify", true, true));
        assertEquals("Boss, this is Kesariya.", NowPlaying.words("Kesariya", null, null, true, true));
        assertTrue(NowPlaying.words("", "x", "YouTube Music", true, true).contains("doesn't say its name"));
        assertEquals("Boss, nothing is playing right now.", NowPlaying.words(null, null, null, false, true));
        assertTrue(NowPlaying.words(null, null, null, false, false).contains("notification access"));
    }

    @Test public void halfVolumeAndBrightness() {
        for (String s : new String[]{"half volume", "set volume to half", "volume half", "set the volume to half", "volume aadha karo", "awaaz aadhi kar do", "volume half kar do"})
            routes(s, VoiceCommand.Type.VOLUME_SET, "50");
        for (String s : new String[]{"half brightness", "brightness half", "set brightness to half", "brightness aadhi karo"})
            routes(s, VoiceCommand.Type.BRIGHTNESS, "set:50");
        // percents still work as before
        routes("set volume to 30 percent", VoiceCommand.Type.VOLUME_SET, "30");
        routes("brightness 30 percent", VoiceCommand.Type.BRIGHTNESS, "set:30");
    }

    @Test public void lastNotification() {
        for (String s : new String[]{"read my last notification", "what was my last notification", "last notification", "read the latest notification",
                "what was that notification", "last notification kya tha", "last notification padho", "aakhri notification kya tha", "what was the last notification"}) {
            VoiceCommand c = VoiceCommand.parse(s);
            assertEquals(s, VoiceCommand.Type.READ_NOTIFICATIONS, c.type);
            assertEquals(s, "last", c.message);
        }
        // the plain read-all command keeps its meaning
        assertEquals("", VoiceCommand.parse("read my notifications").message);
    }

    private static java.nio.file.Path src() {
        java.nio.file.Path p = java.nio.file.Paths.get("android/app/src/main/java/com/growthos/jarvis/NowPlaying.java");
        return java.nio.file.Files.exists(p) ? p : java.nio.file.Paths.get("src/main/java/com/growthos/jarvis/NowPlaying.java");
    }

    @Test public void featuresNeverCallSendOrPay() throws Exception {
        String src = new String(java.nio.file.Files.readAllBytes(src()), "UTF-8");
        for (String bad : new String[]{"ACTION_CALL", "sendTextMessage", "SmsManager", "ACTION_SEND", "upi:"}) assertFalse(bad, src.contains(bad));
        assertTrue(src.length() > 0);
    }

    @Test public void pausedSongIsNotCalledPlaying() {
        assertEquals("Nothing is playing right now, Boss. The last song was Kesariya by Arijit Singh on Spotify.", NowPlaying.lastWords("Kesariya", "Arijit Singh", "Spotify", true));
        assertEquals("Nothing is playing right now, Boss. The last song was Kesariya.", NowPlaying.lastWords("Kesariya", null, null, true));
        assertEquals("Boss, nothing is playing right now.", NowPlaying.lastWords("", "x", "Spotify", true));
        assertTrue(NowPlaying.lastWords("Kesariya", "x", "y", false).contains("notification access"));
    }

    @Test public void kyaGaanaHaiIsPraiseNotAQuestion() {
        assertFalse(NowPlaying.asks("kya gaana hai"));
        assertFalse(NowPlaying.asks("kya song hai"));
        assertTrue(NowPlaying.asks("kaunsa gaana hai"));
    }
}
