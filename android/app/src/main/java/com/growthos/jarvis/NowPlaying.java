package com.growthos.jarvis;

import android.content.ComponentName;
import android.content.Context;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import java.util.List;
import java.util.regex.Pattern;

/**
 * "What song is this", "kaunsa gaana chal raha hai", "ee pata enti": the title and artist of what is playing, read
 * from the playing app's media session (Spotify, YouTube Music, JioSaavn…). Needs notification access (already used
 * to read notifications); changes, sends, calls and pays nothing. Wording and phrases are plain Java (unit-tested).
 */
final class NowPlaying {
    private NowPlaying() { }

    /** English, Hinglish and Telugu ways to ask what is playing. Whole sentence only. */
    private static final Pattern ASK = Pattern.compile(
            "^(?:what|which)(?:'s| is)? (?:song|track|music|gaana|gana)(?: is)? (?:this|that|playing|is playing|is this|is that|is on|playing now|is playing now|now playing)$"
            + "|^(?:what|which) (?:song|track) (?:am i|are we) (?:listening to|playing)$"
            + "|^what(?:'s| is| am i) (?:playing|listening to)(?: now| right now)?$|^what(?:'s| is) (?:the )?(?:name of (?:this|the) )?(?:song|track)(?: playing)?$"
            + "|^(?:now playing|song name|current song|name this song|who sings this(?: song)?|who(?:'s| is) (?:the )?(?:singer|artist)(?: of this song)?|who(?:'s| is) singing(?: this)?)$"
            + "|^(?:what is the name of|tell me the name of) (?:this|the|that) (?:song|track)$|^(?:tell me )?(?:the )?(?:song|track) name$"
            // Hinglish: "kaunsa gaana chal raha hai", "ye kaun sa gana hai", "gaane ka naam kya hai"
            + "|^(?:ye\\s+|yeh\\s+|abhi\\s+)?(?:kaunsa|kaun sa|konsa|kon sa|kaun)\\s+(?:gaana|gana|song|gaanaa)\\s+(?:chal raha hai|chal rha hai|baj raha hai|baj rha hai|hai|chal raha|baj raha)$"
            + "|^(?:ye\\s+|yeh\\s+|is\\s+)?(?:gaane|gane|song)\\s+ka\\s+naam\\s+(?:kya\\s+)?(?:hai|batao|bata do|bolo)$|^(?:ye\\s+|yeh\\s+)?(?:gaana|gana|song)\\s+(?:kaunsa|kaun sa|konsa)\\s+hai$"
            // Telugu: "ee pata enti", "ee song peru enti", "ye pata vastundi"
            + "|^(?:ee|ye|ippudu)\\s+(?:pata|paata|song)\\s+(?:enti|emiti|peru enti|peru emiti|vastundi|playing)$|^(?:ippudu\\s+)?(?:ye|e|edi)\\s+(?:pata|paata|song)\\s+(?:vastundi|play avutundi)$");

    /** True when the words ask what song is playing. */
    static boolean asks(String t) { return t != null && ASK.matcher(t.trim()).matches(); }

    /** What Jarvis says for a title, artist and app (any may be empty). */
    static String words(String title, String artist, String app, boolean found, boolean allowed) {
        if (!allowed) return "Boss, please allow notification access under Basics to get started in Jarvis setup, then I can tell you what's playing.";
        if (!found) return "Boss, nothing is playing right now.";
        title = title == null ? "" : title.trim();
        artist = artist == null ? "" : artist.trim();
        String in = app == null || app.trim().isEmpty() ? "" : " on " + app.trim();
        if (title.isEmpty()) return "Boss, something is playing" + in + ", but the app doesn't say its name.";
        if (artist.isEmpty() || title.toLowerCase(java.util.Locale.ROOT).contains(artist.toLowerCase(java.util.Locale.ROOT))) return "Boss, this is " + title + in + ".";
        return "Boss, this is " + title + " by " + artist + in + ".";
    }

    /**
     * Words for a session that is paused or stopped (nothing playing now): "Nothing is playing right now, Boss. The last
     * song was X by Y." Saying "this is X" would be wrong when the music has stopped.
     */
    static String lastWords(String title, String artist, String app, boolean allowed) {
        if (!allowed) return words(null, null, null, false, false);
        title = title == null ? "" : title.trim();
        artist = artist == null ? "" : artist.trim();
        if (title.isEmpty()) return words(null, null, null, false, true);
        String in = app == null || app.trim().isEmpty() ? "" : " on " + app.trim();
        boolean by = !artist.isEmpty() && !title.toLowerCase(java.util.Locale.ROOT).contains(artist.toLowerCase(java.util.Locale.ROOT));
        return "Nothing is playing right now, Boss. The last song was " + title + (by ? " by " + artist : "") + in + ".";
    }

    /** Reads the playing (or else the most recent) media session and returns the words to speak. */
    static String tell(Context c) {
        if (!JarvisNotifications.isOn(c)) return words(null, null, null, false, false);
        MediaSessionManager m = (MediaSessionManager) c.getSystemService(Context.MEDIA_SESSION_SERVICE);
        List<MediaController> all;
        try { all = m == null ? null : m.getActiveSessions(new ComponentName(c, JarvisNotifications.class)); }
        catch (SecurityException e) { ErrorLog.ignored("NowPlaying.sessions", e); return words(null, null, null, false, false); }
        MediaController pick = null;
        boolean playing = false;
        if (all != null) for (MediaController x : all) {
            PlaybackState st = x.getPlaybackState();
            if (st != null && st.getState() == PlaybackState.STATE_PLAYING) { pick = x; playing = true; break; }
            if (pick == null && x.getMetadata() != null) pick = x;
        }
        if (pick == null) return words(null, null, null, false, true);
        MediaMetadata md = pick.getMetadata();
        String title = md == null ? "" : text(md, MediaMetadata.METADATA_KEY_TITLE, MediaMetadata.METADATA_KEY_DISPLAY_TITLE);
        String artist = md == null ? "" : text(md, MediaMetadata.METADATA_KEY_ARTIST, MediaMetadata.METADATA_KEY_ALBUM_ARTIST);
        String app = label(c, pick.getPackageName());
        return playing ? words(title, artist, app, true, true) : lastWords(title, artist, app, true);
    }

    private static String text(MediaMetadata md, String key, String fallback) {
        CharSequence v = md.getText(key);
        if (v == null || v.toString().trim().isEmpty()) v = md.getText(fallback);
        return v == null ? "" : v.toString();
    }

    private static String label(Context c, String pkg) {
        try { return c.getPackageManager().getApplicationLabel(c.getPackageManager().getApplicationInfo(pkg, 0)).toString(); }
        catch (Exception e) { ErrorLog.ignored("NowPlaying.label", e); return ""; }
    }
}
