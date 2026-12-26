package com.growthos.jarvis;

import static org.junit.Assert.*;
import org.junit.Test;

/** For which buttons the video is touched first, and what counts as a video. */
public class PlayerControlsTest {
    @Test public void buttonsAPlayerHides() {
        for (String s : new String[] {"full screen", "fullscreen", "exit full screen", "subtitles", "captions", "the captions button", "quality", "playback speed", "minimise", "more options"}) assertTrue(s, PlayerControls.hides(s));
        for (String s : new String[] {"like", "subscribe", "comments", "send", "pay", "skip ad", "home", "", null}) assertFalse(String.valueOf(s), PlayerControls.hides(s));
    }

    /** Nothing is waited for when there is no screen to look at, or for a button that isn't an ad's. */
    @Test public void onlyAnAdsButtonIsWaitedFor() {
        assertFalse(PlayerControls.later(null, "skip", 1, () -> fail("nothing to wait for")));
        assertFalse(PlayerControls.later(null, "like", 1, () -> fail("nothing to wait for")));
        assertFalse(PlayerControls.noSkip("skip", 1));
    }

    @Test public void videosByTheirNames() {
        assertTrue(PlayerControls.player("com.google.android.youtube:id/watch_player", null, "android.view.ViewGroup"));
        assertTrue(PlayerControls.player("in.startv.hotstar:id/player_view", null, "android.widget.FrameLayout"));
        assertTrue(PlayerControls.player(null, "Video player", "android.view.ViewGroup"));
        assertTrue(PlayerControls.player(null, null, "android.view.SurfaceView"));
        assertFalse(PlayerControls.player("com.google.android.youtube:id/results", null, "android.view.ViewGroup"));
        assertFalse(PlayerControls.player("com.spotify.music:id/player_controls_background", "Now playing", "android.view.View"));
        assertFalse(PlayerControls.player(null, null, null));
    }
}
