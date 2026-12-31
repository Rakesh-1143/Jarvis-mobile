package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.media.MediaMetadata;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Assume;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * On a (virtual) phone: "pause" and "resume" reach a playing app through its media session, as they would for
 * YouTube, Spotify or any other player, and a player that starts again by itself is paused again.
 * The script gives Jarvis notification access first (adb shell cmd notification allow_listener).
 */
@RunWith(AndroidJUnit4.class)
public class MediaOnPhoneTest {
    private final Context ctx = InstrumentationRegistry.getInstrumentation().getTargetContext();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final AtomicInteger pauses = new AtomicInteger(), plays = new AtomicInteger(), seeksToStart = new AtomicInteger();
    private volatile boolean restartsByItself;
    private volatile int state;
    /** Where the player was sent last (ms), and where it says it is. */
    private volatile long sentTo = -1, at;
    private MediaSession session;

    private void setState(int s) {
        state = s;
        session.setPlaybackState(new PlaybackState.Builder()
                .setActions(PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_PLAY_PAUSE | PlaybackState.ACTION_SEEK_TO)
                .setState(s, at, 1f).build());
    }

    private void onMain(Runnable r) throws InterruptedException {
        CountDownLatch done = new CountDownLatch(1);
        main.post(() -> { r.run(); done.countDown(); });
        assertTrue(done.await(5, TimeUnit.SECONDS));
    }

    @Before public void player() throws Exception {
        Assume.assumeTrue("notification access is off on this phone", JarvisNotifications.isOn(ctx));
        onMain(() -> {
            session = new MediaSession(ctx, "jarvis-test-player");
            session.setCallback(new MediaSession.Callback() {
                @Override public void onPause() {
                    pauses.incrementAndGet();
                    setState(PlaybackState.STATE_PAUSED);
                    // Like a video app that plays again when Jarvis gives its sound back.
                    if (restartsByItself && pauses.get() == 1) main.postDelayed(() -> setState(PlaybackState.STATE_PLAYING), 400);
                }
                @Override public void onPlay() { plays.incrementAndGet(); setState(PlaybackState.STATE_PLAYING); }
                @Override public void onSeekTo(long pos) { sentTo = pos; if (pos == 0) seeksToStart.incrementAndGet(); }
            }, main);
            setState(PlaybackState.STATE_PLAYING);
            session.setActive(true);
        });
        SystemClock.sleep(500);
    }

    @After public void stop() throws Exception {
        SystemClock.sleep(2500); // let any "pause again" check finish before the next test
        if (session != null) onMain(() -> session.release());
    }

    @Test public void pausePausesThePlayingApp() {
        MediaKeys.noteWake(ctx);
        main.post(() -> MediaKeys.send(ctx, "pause"));
        SystemClock.sleep(600);
        assertTrue("the player got no pause", pauses.get() >= 1);
        assertEquals(PlaybackState.STATE_PAUSED, state);
    }

    @Test public void playerThatStartsAgainIsPausedAgain() {
        restartsByItself = true;
        MediaKeys.noteWake(ctx);
        main.post(() -> MediaKeys.send(ctx, "pause"));
        SystemClock.sleep(2600);
        assertTrue("paused only " + pauses.get() + " time(s)", pauses.get() >= 2);
        assertEquals("the video kept playing", PlaybackState.STATE_PAUSED, state);
    }

    @Test public void appThatPausedItselfForJarvisIsStillTheOneToPause() throws Exception {
        MediaKeys.noteWake(ctx); // playing when "Hey Jarvis" was heard
        onMain(() -> setState(PlaybackState.STATE_PAUSED)); // paused itself while Jarvis listened
        main.post(() -> MediaKeys.send(ctx, "pause"));
        SystemClock.sleep(600);
        assertTrue(pauses.get() >= 1);
    }

    @Test public void resumePlaysIt() throws Exception {
        onMain(() -> setState(PlaybackState.STATE_PAUSED));
        MediaKeys.noteWake(ctx); // nothing playing now
        main.post(() -> MediaKeys.send(ctx, "play"));
        SystemClock.sleep(600);
        assertTrue("the player got no play", plays.get() >= 1);
        assertEquals(PlaybackState.STATE_PLAYING, state);
    }

    @Test public void restartGoesBackToTheStart() {
        MediaKeys.noteWake(ctx);
        main.post(() -> MediaKeys.send(ctx, "restart")); // "play it from the beginning"
        SystemClock.sleep(600);
        assertTrue("the player was not sent to the start", seeksToStart.get() >= 1);
        assertEquals(PlaybackState.STATE_PLAYING, state);
    }

    /** "Skip 30 seconds", "go to 5 minutes": to the second, from where the player is by then. */
    @Test public void movesByTheSecondsSaid() throws Exception {
        at = 60_000;
        onMain(() -> {
            session.setMetadata(new MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, "test video").putLong(MediaMetadata.METADATA_KEY_DURATION, 600_000).build());
            setState(PlaybackState.STATE_PLAYING);
        });
        SystemClock.sleep(1000);
        onMain(() -> Seek.move(MediaKeys.one(ctx), "+30"));
        SystemClock.sleep(500);
        assertTrue("sent to " + sentTo, sentTo >= 91_000 && sentTo < 100_000); // it played on for a second
        onMain(() -> Seek.move(MediaKeys.one(ctx), "=300"));
        SystemClock.sleep(500);
        assertEquals(300_000, sentTo);
        onMain(() -> Seek.move(MediaKeys.one(ctx), "%50"));
        SystemClock.sleep(500);
        assertEquals(300_000, sentTo);
    }
}
