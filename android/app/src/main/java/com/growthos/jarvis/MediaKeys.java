package com.growthos.jarvis;

import android.content.ComponentName;
import android.content.Context;
import android.media.AudioManager;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * "Pause", "resume", "next": works for any app that plays sound or video, not only YouTube.
 *
 * Why the old way failed: while Jarvis listened it lowered other apps' sound (audio focus), and many video apps
 * pause on that and play again when Jarvis gives the sound back, so "pause the video" was undone a moment later,
 * or the media key went to the wrong app. Now, with notification access, Jarvis talks to the playing app's own media
 * session (the one that was playing when you said "Hey Jarvis"), then checks again after 0.8 s and 2 s and pauses
 * once more if the app started again by itself. Without notification access it sends the media key, and checks the
 * same way.
 */
final class MediaKeys {
    private static Handler main;

    private static synchronized Handler main() { if (main == null) main = new Handler(Looper.getMainLooper()); return main; }
    /** Apps whose media were playing when "Hey Jarvis" was heard (before Jarvis lowered their sound). */
    private static volatile List<String> playingAtWake = new ArrayList<>();

    private MediaKeys() { }

    /** Called when "Hey Jarvis" is heard, before Jarvis lowers other apps' sound. */
    static void noteWake(Context c) {
        List<String> now = new ArrayList<>();
        for (MediaController m : sessions(c)) if (playing(m)) now.add(m.getPackageName());
        playingAtWake = now;
    }

    /** Music or a video was playing when "Hey Jarvis" was heard, or plays now. */
    static boolean wasPlaying(Context c) {
        AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        return !playingAtWake.isEmpty() || am != null && am.isMusicActive();
    }

    static List<MediaController> sessions(Context c) {
        try {
            if (!JarvisNotifications.isOn(c)) return new ArrayList<>();
            MediaSessionManager m = (MediaSessionManager) c.getSystemService(Context.MEDIA_SESSION_SERVICE);
            List<MediaController> all = m == null ? null : m.getActiveSessions(new ComponentName(c, JarvisNotifications.class));
            return all == null ? new ArrayList<>() : all;
        } catch (RuntimeException e) { ErrorLog.ignored("MediaKeys.sessions", e); return new ArrayList<>(); }
    }

    /** The player a command is about: the one playing now, else the one that was at "Hey Jarvis", else the one used last. Null when there is none. */
    static MediaController one(Context c) {
        List<MediaController> all = sessions(c);
        for (MediaController m : all) if (playing(m)) return m;
        for (MediaController m : all) if (playingAtWake.contains(m.getPackageName())) return m;
        return all.isEmpty() ? null : all.get(0);
    }

    static boolean playing(MediaController m) {
        PlaybackState s = m.getPlaybackState();
        return s != null && (s.getState() == PlaybackState.STATE_PLAYING || s.getState() == PlaybackState.STATE_BUFFERING);
    }

    /**
     * Which sessions a command acts on: those playing now, else those that were playing at "Hey Jarvis" (the app may
     * have paused itself while Jarvis listened), else, for "resume", the most recent one. Package names only.
     */
    static List<String> targets(List<String> playingNow, List<String> atWake, List<String> all, String what) {
        if (!playingNow.isEmpty()) return playingNow;
        if (!atWake.isEmpty()) return atWake;
        List<String> one = new ArrayList<>();
        if (("play".equals(what) || "restart".equals(what) || "next".equals(what) || "previous".equals(what)) && !all.isEmpty()) one.add(all.get(0));
        return one;
    }

    /** Does what the user asked to the playing media; never throws. */
    static void send(Context c, String what) {
        final Context app = c.getApplicationContext();
        List<MediaController> all = sessions(app);
        List<String> now = new ArrayList<>(), names = new ArrayList<>();
        for (MediaController m : all) { names.add(m.getPackageName()); if (playing(m)) now.add(m.getPackageName()); }
        List<String> pick = targets(now, playingAtWake, names, what);
        boolean done = false;
        for (MediaController m : all) if (pick.contains(m.getPackageName())) { act(m, what); done = true; }
        if (!done) key(app, what);
        if ("pause".equals(what)) { // some apps start again when Jarvis gives their sound back: pause them again
            final List<String> keep = pick;
            main().postDelayed(() -> pauseAgain(app, keep), 800);
            main().postDelayed(() -> pauseAgain(app, keep), 2000);
        }
    }

    private static void pauseAgain(Context c, List<String> pkgs) {
        boolean any = false;
        for (MediaController m : sessions(c)) if (playing(m) && (pkgs.isEmpty() || pkgs.contains(m.getPackageName()))) { act(m, "pause"); any = true; }
        AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        if (!any && pkgs.isEmpty() && am != null && am.isMusicActive()) key(c, "pause");
    }

    private static void act(MediaController m, String what) {
        try {
            MediaController.TransportControls t = m.getTransportControls();
            switch (what) {
                case "pause": t.pause(); break;
                case "next": t.skipToNext(); break;
                case "previous": t.skipToPrevious(); break;
                case "forward": t.fastForward(); break;
                case "rewind": t.rewind(); break;
                case "restart": t.seekTo(0); t.play(); break; // "play it from the beginning"
                default: t.play();
            }
        } catch (RuntimeException e) { ErrorLog.ignored("MediaKeys.act", e); }
    }

    static int keyCode(String what) {
        switch (what == null ? "" : what) {
            case "pause": return KeyEvent.KEYCODE_MEDIA_PAUSE;
            case "next": return KeyEvent.KEYCODE_MEDIA_NEXT;
            case "previous": case "restart": return KeyEvent.KEYCODE_MEDIA_PREVIOUS; // most players restart the item on Previous
            case "forward": return KeyEvent.KEYCODE_MEDIA_FAST_FORWARD;
            case "rewind": return KeyEvent.KEYCODE_MEDIA_REWIND;
            default: return KeyEvent.KEYCODE_MEDIA_PLAY;
        }
    }

    private static void key(Context c, String what) {
        AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        if (am == null) return;
        int k = keyCode(what);
        try {
            am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, k));
            am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, k));
        } catch (RuntimeException e) { ErrorLog.ignored("MediaKeys.key", e); }
    }
}
