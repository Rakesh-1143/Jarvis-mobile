package com.growthos.jarvis;

import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.FrameLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import static com.growthos.jarvis.AgentScreen.labelOf;

/**
 * "Show numbers": puts a number on every button and box on screen, then "5" or "tap 5" taps it. Works without internet.
 * {@link ScreenAgent} takes the voice command. Main thread only.
 */
final class TapNumbers {
    private static final Handler main = new Handler(Looper.getMainLooper());

    private static View numbersView;
    private static List<AccessibilityNodeInfo> numbered;
    private static final Runnable autoHide = TapNumbers::hide;
    private static String numberedPkg;
    private static long numbersShownAt, stayMs;
    private static int most;
    /** The voice turn waiting for a number; while it is open, numbers are redrawn for the new screen. */
    private static VoiceBus.Turn numbersTurn;
    private static final Runnable redraw = () -> {
        VoiceBus.Turn t = numbersTurn;
        if (numbersView == null && t != null && t.active()) showNumbers();
    };

    /**
     * Called by Jarvis control when a new window or app comes to the front. Old numbers would sit on the wrong
     * buttons, so they are removed at once, and drawn again for the new screen if Jarvis is still waiting for a number.
     */
    static void windowChanged(CharSequence pkg, CharSequence cls) {
        main.post(() -> {
            if (numbersView == null) return;
            String p = pkg == null ? "" : pkg.toString();
            String c = cls == null ? "" : cls.toString();
            WhatsAppSender s = WhatsAppSender.service();
            if (s != null && p.equals(s.getPackageName())) return; // our own overlay or popup
            if (p.equals("com.android.systemui") || c.contains("InputMethod") || c.contains("SoftInputWindow")) return; // shade, keyboard
            if (p.equals(numberedPkg) && SystemClock.elapsedRealtime() - numbersShownAt < 800) return; // the window we just numbered
            removeNumbersView();
            main.removeCallbacks(redraw);
            main.postDelayed(redraw, 900);
        });
    }

    /**
     * Shows numbers (at most this many) and asks which one to tap; keeps going (up to 10 taps) until the user says done.
     * The numbers go away by themselves after stayMs.
     */
    static void start(VoiceBus.Turn turn, int most, long stayMs) { TapNumbers.most = most; TapNumbers.stayMs = stayMs; numbersRound(turn, 0); }

    /** "5" or "tap 5" while the numbers are on the screen: taps it. False when it is no number, or none are shown. */
    static boolean take(String heard, VoiceBus.Turn turn) {
        int k = numbered == null ? 0 : AgentRules.tapNumber(heard);
        if (k > 0) tapNumber(k, turn, 0);
        return k > 0;
    }

    private static void numbersRound(VoiceBus.Turn turn, int round) {
        if (!turn.active()) { hide(); return; }
        numbersTurn = turn;
        int n = showNumbers();
        if (n == 0) { turn.say("Boss, I see nothing to tap here."); return; }
        if (round >= 10) { turn.say("Numbers are on the screen, Boss. Say Hey Jarvis and a number."); return; }
        turn.ask(round == 0 ? "Which number, Boss?" : "Next number?", ans -> {
            numbersTurn = null;
            int k = AgentRules.tapNumber(ans);
            if (k > 0) { tapNumber(k, turn, round + 1); return; }
            String t = AgentRules.clean(ans);
            if (t.matches("(?:scroll |go )?(?:down|up)(?: more)?")) {
                WhatsAppSender.scroll(!t.contains("up"));
                main.postDelayed(() -> numbersRound(turn, round + 1), 900);
                return;
            }
            if (t.matches("(?:go )?back")) { WhatsAppSender.back(); main.postDelayed(() -> numbersRound(turn, round + 1), 900); return; }
            hide();
            if (AgentRules.isStop(ans) || AgentRules.hideNumbers(ans) || t.matches("(?:done|ok|okay|thanks|thank you|nothing|no)(?: boss| jarvis)?")) turn.done();
            else turn.say("Boss, say a number to tap. Numbers are off now.");
        });
    }

