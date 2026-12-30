package com.growthos.jarvis;

import android.accessibilityservice.GestureDescription;
import android.graphics.Path;
import android.graphics.Rect;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntConsumer;

/**
 * One page down or up in the app on screen, and a look at whether it really moved. Android's "scroll" can answer yes and move
 * only a little (an app's top bar folds away first) or not at all: "scroll down" on YouTube went a little once and then never
 * again. So the words in the list and their places are compared before and after; when it moved less than {@link #ENOUGH} of
 * the list, a finger swipe does it. A list caught like that is swiped at once the next time.
 * Shorts and reels aren't lists for Android: there one swipe brings the next or the previous one.
 * Main thread. The comparing is plain Java (ScrollMoveTest).
 */
final class ScrollMove {
    private ScrollMove() { }

    /** What came of it: it moved; there is a list but it is at its end; nothing here scrolls. */
    static final int MOVED = 1, END = 0, NONE = -1;

    /** Part of the list's height that counts as a real scroll. */
    static final float ENOUGH = 0.4f;
    /** Fewer pixels than this is no move; {@link #PAGE} = other items are there now; {@link #UNKNOWN} = no words to compare. */
    static final int MIN_PX = 24, PAGE = Integer.MAX_VALUE, UNKNOWN = -1;
    private static final long LOOK_MS = 450, FAST_LOOK_MS = 280, AGAIN_MS = 250, SWIPE_MS = 350, FLICK_MS = 110, REEL_MS = 220;
    private static final int MAX_NODES = 400;

    /** Lists whose "scroll" was caught not moving (app and list id). */
    private static final Set<String> lazy = new HashSet<>();

    /** Scrolls one page, then says what came of it. */
    static void page(boolean down, IntConsumer done) { page(down, false, done); }

    /** fast: on the way to the top or the end of a list, with shorter looks and a flick instead of a slow swipe. */
    static void page(boolean down, boolean fast, IntConsumer done) {
        WhatsAppSender s = WhatsAppSender.service();
        AccessibilityNodeInfo root = s == null ? null : s.appRoot();
        if (root == null) { done.accept(NONE); return; }
        AccessibilityNodeInfo list = WhatsAppSender.biggestScrollable(root, 0);
        if (onReels(root) && small(list, root)) { reel(down, done); return; }
        new Move(s, root, list, down, fast, done).start();
    }

    /** One page: Android's scroll, a look, and up to two swipes when that wasn't enough. */
    private static final class Move {
        final WhatsAppSender s;
        final boolean down, isList, atEnd;
        final long lookMs, swipeMs;
        final IntConsumer done;
        final Rect area;
        final String name;
        final List<int[]> inner = new ArrayList<>();
        Map<String, int[]> before;
        boolean asked, little;

        Move(WhatsAppSender s, AccessibilityNodeInfo root, AccessibilityNodeInfo list, boolean down, boolean fast, IntConsumer done) {
            this.s = s; this.down = down; this.done = done;
            lookMs = fast ? FAST_LOOK_MS : LOOK_MS;
            swipeMs = fast ? FLICK_MS : SWIPE_MS;
            isList = list != null;
            area = area(list, root);
            name = name(root, list);
            before = words(isList ? list : root);
            if (isList) innerLists(list, inner, 0);
            atEnd = isList && AgentFind.stuck(down ? "down" : "up", offers(list, true), offers(list, false));
            asked = isList && !atEnd && !lazy.contains(name) && act(list, down);
        }

        void start() {
            if (atEnd && !down) done.accept(END); // a finger pulling down at the top would reload the page
            else if (asked) look(lookMs, m -> {
                if (enough(m, area.height()) || m == UNKNOWN) { done.accept(MOVED); return; }
                // Nothing yet may only be a slow app: one more look before the finger does it, so it never goes two pages.
                look(m > 0 ? 0 : AGAIN_MS, again -> {
                    if (enough(again, area.height())) { done.accept(MOVED); return; }
                    little = again > 0;
                    swipe(1);
                });
            });
            else swipe(1);
        }

        private void swipe(int nth) {
            before = words(listNow());
            int[] y = finger(area.top, area.bottom, inner, down, nth > 1);
            boolean sent = ScrollMove.swipe(s, area.centerX(), y[0], y[1], swipeMs);
            look(swipeMs + LOOK_MS, m -> {
                if (m == 0 && nth < 2 && !atEnd) { swipe(2); return; } // the first one can be lost on a list inside the list
                if (m > 0 && asked && lazy.add(name)) CommandLog.logcat("scroll: " + name + " moves only by swipe");
                done.accept(m > 0 || little || m == UNKNOWN && sent ? MOVED : isList ? END : NONE);
            });
        }

