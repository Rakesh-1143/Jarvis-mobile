package com.growthos.jarvis;

import android.accessibilityservice.GestureDescription;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.FrameLayout;
import android.widget.TextView;
import static com.growthos.jarvis.AgentScreen.labelOf;

/**
 * "Show grid", like Google Voice Access: the screen is split into 12 numbered squares (3 across, 4 down), for things
 * with no button of their own (a spot on a photo, a map, a game). Then "tap 7", "double tap 7", "long press 7",
 * "swipe left on 7", "scroll down on 7"; "hide grid" closes it, and it goes away when the screen changes.
 * The grid is an accessibility overlay that lets every touch through. Never over money or password apps (no
 * controlRoot there, and offLimitsOnScreen for split screen), never on a password box, and a square on a send, pay,
 * delete or call button asks first. Main thread only.
 */
final class ScreenGrid {
    static final int COLS = 3, ROWS = 4;
    private static final long STAY_MS = 2 * 60 * 1000L;
    private static Handler main; // made when first used: unit tests have no main looper
    private static View gridView;
    private static int[] box; // the grid on screen: left, top, right, bottom
    private static String gridPkg = "";
    private static long shownAt;
    /** The voice turn waiting for a square; while it is open, the grid comes back on the new screen. */
    private static VoiceBus.Turn waiting;
    private static final Runnable autoHide = ScreenGrid::hide;

    private ScreenGrid() { }

    private static Handler main() { if (main == null) main = new Handler(Looper.getMainLooper()); return main; }

    static boolean showing() { return gridView != null; }

    /** "show grid", and while the grid shows "tap 7", "swipe left on 7", "hide grid"... True when taken. */
    static boolean command(String heard, VoiceBus.Turn turn) {
        if (ScreenNumberWords.showGrid(heard)) { TapNumbers.hide(); round(turn, 0); return true; }
        if (gridView == null) return false;
        if (ScreenNumberWords.hideGrid(heard)) { hide(); turn.done(); return true; }
        ScreenNumberWords.Act a = ScreenNumberWords.gridAct(heard);
        if (a == null) return false;
        act(a, turn, -1);
        return true;
    }

    private static void round(VoiceBus.Turn turn, int round) {
        if (!turn.active()) return;
        if (gridView == null && !draw()) { turn.say("Boss, I can't put a grid on this screen."); return; }
        if (round >= 10) { turn.say("The grid is on the screen, Boss. Say Hey Jarvis and a square."); return; }
        waiting = turn;
        turn.ask(round == 0 ? "Grid is on, Boss. Which square?" : "Next square?", ans -> {
            waiting = null;
            ScreenNumberWords.Act a = ScreenNumberWords.gridAct(ans);
            if (a != null) { act(a, turn, round + 1); return; }
            hide();
            if (ScreenNumberWords.hideGrid(ans) || AgentRules.isStop(ans) || AgentRules.clean(ans).matches("(?:done|ok|okay|thanks|thank you|nothing|no)(?: boss| jarvis)?")) turn.done();
            else turn.say("Boss, say a square number. The grid is off now.");
        });
    }