    private static void tapNumber(int k, VoiceBus.Turn turn, int round) {
        List<AccessibilityNodeInfo> list = numbered;
        if (list == null || k > list.size()) { turn.say("Boss, there is no number " + k + "."); return; }
        AccessibilityNodeInfo n = list.get(k - 1);
        hide();
        String label = labelOf(n);
        Runnable tap = () -> {
            boolean ok = n.refresh() && WhatsAppSender.controlRoot() != null && WhatsAppSender.clickNode(n);
            if (!ok) { turn.say("Boss, I couldn't tap number " + k + "."); return; }
            main.postDelayed(() -> numbersRound(turn, round), 1200);
        };
        if (AgentRules.sensitive(RiskWords.check(label, n.getViewIdResourceName()))) {
            turn.ask("That is " + label + ". Shall I tap it, Boss?", ans -> { if (VoiceCommand.isYes(ans)) tap.run(); else turn.say("Okay Boss, not tapped."); });
        } else tap.run();
    }

    /** Puts a yellow number on each button, box and switch on screen. Returns how many. */
    private static int showNumbers() {
        removeNumbersView();
        WhatsAppSender s = WhatsAppSender.service();
        AccessibilityNodeInfo root = WhatsAppSender.controlRoot();
        if (s == null || root == null) return 0;
        List<AccessibilityNodeInfo> targets = new ArrayList<>();
        collectTargets(root, targets, 0);
        if (targets.isEmpty()) return 0;
        FrameLayout layer = new FrameLayout(s);
        float dp = s.getResources().getDisplayMetrics().density;
        for (int i = 0; i < targets.size(); i++) {
            Rect r = new Rect();
            targets.get(i).getBoundsInScreen(r);
            TextView b = new TextView(s);
            b.setText(String.valueOf(i + 1));
            b.setTextColor(0xFF000000);
            b.setTextSize(13);
            b.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            b.setPadding((int) (5 * dp), (int) (1 * dp), (int) (5 * dp), (int) (1 * dp));
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(0xF2FFD54F);
            bg.setCornerRadius(6 * dp);
            bg.setStroke((int) dp, 0xFF000000);
            b.setBackground(bg);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT);
            lp.leftMargin = Math.max(0, r.left);
            lp.topMargin = Math.max(0, r.top);
            layer.addView(b, lp);
        }
        WindowManager.LayoutParams lp = ScreenAgent.overlayParams(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
        try { ScreenAgent.wm(s).addView(layer, lp); } catch (Exception e) { return 0; }
        numbersView = layer;
        numbered = targets;
        numberedPkg = root.getPackageName() == null ? "" : root.getPackageName().toString();
        numbersShownAt = SystemClock.elapsedRealtime();
        main.removeCallbacks(autoHide);
        main.postDelayed(autoHide, stayMs);
        return targets.size();
    }

    static void hide() {
        main.removeCallbacks(autoHide);
        main.removeCallbacks(redraw);
        numbersTurn = null;
        removeNumbersView();
    }

    /** Takes the numbers off the screen (keeps the round going). */
    private static void removeNumbersView() {
        View v = numbersView;
        numbersView = null;
        numbered = null;
        WhatsAppSender s = WhatsAppSender.service();
        if (v != null && s != null) try { ScreenAgent.wm(s).removeView(v); } catch (Exception ex) { ErrorLog.ignored("TapNumbers.removeNumbersView", ex); }
    }

    private static void collectTargets(AccessibilityNodeInfo n, List<AccessibilityNodeInfo> out, int depth) {
        if (n == null || depth > 40 || out.size() >= most) return;
        if (n.isVisibleToUser() && !n.isPassword() && (n.isClickable() || n.isEditable() || n.isCheckable() || n.isLongClickable())) {
            Rect r = new Rect(); n.getBoundsInScreen(r);
            if (r.width() > 8 && r.height() > 8) { out.add(n); }
        }
        for (int i = 0; i < n.getChildCount(); i++) collectTargets(n.getChild(i), out, depth + 1);
    }

    private TapNumbers() { }
}
