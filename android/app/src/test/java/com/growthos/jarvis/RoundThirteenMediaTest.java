package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.view.KeyEvent;

import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.Test;

/** "Pause" and "resume" for any app that plays media, and hearing "Hey Jarvis" over a playing video. */
public class RoundThirteenMediaTest {
    private static List<String> l(String... s) { return Arrays.asList(s); }
    private static final List<String> NONE = Collections.emptyList();

    @Test public void actsOnWhatIsPlayingInAnyApp() {
        assertEquals(l("com.google.android.youtube"), MediaKeys.targets(l("com.google.android.youtube"), NONE, l("com.spotify.music", "com.google.android.youtube"), "pause"));
        assertEquals(l("com.instagram.android"), MediaKeys.targets(l("com.instagram.android"), l("com.spotify.music"), NONE, "pause"));
    }

    @Test public void appThatPausedItselfWhileJarvisListenedIsStillTheTarget() {
        assertEquals(l("in.startv.hotstar"), MediaKeys.targets(NONE, l("in.startv.hotstar"), l("com.spotify.music", "in.startv.hotstar"), "pause"));
    }

    @Test public void resumeGoesToTheMostRecentApp() {
        assertEquals(l("com.spotify.music"), MediaKeys.targets(NONE, NONE, l("com.spotify.music", "com.google.android.youtube"), "play"));
        assertTrue(MediaKeys.targets(NONE, NONE, l("com.spotify.music"), "pause").isEmpty()); // nothing playing: nothing to pause
    }

    @Test public void keysForEveryCommand() {
        assertEquals(KeyEvent.KEYCODE_MEDIA_PAUSE, MediaKeys.keyCode("pause"));
        assertEquals(KeyEvent.KEYCODE_MEDIA_PLAY, MediaKeys.keyCode("play"));
        assertEquals(KeyEvent.KEYCODE_MEDIA_NEXT, MediaKeys.keyCode("next"));
        assertEquals(KeyEvent.KEYCODE_MEDIA_PREVIOUS, MediaKeys.keyCode("previous"));
    }

    @Test public void pauseCommandsInThreeLanguages() {
        for (String s : new String[]{"pause the video", "pause", "stop the video", "video band karo", "video roko", "song band karo", "music band karo", "video aapu"})
            assertEquals(s, "MEDIA pause", VoiceCommand.parse(s).type + " " + VoiceCommand.parse(s).target);
        assertEquals("MEDIA play", VoiceCommand.parse("resume the video").type + " " + VoiceCommand.parse("resume the video").target);
    }

    @Test public void wiredIn() throws Exception {
        String run = new String(Files.readAllBytes(Paths.get("src/main/java/com/growthos/jarvis/CommandRunner.java")));
        assertTrue(run.contains("MediaKeys.send(s, what)"));
        String wake = new String(Files.readAllBytes(Paths.get("src/main/java/com/growthos/jarvis/WakeWordService.java")));
        assertTrue(wake.contains("MediaKeys.noteWake(this); sound.duck(true);"));
        assertTrue(wake.contains("mode == Mode.WAITING && !musicOn)")); // speech models kept while something plays
    }
}
