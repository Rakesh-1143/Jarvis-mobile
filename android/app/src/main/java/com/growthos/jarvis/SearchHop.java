package com.growthos.jarvis;

/**
 * "search for wifi" in Settings: tapping Settings' search icon opens the search screen of another app (Android's
 * settings search, com.android.settings.intelligence), so the app on screen changes on purpose. Searching goes on
 * there, typing only into its search box; it never asks an AI chat app that happened to open (that would send).
 * Without a tap, a different app on screen means the app closed or changed: stop. Plain Java (unit-tested).
 */
final class SearchHop {
    private SearchHop() { }

    /**
     * After opening want to search in it: may the search start? Not while the app that was in front before is still there
     * (a slow phone): the words would go into that app, or into the home screen's web search. An app that opens under
     * another package name than want is fine.
     */
    static boolean opened(String want, String before, String now) {
        return now != null && (now.equals(want) || !now.equals(before));
    }

    /** before: the app searched in so far (null at the start); now: the app on screen; tapped: Jarvis just tapped its search button. */
    static boolean keepGoing(String before, String now, boolean tapped, boolean nowIsAiChat) {
        if (before == null || before.equals(now)) return true;
        return tapped && now != null && !nowIsAiChat;
    }

    /**
     * Whether the focused box counts as the search box without looking like one (just after tapping the search
     * button). Only in the same app: after a hop to another app (or the owner switching apps meanwhile), a focused box
     * there may be a chat's message box, where Enter sends; there only a box marked as a search box is typed into.
     */
    static boolean focusedCounts(String before, String now, boolean tapped) {
        return tapped && (before == null || before.equals(now));
    }
}
