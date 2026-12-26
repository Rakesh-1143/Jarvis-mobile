package com.growthos.jarvis;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.content.Intent;
import android.media.AudioManager;
import java.util.function.IntConsumer;
import java.util.regex.Pattern;

/**
 * "Scroll down", "scroll on YouTube", "swipe back", "next reel" on the phone, for {@link CommandRunner}. Jarvis looks whether
 * the screen moved ({@link ScrollMove}) before it is done, and says so when it is at the end or can't scroll.
 */
final class ScrollJobs {
    private ScrollJobs() { }

    static void run(WakeWordService s, String heard, VoiceCommand c) {
        if (!WhatsAppSender.running()) { s.remember(heard, "scroll: Jarvis control is off"); s.say("Boss, turn on Jarvis control under Basics to get started in Jarvis setup so I can scroll.", s::endInteraction); return; }
        boolean reels = ScrollMove.onReels(), down = !"up".equals(c.target);
        String how = c.message;
        if (how.equals(ScrollWords.SHORTS) || reels) { reel(s, heard, down || how.equals(ScrollWords.SWIPE_UP)); return; }
        if (how.equals(ScrollWords.ITEM) || how.equals(ScrollWords.ONE)) { item(s, heard, down); return; }
        if (how.equals(ScrollWords.SWIPE_BACK)) { // not in reels: what the finger does there
            boolean photos = String.valueOf(WhatsAppSender.foregroundApp()).matches("(?i).*(?:photos|gallery).*");
            boolean ok = photos ? ScreenGestures.swipe("right") : WhatsAppSender.global(AccessibilityService.GLOBAL_ACTION_BACK);
            s.remember(heard, (ok ? "swiped back" : "could not swipe back") + (photos ? " to the last photo" : ""));
            s.endInteraction();
            return;
        }
        AppMatcher.App app = how.isEmpty() || how.equals(ScrollWords.SWIPE_UP) ? null : AppMatcher.match(how, s.launcherApps());
        if (app == null || app.packageName.equals(WhatsAppSender.foregroundApp())) { page(s, heard, down); return; }
        Intent launch = s.getPackageManager().getLaunchIntentForPackage(app.packageName);
        if (launch == null) { s.remember(heard, app.label + " cannot be opened"); s.say("Boss, " + app.label + " cannot be opened.", s::endInteraction); return; }
        s.remember(heard, "opened " + app.label + " to scroll");
        AppOpener.open(s, launch);
        int turn = s.turn;
        ScreenSettle.afterLaunch(s.main, app.packageName, 5000, 1000, () -> { if (mine(s, turn)) page(s, heard, down); });
    }

    /** Apps whose next one is a swipe to the left, also while they play sound: photos, stories, statuses. */
    private static final Pattern PAGES = Pattern.compile("com\\.(?:instagram|facebook|snapchat|whatsapp)\\b.*|.*(?:photos|gallery).*");

    /** The next or previous song or video of what is playing, else the next or previous photo, story or page. */
    static void item(WakeWordService s, String heard, boolean next) {
        String way = next ? "next" : "previous";
        if (playing() && !pages()) {
            s.remember(heard, "media " + way);
            s.main.postDelayed(() -> MediaKeys.send(s, way), 300); // after Jarvis gives the sound back
            s.endInteraction();
            return;
        }
        boolean ok = ScreenGestures.swipe(next ? "left" : "right");
        s.remember(heard, ok ? "swiped to the " + way + " one" : "could not swipe to the " + way + " one");
        if (ok) s.endInteraction(); else s.say("Boss, I can't swipe here.", s::endInteraction);
    }

    /** Photos, stories or statuses are in front (not the chats and feeds of the same apps, which scroll up and down). */
    static boolean pages() { return WhatsAppSender.running() && PAGES.matcher(String.valueOf(WhatsAppSender.foregroundApp())).matches() && !ScrollMove.hasList(); }

    /** What is on screen says what "the next one" means: reels, a photo or story, or something that plays. */
    static boolean clear() { return WhatsAppSender.running() && (ScrollMove.onReels() || pages()) || playing(); }

    private static boolean playing() {
        WakeWordService s = WakeWordService.running();
        AudioManager am = s == null ? null : (AudioManager) s.getSystemService(Context.AUDIO_SERVICE);
        return am != null && am.isMusicActive();
    }

    /** What is on screen, in a few words for the online AI: what "next" and "back" mean there. Never anything written on it. */
    static String kind() {
        if (WhatsAppSender.running() && ScrollMove.onReels()) return "short videos one after the other are on screen: next is the one after, back or previous the one before";
        return pages() ? "one photo or story fills the screen" : playing() ? "a video or music is playing" : "";
    }

    /** "Next" and "previous" while Shorts or Reels are on screen: the next one, not the music player's next song. */
    static boolean isReel(VoiceCommand c) { return c.target.matches("next|previous") && WhatsAppSender.running() && ScrollMove.onReels(); }

    static void reel(WakeWordService s, String heard, boolean next) {
        String way = next ? "next" : "previous";
        ScrollMove.reel(next, told(s, r -> {
            s.remember(heard, r == ScrollMove.MOVED ? "showed the " + way + " reel" : "could not show the " + way + " reel; screen: " + WhatsAppSender.describeScreen());
            if (r == ScrollMove.MOVED) s.endInteraction(); else s.say("Boss, the " + way + " one didn't come.", s::endInteraction);
        }));
    }

    private static void page(WakeWordService s, String heard, boolean down) {
        String way = down ? "down" : "up";
        ScrollMove.page(down, told(s, r -> {
            s.remember(heard, r == ScrollMove.MOVED ? "scrolled " + way : r == ScrollMove.END ? "scroll " + way + ": already at the " + (down ? "end" : "top") : "could not scroll; screen: " + WhatsAppSender.describeScreen());
            if (r == ScrollMove.MOVED) s.endInteraction();
            else s.say(r == ScrollMove.NONE ? "Boss, I can't scroll here." : down ? "That's the end, Boss." : "This is the top, Boss.", s::endInteraction);
        }));
    }

    /** Drops the answer when Jarvis was stopped or asked something else meanwhile. */
    private static IntConsumer told(WakeWordService s, IntConsumer then) {
        int turn = s.turn;
        return r -> { if (mine(s, turn)) then.accept(r); };
    }

    private static boolean mine(WakeWordService s, int turn) { return turn == s.turn && s.mode == WakeWordService.Mode.RESPONDING; }
}