        private void look(long ms, IntConsumer then) {
            Runnable r = () -> then.accept(moved(before, words(listNow()), area.top, area.bottom, down));
            if (ms <= 0) r.run(); else WhatsAppSender.main.postDelayed(r, ms);
        }
    }

    /** The next or the previous short or reel: one swipe, and once more when nothing changed. */
    static void reel(boolean next, IntConsumer done) { reel(next, done, false); }

    private static void reel(boolean next, IntConsumer done, boolean again) {
        WhatsAppSender s = WhatsAppSender.service();
        AccessibilityNodeInfo root = s == null ? null : s.appRoot();
        if (root == null) { done.accept(NONE); return; }
        Rect area = area(null, root);
        Map<String, int[]> before = words(root);
        int[] y = finger(area.top, area.bottom, new ArrayList<>(), next, again);
        swipe(s, area.centerX(), y[0], y[1], REEL_MS);
        WhatsAppSender.main.postDelayed(() -> {
            if (before.isEmpty() || otherReel(before, words(WhatsAppSender.controlRoot()))) done.accept(MOVED);
            else if (!again) reel(next, done, true);
            else done.accept(END);
        }, REEL_MS + LOOK_MS);
    }

    /** True while YouTube Shorts or Instagram Reels fill the screen. */
    static boolean onReels() { return onReels(WhatsAppSender.controlRoot()); }

    private static final String[] REELS = {"com.google.android.youtube:id/reel_recycler", "com.google.android.youtube:id/reel_player_page_container", "com.instagram.android:id/clips_viewer_view_pager"};

    private static boolean onReels(AccessibilityNodeInfo root) {
        CharSequence pkg = root == null ? null : root.getPackageName();
        if (pkg == null) return false;
        for (String id : REELS) {
            if (!id.startsWith(pkg + ":")) continue;
            List<AccessibilityNodeInfo> l = root.findAccessibilityNodeInfosByViewId(id);
            if (l != null) for (AccessibilityNodeInfo n : l) if (n != null && n.isVisibleToUser()) return true;
        }
        return false;
    }

    /** True when a list that scrolls up and down takes up a good part of the screen: chats, a feed, search results. */
    static boolean hasList() {
        AccessibilityNodeInfo root = WhatsAppSender.controlRoot();
        return root != null && !small(WhatsAppSender.biggestScrollable(root, 0), root);
    }

    /** True for a list that was caught not moving: {@link WhatsAppSender#scroll} swipes there at once. */
    static boolean needsSwipe(AccessibilityNodeInfo root, AccessibilityNodeInfo list) { return lazy.contains(name(root, list)); }

    // ---- The parts ----

    private static boolean act(AccessibilityNodeInfo list, boolean down) {
        return list.performAction(down ? AccessibilityNodeInfo.ACTION_SCROLL_FORWARD : AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD);
    }

    private static boolean offers(AccessibilityNodeInfo list, boolean forward) {
        return list.getActionList().contains(forward ? AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD : AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD);
    }

    /** One finger from y to y2. Told to {@link TouchWatch}, so it isn't taken for the owner's. */
    static boolean swipe(WhatsAppSender s, float x, float y, float y2, long ms) {
        Path p = new Path();
        p.moveTo(x, y);
        p.lineTo(x, y2);
        TouchWatch.own(ms);
        return s.dispatchGesture(new GestureDescription.Builder().addStroke(new GestureDescription.StrokeDescription(p, 0, ms)).build(), null, null);
    }

    /** The list on screen now, or the whole screen. */
    private static AccessibilityNodeInfo listNow() {
        AccessibilityNodeInfo root = WhatsAppSender.controlRoot(), list = WhatsAppSender.biggestScrollable(root, 0);
        return list != null ? list : root;
    }

    /** Top and bottom of the lists inside this one that scroll up and down by themselves. */
    private static void innerLists(AccessibilityNodeInfo n, List<int[]> out, int depth) {
        if (depth > 25 || out.size() >= 4) return;
        for (int i = 0; i < n.getChildCount(); i++) {
            AccessibilityNodeInfo c = n.getChild(i);
            if (c == null) continue;
            if (c.isScrollable() && c.isVisibleToUser() && !WhatsAppSender.sideways(c)) { Rect r = new Rect(); c.getBoundsInScreen(r); out.add(new int[] {r.top, r.bottom}); }
            else innerLists(c, out, depth + 1);
        }
    }

    private static Rect area(AccessibilityNodeInfo list, AccessibilityNodeInfo root) {
        Rect r = new Rect();
        (list != null ? list : root).getBoundsInScreen(r);
        if (r.isEmpty()) root.getBoundsInScreen(r);
        return r;
    }

