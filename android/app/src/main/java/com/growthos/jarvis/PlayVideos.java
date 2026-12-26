package com.growthos.jarvis;

/**
 * Starts a video from YouTube's results by a tap of Jarvis control. An advert can fill the whole first screen of the
 * results: then Jarvis scrolls to the videos under it instead of giving up.
 */
final class PlayVideos {
    private PlayVideos() { }

    private static final int TRIES = 12, SCROLLS = 2;

    /** Taps the first video once the results for query are on screen; tries for about 10 seconds. */
    static void first(WakeWordService s, String heard, String query) { first(s, heard, query, 0, 0, 0); }

    /** empty = looks in a row that showed the results but no video; scrolls = pages gone down for one. */
    private static void first(WakeWordService s, String heard, String query, int tries, int empty, int scrolls) {
        s.main.postDelayed(() -> {
            boolean ready = Searches.YOUTUBE.equals(WhatsAppSender.foregroundApp()) && (scrolls > 0 || Searches.showsResultsFor(ScreenGestures.shownText(), query));
            String title = ready ? WhatsAppSender.playVideo(1) : null;
            if (title != null) s.remember(heard, "played first video: " + title);
            else if (tries >= TRIES) s.remember(heard, "results shown, could not start a video; screen: " + WhatsAppSender.describeScreen());
            else if (ready && empty >= 2 && scrolls < SCROLLS) ScrollMove.page(true, r -> first(s, heard, query, tries + 1, 0, scrolls + 1));
            else first(s, heard, query, tries + 1, ready ? empty + 1 : 0, scrolls);
        }, tries == 0 ? 1500 : 700);
    }

    /** "Play the second video" with none on this screen of YouTube: one page down, then what it finds there or null. */
    static void below(WakeWordService s, int n, java.util.function.Consumer<String> then) {
        int turn = s.turn;
        ScrollMove.page(true, r -> { if (turn == s.turn && s.mode == WakeWordService.Mode.RESPONDING) then.accept(r == ScrollMove.MOVED ? WhatsAppSender.playVideo(n) : null); });
    }
}