    /** Does one action on square a.n; then the next round (round >= 0) or the end of the turn (round < 0). */
    private static void act(ScreenNumberWords.Act a, VoiceBus.Turn turn, int round) {
        WhatsAppSender s = WhatsAppSender.service();
        int[] b = gridBox(s);
        int[] cell = b == null ? null : ScreenNumberWords.cell(a.n, COLS, ROWS, b[0], b[1], b[2], b[3]);
        if (cell == null) { turn.say("Boss, there is no square " + a.n + ". Say 1 to " + (COLS * ROWS) + "."); return; }
        AccessibilityNodeInfo[] seen = new AccessibilityNodeInfo[1];
        if (!look(s, cell, a, turn, seen)) return;
        AccessibilityNodeInfo under = seen[0];
        if (under == null || !TapNumbers.risky(under)) { go(s, a, cell, b, turn, round); return; }
        String label = labelOf(under);
        TapRecheck before = TapRecheck.of(under);
        turn.ask("That is " + (label.isEmpty() ? "a button that can't be undone" : label) + ". Shall I do it, Boss?", ans -> {
            if (!VoiceCommand.isYes(ans)) { turn.say("Okay Boss, left it."); return; }
            // The screen may have changed while Jarvis asked: look again, and only touch the same thing.
            int[] b2 = gridBox(s);
            int[] cell2 = b2 == null ? null : ScreenNumberWords.cell(a.n, COLS, ROWS, b2[0], b2[1], b2[2], b2[3]);
            AccessibilityNodeInfo[] again = new AccessibilityNodeInfo[1];
            if (cell2 != null && !look(s, cell2, a, turn, again)) return;
            AccessibilityNodeInfo now = again[0];
            if (now == null || !TapRecheck.same(before, TapRecheck.of(now))) {
                if (round >= 0) turn.sayThen(TapRecheck.CHANGED, () -> round(turn, round)); // grid back on, "Next square?"
                else turn.say(gridView != null ? TapRecheck.CHANGED : "Boss, the screen changed, so I didn't tap. Say show grid again.");
                return;
            }
            go(s, a, cell2, b2, turn, round);
        });
    }

    /** The grid on screen, or the whole screen when the grid went with the old screen. */
    private static int[] gridBox(WhatsAppSender s) {
        if (box != null) return box;
        if (s == null) return null;
        int[] sz = ScreenGestures.screenSize(s);
        return new int[]{0, 0, sz[0], sz[1]};
    }

    /**
     * Looks at the screen now: out[0] = the smallest thing under the middle of the square (null: nothing). False, after
     * saying why, when this screen is off-limits (money or password apps, split screen too) or the square is on a password box.
     */
    private static boolean look(WhatsAppSender s, int[] cell, ScreenNumberWords.Act a, VoiceBus.Turn turn, AccessibilityNodeInfo[] out) {
        AccessibilityNodeInfo root = WhatsAppSender.controlRoot();
        if (s == null || root == null || ScreenGestures.offLimitsOnScreen(s)) { hide(); turn.say("Boss, I don't touch this screen."); return false; }
        int[] mid = ScreenNumberWords.middle(cell);
        AccessibilityNodeInfo under = at(root, mid[0], mid[1], 0);
        if (under != null && under.isPassword()) { turn.say("Boss, square " + a.n + " is on a password box. I don't touch those."); return false; }
        out[0] = under;
        return true;
    }

    private static void go(WhatsAppSender s, ScreenNumberWords.Act a, int[] cell, int[] b, VoiceBus.Turn turn, int round) {
        if (!gesture(s, a, cell, b)) { turn.say("Boss, I couldn't do that on square " + a.n + "."); return; }
        if (round < 0) turn.done(); else main().postDelayed(() -> round(turn, round), 1000);
    }

    private static boolean gesture(WhatsAppSender s, ScreenNumberWords.Act a, int[] cell, int[] b) {
        int[] m = ScreenNumberWords.middle(cell);
        GestureDescription.Builder g = new GestureDescription.Builder();
        Path p = new Path();
        p.moveTo(m[0], m[1]);
        switch (a.kind) {
            case "hold": g.addStroke(new GestureDescription.StrokeDescription(p, 0, 800)); break;
            case "double": {
                Path p2 = new Path(); p2.moveTo(m[0], m[1]);
                g.addStroke(new GestureDescription.StrokeDescription(p, 0, 40)).addStroke(new GestureDescription.StrokeDescription(p2, 140, 40));
                break;
            }
            case "swipe": {
                int[] w = ScreenNumberWords.swipe(cell, a.dir, b[0], b[1], b[2], b[3]);
                p.lineTo(w[2], w[3]);
                g.addStroke(new GestureDescription.StrokeDescription(p, 0, 300));
                break;
            }
            default: g.addStroke(new GestureDescription.StrokeDescription(p, 0, 60));
        }
        try { return s.dispatchGesture(g.build(), null, null); } catch (Exception e) { ErrorLog.ignored("ScreenGrid.gesture", e); return false; }
    }

