package com.growthos.jarvis;

import android.content.ComponentName;
import android.content.Context;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Bundle;
import java.util.List;

/**
 * "Shuffle music", "shuffle off", "gaane shuffle karo", "repeat this song": turns shuffle or repeat on or off in the app that is playing (Spotify,
 * YouTube Music, JioSaavn…). Android has no shuffle key, so it asks the app's media session the way Android's own
 * media library does ({@code MediaControllerCompat.setShuffleMode}). Needs notification access (already used to read
 * notifications); sends, calls and pays nothing.
 */
final class NewMediaShuffle {
    private NewMediaShuffle() { }

    /** The custom action and argument MediaSessionCompat (and Media3) sessions turn into onSetShuffleMode. */
    static final String ACTION = "android.support.v4.media.session.action.SET_SHUFFLE_MODE";
    static final String ARGUMENT = "android.support.v4.media.session.action.ARGUMENT_SHUFFLE_MODE";
    /** PlaybackStateCompat.SHUFFLE_MODE_NONE / SHUFFLE_MODE_ALL. */
    static final int NONE = 0, ALL = 1;

    /** What Jarvis says: done, or why not. */
    static String words(String app, boolean on, boolean found, boolean allowed) {
        if (!allowed) return "Boss, please allow notification access under Basics to get started in Jarvis setup, then I can shuffle your music.";
        if (!found) return "Boss, nothing is playing. Start some music first, then say shuffle.";
        String in = app == null || app.isEmpty() ? "" : " in " + app;
        return on ? "Shuffle on" + in + ", Boss." : "Shuffle off" + in + ", Boss.";
    }

    static final String REPEAT_ACTION = "android.support.v4.media.session.action.SET_REPEAT_MODE";
    static final String REPEAT_ARGUMENT = "android.support.v4.media.session.action.ARGUMENT_REPEAT_MODE";

    /** PlaybackStateCompat.REPEAT_MODE_NONE / ONE / ALL for "off", "one" (this song) and "all" (the playlist). */
    static int repeatMode(String which) { return "one".equals(which) ? 1 : "all".equals(which) ? 2 : 0; }

    static String repeatWords(String app, String which, boolean found, boolean allowed) {
        if (!allowed) return "Boss, please allow notification access under Basics to get started in Jarvis setup, then I can set repeat.";
        if (!found) return "Boss, nothing is playing. Start some music first, then say repeat this song.";
        String in = app == null || app.isEmpty() ? "" : " in " + app;
        return "one".equals(which) ? "This song is on repeat" + in + ", Boss." : "all".equals(which) ? "Repeating the playlist" + in + ", Boss." : "Repeat off" + in + ", Boss.";
    }

    /** "shuffle music", "shuffle my playlist", "play songs on shuffle" (and Hinglish "gaane shuffle karo", which becomes "shuffle music"): asks for music, not just the mode. */
    private static final java.util.regex.Pattern PLAY = java.util.regex.Pattern.compile(
            "^shuffle(?: (?:the|my|all|all the|all my))? (?:music|songs?|playlist|tracks|play|this playlist)$|^play(?: (?:the|my|some))?(?: (?:music|songs|playlist|it))? on shuffle$");

    /** True when the words ask to play shuffled music, so a paused player is started; "shuffle on" / "enable shuffle" only flip the mode. */
    static boolean startsPlayback(String t) { return t != null && PLAY.matcher(t.trim()).matches(); }

    /** Shuffle on or off; {@code play} (from {@link #startsPlayback}) also starts a paused player. */
    static String shuffle(Context c, boolean on, boolean play) {
        String app = send(c, ACTION, ARGUMENT, on ? ALL : NONE, on && play);
        return app == null ? "Boss, the music app didn't let me change shuffle." : words(app, on, !app.equals(NOTHING), !app.equals(NOT_ALLOWED));
    }

    /** "repeat this song" (one), "repeat the playlist" (all), "repeat off" (off). */
    static String repeat(Context c, String which) {
        String app = send(c, REPEAT_ACTION, REPEAT_ARGUMENT, repeatMode(which), false);
        return app == null ? "Boss, the music app didn't let me change repeat." : repeatWords(app, which, !app.equals(NOTHING), !app.equals(NOT_ALLOWED));
    }

    private static final String NOTHING = "#nothing playing#", NOT_ALLOWED = "#not allowed#";

    /** Sends the action to the playing app: its name, NOTHING, NOT_ALLOWED, or null when the app refused. */
    private static String send(Context c, String action, String argument, int value, boolean playIfPaused) {
        if (!JarvisNotifications.isOn(c)) return NOT_ALLOWED;
        MediaSessionManager m = (MediaSessionManager) c.getSystemService(Context.MEDIA_SESSION_SERVICE);
        List<MediaController> all;
        try { all = m == null ? null : m.getActiveSessions(new ComponentName(c, JarvisNotifications.class)); }
        catch (SecurityException e) { ErrorLog.ignored("NewMediaShuffle.sessions", e); return NOT_ALLOWED; }
        MediaController pick = null;
        if (all != null) for (MediaController x : all) {
            PlaybackState st = x.getPlaybackState();
            if (st != null && st.getState() == PlaybackState.STATE_PLAYING) { pick = x; break; }
            if (pick == null) pick = x;
        }
        if (pick == null) return NOTHING;
        Bundle b = new Bundle();
        b.putInt(argument, value);
        try {
            MediaController.TransportControls tc = pick.getTransportControls();
            tc.sendCustomAction(action, b);
            PlaybackState st = pick.getPlaybackState();
            if (playIfPaused && (st == null || st.getState() != PlaybackState.STATE_PLAYING)) tc.play(); // "shuffle music": play it shuffled
        } catch (Exception e) { ErrorLog.ignored("NewMediaShuffle.send", e); return null; }
        return label(c, pick.getPackageName());
    }

    private static String label(Context c, String pkg) {
        try { return c.getPackageManager().getApplicationLabel(c.getPackageManager().getApplicationInfo(pkg, 0)).toString(); }
        catch (Exception e) { ErrorLog.ignored("NewMediaShuffle.label", e); return ""; }
    }
}