    /** True when there is no list, or only one that takes up little of the screen. */
    private static boolean small(AccessibilityNodeInfo list, AccessibilityNodeInfo root) {
        return list == null || area(list, root).height() * 4 < area(null, root).height();
    }

    private static String name(AccessibilityNodeInfo root, AccessibilityNodeInfo list) {
        if (list == null) return "";
        return root.getPackageName() + "/" + (list.getViewIdResourceName() == null ? list.getClassName() : list.getViewIdResourceName());
    }

    /** Words on screen that appear once, with their top and bottom edge. Password boxes and clocks ("0:42") are left out. */
    private static Map<String, int[]> words(AccessibilityNodeInfo from) {
        Map<String, int[]> out = new HashMap<>();
        Set<String> twice = new HashSet<>();
        collect(from, out, twice, new int[1], 0, new Rect());
        for (String t : twice) out.remove(t);
        return out;
    }

    private static void collect(AccessibilityNodeInfo n, Map<String, int[]> out, Set<String> twice, int[] count, int depth, Rect r) {
        if (n == null || depth > 40 || count[0]++ >= MAX_NODES) return;
        CharSequence t = n.isPassword() ? null : n.getText() != null && n.getText().length() > 0 ? n.getText() : n.getContentDescription();
        if (t != null && n.isVisibleToUser() && tells(t.toString())) {
            String k = t.length() > 80 ? t.toString().substring(0, 80) : t.toString();
            n.getBoundsInScreen(r);
            if (out.put(k, new int[] {r.top, r.bottom}) != null) twice.add(k);
        }
        for (int i = 0; i < n.getChildCount(); i++) collect(n.getChild(i), out, twice, count, depth + 1, r);
    }

    // ---- Plain Java (ScrollMoveTest) ----

    /** False for words that change by themselves: a video's clock, a counter. */
    static boolean tells(String words) { return words.matches("(?s).*\\p{L}.*") && !words.matches("(?i)\\s*\\d+\\s*(?:s|sec|secs|seconds?|m|min|mins|minutes?|h|hours?)(?:\\s.*)?"); }

    /**
     * Where the finger goes, from and to: up the screen to go down, away from the edges where Android has its own gestures. It
     * starts outside a smaller list inside this one (a shelf in YouTube's results), which would keep the swipe for itself.
     */
    static int[] finger(int top, int bottom, List<int[]> inner, boolean down, boolean second) {
        int h = bottom - top, room = h * 45 / 100;
        int from = down ? top + h * (second ? 60 : 75) / 100 : top + h * (second ? 40 : 25) / 100;
        for (int[] in : inner) {
            if (from < in[0] || from > in[1]) continue;
            if (down && in[0] - top >= room) from = in[0] - h / 50;
            else if (!down && bottom - in[1] >= room) from = in[1] + h / 50;
        }
        return new int[] {from, down ? Math.max(from - h / 2, top + h / 16) : Math.min(from + h / 2, bottom - h / 16)};
    }

    static boolean enough(int moved, int height) { return moved >= height * ENOUGH; }

    /**
     * How many pixels the list went the way that was asked: 0 = not at all, PAGE = other items are there now, UNKNOWN = no words
     * to compare. An edge that sits on the list's own edge is cut off there and doesn't move, so the other edge counts.
     */
    static int moved(Map<String, int[]> before, Map<String, int[]> now, int top, int bottom, boolean down) {
        if (before.isEmpty() || now.isEmpty()) return UNKNOWN;
        int best = 0, gone = 0, fresh = 0;
        for (Map.Entry<String, int[]> e : before.entrySet()) {
            int[] b = e.getValue(), n = now.get(e.getKey());
            if (n == null) { gone++; continue; }
            boolean topSeen = b[0] > top && n[0] > top, bottomSeen = b[1] < bottom && n[1] < bottom;
            if (!topSeen && !bottomSeen) continue;
            int d = topSeen ? b[0] - n[0] : b[1] - n[1];
            best = Math.max(best, down ? d : -d);
        }
        for (String k : now.keySet()) if (!before.containsKey(k)) fresh++;
        if (gone >= 2 && fresh >= 2 && gone * 2 >= before.size()) return PAGE;
        return best >= MIN_PX ? best : 0;
    }

    /** Another short or reel is showing: its words left and others came. */
    static boolean otherReel(Map<String, int[]> before, Map<String, int[]> now) {
        int gone = 0, fresh = 0;
        for (String k : before.keySet()) if (!now.containsKey(k)) gone++;
        for (String k : now.keySet()) if (!before.containsKey(k)) fresh++;
        return Math.min(gone, fresh) >= (before.size() <= 4 ? 1 : 2);
    }
}
