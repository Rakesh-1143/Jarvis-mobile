package com.growthos.jarvis;

import java.util.HashSet;
import java.util.Set;
import java.util.function.Consumer;

/**
 * The jobs in which Jarvis scrolls by itself: looking for words in a list, going to its top or end, reading a page aloud. They
 * went on for up to 50 pages, also when the owner touched the screen or had opened another app: that was WhatsApp "scrolling
 * by itself". Now a search is a few pages, any touch ends it, another app in front ends it, and the screen itself shows when a
 * list is at its end ({@link ScrollMove}).
 * Main thread. The decisions are plain Java (SelfScrollTest).
 */
final class SelfScroll {
    /** Pages Jarvis looks through for words in one go, pages to the top or the end of a list, and pages read aloud. */
    static final int LOOK = 8, EDGE = 15, READ = 25;
    /** Up is worth a look when the list was (nearly) at its end already. */
    private static final int NEAR_END = 2;
    private static final long PAUSE_MS = 150;

    private final WakeWordService s;
    private final String heard, app;
    private final int turn, watch;
    /** Reading aloud goes on when the screen is touched (it keeps the screen from going dark); the others stop. */
    private final boolean touchStops;
    /** Shorts and reels have no end and nothing to look through: Jarvis doesn't flip through them by itself. */
    private final boolean reels = ScrollMove.onReels();

    private SelfScroll(WakeWordService s, String heard, boolean touchStops) {
        this.s = s;
        this.heard = heard;
        this.touchStops = touchStops;
        turn = s.turn;
        app = WhatsAppSender.foregroundApp();
        watch = touchStops ? TouchWatch.start() : 0;
    }

    /** Looks down the list for the words, or up when there is nothing below, then taps them or says they are there. */
    static void find(WakeWordService s, String heard, String what, boolean tap, Consumer<String> tapIt) { new SelfScroll(s, heard, true).look(what, tap, tapIt, true, 0, 0); }

    /** To the top or the end of the list on screen. */
    static void toEdge(WakeWordService s, String heard, boolean down) { new SelfScroll(s, heard, true).edge(down, 0); }

    /** Reads what is on screen, scrolls, and reads the new lines, until the end. "Hey Jarvis" stops it. */
    static void read(WakeWordService s, String heard) { new SelfScroll(s, heard, false).readOn(new HashSet<>(), 0); }

    // ---- Looking for words ----

    private void look(String what, boolean tap, Consumer<String> tapIt, boolean down, int pages, int before) {
        if (!goOn(0)) return;
        String seen = WhatsAppSender.peek(what);
        if (seen != null) {
            end();
            if (tap) tapIt.accept(what); // the usual tap, which asks first for Send, Delete, Pay...
            else s.say("Here it is, Boss: " + (seen.isEmpty() || seen.length() > 50 ? what : seen) + ".", s::endInteraction);
            return;
        }
        if (reels || pages >= LOOK) { missed(what, before + pages, reels); return; }
        ScrollMove.page(down, r -> {
            if (r == ScrollMove.MOVED) s.main.postDelayed(() -> look(what, tap, tapIt, down, pages + 1, before), PAUSE_MS);
            else if (down && pages <= NEAR_END) look(what, tap, tapIt, false, 0, pages);
            else missed(what, before + pages, true);
        });
    }

    private void missed(String what, int pages, boolean all) {
        if (!goOn(0)) return;
        end();
        s.remember(heard, "not on screen: " + what + " (looked through " + pages + " pages)");
        s.say(all ? "Boss, I couldn't find " + what + " on this screen." : "Boss, I looked through " + pages + " pages and didn't find " + what + ". Ask me again and I'll look further.", s::endInteraction);
    }

    // ---- To the top or the end ----

    private void edge(boolean down, int pages) {
        if (!goOn(0)) return;
        if (pages >= EDGE) { end(); s.endInteraction(); return; }
        ScrollMove.page(down, true, r -> {
            if (r == ScrollMove.MOVED && !reels) { edge(down, pages + 1); return; }
            if (!goOn(0)) return;
            end();
            if (r == ScrollMove.NONE && pages == 0) { s.remember(heard, "could not scroll here"); s.say("Boss, I can't scroll here.", s::endInteraction); } else s.endInteraction();
        });
    }

    // ---- Reading aloud ----

    private void readOn(Set<String> done, int page) {
        if (!goOn(60_000)) return; // reading a long page takes a while
        String part = ScreenControl.unread(ScreenGestures.shownText(), done);
        if (part.isEmpty()) turnPage(done, page, page == 0 ? "Boss, I see nothing to read here." : "That's the end, Boss.");
        else s.say(part, () -> turnPage(done, page, "That's the end, Boss."));
    }

    private void turnPage(Set<String> done, int page, String over) {
        if (!goOn(60_000)) return;
        if (reels || page >= READ) { s.say(over, s::endInteraction); return; }
        ScrollMove.page(true, r -> {
            if (r == ScrollMove.MOVED) { s.main.postDelayed(() -> readOn(done, page + 1), PAUSE_MS); return; }
            if (!goOn(60_000)) return;
            String rest = ScreenControl.unread(ScreenGestures.shownText(), done); // the last lines may have come into sight
            if (rest.isEmpty()) s.say(over, s::endInteraction); else s.say(rest, () -> s.say("That's the end, Boss.", s::endInteraction));
        });
    }

    // ---- When to stop ----

    /** True while the job may go on. Otherwise it is over, and Jarvis says why when that isn't clear by itself. */
    private boolean goOn(long longer) {
        if (turn != s.turn || s.mode != WakeWordService.Mode.RESPONDING) { end(); return false; } // "Hey Jarvis", or another request
        String why = why(touchStops && TouchWatch.touched(), app, WhatsAppSender.foregroundApp());
        if (why == null) {
            s.main.removeCallbacks(s.watchdog); // still working
            s.main.postDelayed(s.watchdog, WakeWordService.RESPONSE_WATCHDOG_MS + longer);
            return true;
        }
        end();
        s.remember(heard, "stopped scrolling: " + why);
        s.say("Okay Boss, I stopped.", s::endInteraction);
        return false;
    }

    private void end() { if (touchStops) TouchWatch.stop(watch); }

    /** Why Jarvis must let go of the screen, or null. now = the app in front, null while Android can't say. */
    static String why(boolean touched, String app, String now) {
        if (touched) return "you touched the screen";
        return app != null && now != null && !now.equals(app) ? "another app came up" : null;
    }
}
