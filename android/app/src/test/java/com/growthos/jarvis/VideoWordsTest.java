package com.growthos.jarvis;

import static org.junit.Assert.*;
import java.util.Arrays;
import org.junit.Test;

/** Words about the video or song that is on, in English, Hindi and Telugu. */
public class VideoWordsTest {
    private static String said(String s) { VoiceCommand c = VoiceCommand.parse(s); return (c.type + " " + c.target).trim(); }

    private static void all(String want, String... said) { for (String s : said) assertEquals(s, want, said(s)); }

    /** The app's own mute button first; where there is none, the phone's sound. */
    @Test public void itsSoundIsThePhonesSound() {
        all("TAP mute", "mute the video", "mute this video", "mute youtube", "mute this reel");
        all("TAP unmute", "unmute the video", "unmute this movie");
        assertEquals("mute", VideoWords.sound("Mute the video").target);
        assertEquals(VoiceCommand.Type.VOLUME, VideoWords.sound("mute youtube").type);
        assertEquals("unmute", VideoWords.sound("unmute this reel").target);
        for (String s : new String[] {"mute this chat", "mute my mic", "mute the group", "tap mute", ""}) assertNull(s, VideoWords.sound(s));
        all("MEDIA pause", "mute the music", "mute this song");
    }

    /** "Close the video" said that no app is called "video". */
    @Test public void closing() {
        assertEquals(Arrays.asList("pause the video", "go back"), MultiTask.parts("close the video"));
        assertEquals(Arrays.asList("pause the video", "go back"), MultiTask.parts("Hey Jarvis, close this video."));
        all("MEDIA pause", "close the song");
        all("BACK", "minimise the video", "minimize this video", "video ko chhota karo");
        all("CLOSE_APP youtube", "close youtube");
    }

    /** "Video ko play karo" searched YouTube for "video ko". */
    @Test public void onAndOff() {
        all("MEDIA pause", "video ko pause karo", "video ko band karo", "video ko roko", "video aapu", "video aapeyyi", "paata aapeyyi", "video ni pause cheyyi", "gaana band karo", "pause the video");
        all("PLAY_ITEM 1", "video play cheyi"); // the one in the list on the screen, a rule of its own
        all("MEDIA play", "video play karo", "video ko play karo", "video resume karo", "video malli play cheyyi", "gaana play karo");
    }

    @Test public void forwardAndBack() {
        all("MEDIA forward", "thoda aage karo", "aage badhao", "video ko aage badhao", "10 seconds mundhuku", "konchem mundhuku", "10 second aage karo", "video mundhuku jarupu");
        all("MEDIA rewind", "thoda peeche karo", "video peeche karo", "10 second peeche karo", "venakki jarupu");
        all("BACK", "venakki vellu", "peeche jao", "wapas jao"); // the screen before this one, not the video's last seconds
        assertNull(VideoWords.command("aage"));
        assertNull(VideoWords.command("aage jao"));
    }

    @Test public void buttonsOfTheVideo() {
        all("TAP subtitles", "subtitles pettu", "subtitle on karo", "captions off karo", "turn on subtitles");
        all("TAP subscribe", "channel subscribe karo", "channel ko subscribe karo");
    }
}
