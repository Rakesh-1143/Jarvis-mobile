package com.growthos.jarvis;

import android.app.SearchManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;

/** Builds the Android intent that shows search results inside an app. Only standard, public intents. */
final class Searches {
    static final String YOUTUBE = "com.google.android.youtube", PLAY = "com.android.vending",
            MAPS = "com.google.android.apps.maps", SPOTIFY = "com.spotify.music", CHROME = "com.android.chrome",
            GOOGLE = "com.google.android.googlequicksearchbox", INSTAGRAM = "com.instagram.android", INSTAGRAM_LITE = "com.instagram.lite",
            MUSIC = "com.google.android.apps.youtube.music";

    /** Music apps that start a song by themselves from Android's "play from search" request, best first. */
    static final String[] PLAYERS = {MUSIC, SPOTIFY};

    static boolean isPlayer(String pkg) { return MUSIC.equals(pkg) || SPOTIFY.equals(pkg); }

    /**
     * Android's standard "play this" request (what Google Assistant sends): YouTube Music and Spotify search and start
     * playing the best match. Null when the app is missing or doesn't take it.
     */
    static Intent playFromSearch(Context c, String pkg, String q) {
        if (pkg == null) return null;
        Intent i = new Intent(android.provider.MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH)
                .setPackage(pkg)
                .putExtra(android.provider.MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*")
                .putExtra(SearchManager.QUERY, q);
        return resolves(c, i) ? i : null;
    }

    /** The first installed music app that can start a song by itself, or null. */
    static String player(Context c) {
        for (String p : PLAYERS) if (playFromSearch(c, p, "test") != null) return p;
        return null;
    }

    /**
     * True when the YouTube screen shows results for this search (the search box or a result names it), so tapping
     * the first video plays what was asked and not something left on the home feed. Plain Java, unit-tested.
     */
    static boolean showsResultsFor(java.util.List<String> shown, String query) {
        if (shown == null || query == null || query.trim().isEmpty()) return false;
        String q = query.trim().toLowerCase(java.util.Locale.ROOT);
        for (String t : shown) if (t != null && t.toLowerCase(java.util.Locale.ROOT).contains(q)) return true;
        return false;
    }

    /** Apps whose search Jarvis opens with a link or intent (no screen tapping needed). */
    static boolean knownApp(String pkg) {
        return pkg != null && (pkg.equals(YOUTUBE) || pkg.equals(PLAY) || pkg.equals(MAPS) || pkg.equals(SPOTIFY) || pkg.equals(CHROME) || pkg.equals(GOOGLE)
                // Instagram Lite has no labels on screen, so Jarvis can't find its search button: use the link.
                || pkg.equals(INSTAGRAM_LITE));
    }

    /** The app on screen has no search Jarvis can use: offers the web. Asked first, because the words may be a name meant for a private app. */
    static void offerWeb(WakeWordService s, String heard, String q, String where) {
        s.say("Boss, I see no search in " + where + ". Should I search Google for " + q + "?", () -> s.listen(r -> {
            boolean yes = false;
            for (String g : r) if (g != null && VoiceCommand.isYes(g)) { yes = true; break; }
            if (!yes) { s.remember(heard, "no search in " + where + ", and no yes to a web search"); s.say("Okay Boss.", s::endInteraction); return; }
            s.remember(heard, "searched Google for: " + q + " (no search found in " + where + ")");
            QuickAct.open(s, "Searching " + q + " on Google.", intent(s, null, q));
        }));
    }

    /** pkg null = search the web. Returns null when the app has no search Jarvis can open. */
    static Intent intent(Context c, String pkg, String q) {
        String e = Uri.encode(q);
        if (pkg == null || GOOGLE.equals(pkg)) {
            Intent i = new Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, q);
            if (installed(c, GOOGLE)) i.setPackage(GOOGLE);
            return resolves(c, i) ? i : view("https://www.google.com/search?q=" + e, null);
        }
        switch (pkg) {
            case YOUTUBE: {
                // YouTube opens its search results page for this link.
                Intent i = view("https://www.youtube.com/results?search_query=" + e, YOUTUBE);
                return resolves(c, i) ? i : new Intent(Intent.ACTION_SEARCH).setPackage(YOUTUBE).putExtra(SearchManager.QUERY, q);
            }
            case PLAY: return view("market://search?q=" + e + "&c=apps", PLAY);
            case MAPS: return view("geo:0,0?q=" + e, MAPS);
            case SPOTIFY: return view("spotify:search:" + e, SPOTIFY);
            case CHROME: return view("https://www.google.com/search?q=" + e, CHROME);
            case INSTAGRAM: case INSTAGRAM_LITE: {
                // Instagram's keyword search page; opens in the app when it takes the link, else in the browser.
                Intent i = view("https://www.instagram.com/explore/search/keyword/?q=" + e, pkg);
                return resolves(c, i) ? i : view("https://www.instagram.com/explore/search/keyword/?q=" + e, null);
            }
            default: {
                // Many apps accept the standard Android search request.
                Intent i = new Intent(Intent.ACTION_SEARCH).setPackage(pkg).putExtra(SearchManager.QUERY, q);
                return resolves(c, i) ? i : null;
            }
        }
    }

    private static Intent view(String uri, String pkg) {
        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(uri));
        if (pkg != null) i.setPackage(pkg);
        return i;
    }

    static boolean installed(Context c, String pkg) {
        try { c.getPackageManager().getPackageInfo(pkg, 0); return true; } catch (Exception ex) { return false; }
    }

    private static boolean resolves(Context c, Intent i) {
        try { return c.getPackageManager().resolveActivity(i, 0) != null; } catch (Exception ex) { return false; }
    }
}