    /** The smallest thing on screen under the point (what a tap there would land on). */
    private static AccessibilityNodeInfo at(AccessibilityNodeInfo n, int x, int y, int depth) {
        if (n == null || depth > 40 || !n.isVisibleToUser()) return null;
        Rect r = new Rect(); n.getBoundsInScreen(r);
        if (!r.contains(x, y)) return null;
        for (int i = n.getChildCount() - 1; i >= 0; i--) { AccessibilityNodeInfo c = at(n.getChild(i), x, y, depth + 1); if (c != null) return c; }
        return n;
    }

    /** Draws the 12 squares over the whole screen. False when Jarvis control is off or this app is off-limits. */
    private static boolean draw() {
        removeView();
        WhatsAppSender s = WhatsAppSender.service();
        AccessibilityNodeInfo root = WhatsAppSender.controlRoot();
        if (s == null || root == null) return false;
        int[] size = ScreenGestures.screenSize(s);
        int[] b = {0, 0, size[0], size[1]};
        float dp = s.getResources().getDisplayMetrics().density;
        FrameLayout layer = new FrameLayout(s);
        for (int k = 1; k <= COLS * ROWS; k++) {
            int[] c = ScreenNumberWords.cell(k, COLS, ROWS, b[0], b[1], b[2], b[3]);
            View frame = new View(s);
            GradientDrawable line = new GradientDrawable();
            line.setColor(0x00000000);
            line.setStroke((int) Math.max(2, 2 * dp), 0xCCFFD54F);
            frame.setBackground(line);
            FrameLayout.LayoutParams fp = new FrameLayout.LayoutParams(c[2] - c[0], c[3] - c[1]);
            fp.leftMargin = c[0];
            fp.topMargin = c[1];
            layer.addView(frame, fp);
            TextView t = new TextView(s);
            t.setText(String.valueOf(k));
            t.setTextColor(0xFF000000);
            t.setTextSize(20);
            t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            t.setGravity(Gravity.CENTER);
            t.setPadding((int) (8 * dp), (int) (2 * dp), (int) (8 * dp), (int) (2 * dp));
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(0xE6FFD54F);
            bg.setCornerRadius(8 * dp);
            bg.setStroke((int) dp, 0xFF000000);
            t.setBackground(bg);
            FrameLayout.LayoutParams tp = new FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT);
            int[] m = ScreenNumberWords.middle(c);
            tp.leftMargin = Math.max(0, m[0] - (int) (18 * dp));
            tp.topMargin = Math.max(0, m[1] - (int) (16 * dp));
            layer.addView(t, tp);
        }
        WindowManager.LayoutParams lp = ScreenAgent.overlayParams(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
        try { ScreenAgent.wm(s).addView(layer, lp); } catch (Exception e) { ErrorLog.ignored("ScreenGrid.draw", e); return false; }
        gridView = layer;
        box = b;
        gridPkg = root.getPackageName() == null ? "" : root.getPackageName().toString();
        shownAt = SystemClock.elapsedRealtime();
        main().removeCallbacks(autoHide);
        main().postDelayed(autoHide, STAY_MS);
        return true;
    }

    private static final Runnable redraw = () -> {
        VoiceBus.Turn t = waiting;
        if (gridView == null && t != null && t.active()) draw();
    };

    /** A new window or app came to the front: the squares would point at the old screen, so the grid goes (and comes back if a square is awaited). */
    static void windowChanged(CharSequence pkg, CharSequence cls) {
        main().post(() -> {
            if (gridView == null || !TapNumbers.otherWindow(pkg, cls, gridPkg, shownAt)) return;
            removeView();
            main().removeCallbacks(redraw);
            main().postDelayed(redraw, 900);
        });
    }

    static void hide() {
        if (main != null) { main.removeCallbacks(autoHide); main.removeCallbacks(redraw); }
        waiting = null;
        removeView();
    }

    private static void removeView() {
        View v = gridView;
        gridView = null;
        box = null;
        WhatsAppSender s = WhatsAppSender.service();
        if (v != null && s != null) try { ScreenAgent.wm(s).removeView(v); } catch (Exception ex) { ErrorLog.ignored("ScreenGrid.removeView", ex); }
    }
}
