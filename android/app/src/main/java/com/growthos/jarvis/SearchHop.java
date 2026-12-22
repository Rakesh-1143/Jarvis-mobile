package com.growthos.jarvis;

/**
 * "search for wifi" in Settings: tapping Settings' search icon opens the search screen of another app (Android's
 * settings search, com.android.settings.intelligence), so the app on screen changes on purpose. Searching goes on
 * there, typing only into its search box; it never asks an AI chat app that happened to open (that would send).
 * Without a tap, a different app on screen means the app closed or changed: stop. Plain Java (unit-tested).
 */
final class SearchHop {
    private SearchHop() { }

    /** before: the app searched in so far (null at the start); now: the app on screen; tapped: Jarvis just tapped its search button. */
    static boolean keepGoing(String before, String now, boolean tapped, boolean nowIsAiChat) {
        if (before == null || before.equals(now)) return true;
        return tapped && now != null && !nowIsAiChat;
    }
}
