package com.growthos.jarvis;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import java.util.regex.Pattern;

/**
 * "Identify this song", "shazam this", "ye gaana pehchano": a song playing around you (a shop, a car, the TV) is not in
 * a media session on the phone, so Jarvis opens a song finder instead: Shazam when it is installed, otherwise the
 * Google app's "search a song". Jarvis only opens it; the finder listens and names the song. Nothing is sent or kept.
 */
final class SongSearch {
    private SongSearch() { }

    private static final Pattern ASK = Pattern.compile(
            "^(?:please\\s+)?(?:identify|recognise|recognize|find|detect)\\s+(?:this|that|the)\\s+(?:song|music|track|tune)(?:\\s+(?:playing|for me|around me|nearby))?$"
            + "|^(?:shazam|shazaam)(?:\\s+(?:this|that|it|this song|the song))?$|^(?:open\\s+)?(?:song|music)\\s+(?:search|finder|recognition|recogniser|recognizer)$"
            + "|^(?:search|find)\\s+(?:for\\s+)?(?:a|the)\\s+song\\s+(?:by\\s+listening|playing\\s+(?:around|nearby|around me))$"
            + "|^what\\s+song\\s+is\\s+(?:playing\\s+)?(?:around me|nearby|outside|on the tv|on tv|in the background)$"
            + "|^(?:ye|yeh|is)\\s+(?:gaana|gana|gaane|gane|song)\\s+(?:ko\\s+)?(?:pehchano|pehchan lo|dhundo|dhoondo|identify karo|search karo)$"
            + "|^(?:ee|ye)\\s+(?:pata|paata|song)\\s+(?:kanukko|kanipettu|identify cheyi|vetuku)$");

    /** {"INFO", "moto14:song", ""} for a request to name a song playing nearby, or null. */
    static String[] parse(String t) {
        if (t == null || t.length() > 60 || !(t.contains("song") || t.contains("shaz") || t.contains("music") || t.contains("track")
                || t.contains("tune") || t.contains("gaan") || t.contains("gan") || t.contains("pata") || t.contains("paata"))) return null;
        return ASK.matcher(t).matches() ? new String[]{"INFO", "moto14:song", ""} : null;
    }

    static final String SHAZAM = "com.shazam.android";
    static final String GOOGLE = "com.google.android.googlequicksearchbox";
    static final String MUSIC_SEARCH = "com.google.android.googlequicksearchbox.MUSIC_SEARCH";

    /** Which finder to open: "shazam", "google" or "" (none), from what is installed. Plain Java (unit-tested). */
    static String pick(boolean shazam, boolean google) { return shazam ? "shazam" : google ? "google" : ""; }

    /** What Jarvis says for {@link #pick}. */
    static String words(String finder) {
        if (finder.equals("shazam")) return "Opening Shazam, Boss. Hold the phone near the music.";
        if (finder.equals("google")) return "Listening for the song in Google, Boss. Hold the phone near the music.";
        return "Boss, I need Shazam or the Google app to name a song playing nearby. You can install either from the Play Store.";
    }

    /** Runs "moto14:song" on the main thread. */
    static void run(WakeWordService s, String heard, Runnable done) {
        Intent open = null;
        String finder = pick(installed(s, SHAZAM), installed(s, GOOGLE));
        if (finder.equals("shazam")) open = s.getPackageManager().getLaunchIntentForPackage(SHAZAM);
        if (finder.equals("google")) {
            open = new Intent(MUSIC_SEARCH).setPackage(GOOGLE);
            if (open.resolveActivity(s.getPackageManager()) == null) open = s.getPackageManager().getLaunchIntentForPackage(GOOGLE);
        }
        if (open == null) finder = "";
        s.remember(heard, "song finder");
        if (open != null) AppOpener.open(s, open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        s.say(words(finder), done);
    }

    private static boolean installed(Context c, String pkg) {
        try { c.getPackageManager().getPackageInfo(pkg, 0); return true; }
        catch (PackageManager.NameNotFoundException e) { return false; }
    }
}
