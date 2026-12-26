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
import java.util.function.Consumer;
import static com.growthos.jarvis.AgentScreen.labelOf;

/**
 * "Show numbers": puts a number on every button and box on screen, then "5" or "tap 5" taps it. Works without internet.
 * Also, like Google Voice Access: "tap X" with two X on screen numbers just those and asks "Which one?" ({@link TapChoice}),
 * "scroll down on 3" scrolls one list, "long press 3", and "show grid" ({@link ScreenGrid}).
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
    /** What the numbers are on: everything (redrawn for a new screen), the matches for one "tap X", or the lists that scroll. */
    private static final int ALL = 0, PICK = 1, AREAS = 2;
    private static int mode;
    private static int hides; // counts hide(): a redraw planned before a hide is dropped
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
        ScreenGrid.windowChanged(pkg, cls);
        main.post(() -> {
            if (numbersView == null) return;
            if (!otherWindow(pkg, cls, numberedPkg, numbersShownAt)) return;
            removeNumbersView();
            main.removeCallbacks(redraw);
            main.postDelayed(redraw, 900);
        });
    }

    /** False for our own overlay or popup, the notification shade, the keyboard, or the window just numbered (shown at shownAt). */
    static boolean otherWindow(CharSequence pkg, CharSequence cls, String shownPkg, long shownAt) {
        String p = pkg == null ? "" : pkg.toString();
        String c = cls == null ? "" : cls.toString();
        WhatsAppSender s = WhatsAppSender.service();
        if (s != null && p.equals(s.getPackageName())) return false;
        if (p.equals("com.android.systemui") || c.contains("InputMethod") || c.contains("SoftInputWindow")) return false;
        return !(p.equals(shownPkg) && SystemClock.elapsedRealtime() - shownAt < 800);
    }

    /**
     * Shows numbers (at most this many) and asks which one to tap; keeps going (up to 10 taps) until the user says done.
     * The numbers go away by themselves after stayMs.
     */
    static void start(VoiceBus.Turn turn, int most, long stayMs) { TapNumbers.most = most; TapNumbers.stayMs = stayMs; mode = ALL; numbersRound(turn, 0); }

    /**
     * Numbers on just these things (the matches for "tap X"), or on everything when only is null, then one question;
     * the number said is tapped (a send/pay/delete button still asks first) and the turn ends. With agent set, "agent"
     * or "agent do this" hands the job to it ("" = as first said). False when there was nothing to number.
     */
    static boolean pick(VoiceBus.Turn turn, List<AccessibilityNodeInfo> only, String question, Consumer<String> agent) {
        hide();
        most = 60;
        stayMs = 60_000;
        mode = PICK;
        if (showNumbers(only) == 0) return false;
        turn.ask(question, ans -> {
            int k = ScreenNumberWords.pick(ans);
            if (k > 0) { tapNumber(k, turn, -1); return; }
            String job = agent == null ? null : ScreenNumberWords.agent(ans);
            hide();
            if (job != null) agent.accept(job);
            else if (AgentRules.isStop(ans) || AgentRules.hideNumbers(ans) || ans == null || ans.trim().isEmpty() || AgentRules.clean(ans).matches("(?:no|nothing|leave it|never mind|none)(?: boss| jarvis)?")) turn.say("Okay Boss.");
            else turn.say("Boss, I didn't hear a number. Numbers are off now.");
        });
        return true;
    }

    /**
     * Grid words, "scroll down on 3" and "long press 3" (ScreenAgent asks this before its own commands). True when taken.
     * With no numbers showing, "scroll down on 3" first puts numbers on the lists that scroll and asks which.
     */
    static boolean command(String heard, VoiceBus.Turn turn) {
        if (ScreenGrid.command(heard, turn)) return true;
        ScreenNumberWords.Act a = ScreenNumberWords.scrollOn(heard);
        if (a != null && (numbered != null || !ScreenNumberWords.isSwipe(heard))) {
            if (numbered != null) { afterScroll(scrollIn(a), turn); return true; }
            hide();
            List<AccessibilityNodeInfo> areas = new ArrayList<>();
            AccessibilityNodeInfo root = WhatsAppSender.controlRoot();
            if (root != null) collectScrollables(root, areas, 0);
            stayMs = 2 * 60_000;
            mode = AREAS;
            if (areas.isEmpty() || showNumbers(areas) == 0) { turn.say("Boss, nothing on this screen scrolls."); return true; }
            turn.ask("Which list, Boss? Say its number to scroll " + a.dir + ".", ans -> {
                int k = ScreenNumberWords.pick(ans);
                if (k > 0) afterScroll(scrollIn(new ScreenNumberWords.Act("scroll", a.dir, k)), turn); else { hide(); turn.done(); }
            });
            return true;
        }
        int hold = numbered == null ? 0 : ScreenNumberWords.holdNumber(heard);
        if (hold == 0) return false;
        List<AccessibilityNodeInfo> list = numbered;
        if (hold > list.size()) { turn.say("Boss, there is no number " + hold + "."); return true; }
        AccessibilityNodeInfo n = list.get(hold - 1);
        String label = labelOf(n);
        if (risky(n)) {
            TapRecheck before = TapRecheck.of(n);
            turn.ask("That is " + label + ". Shall I press it, Boss?", ans -> {
                if (!VoiceCommand.isYes(ans)) { turn.say("Okay Boss, not pressed."); return; }
                AccessibilityNodeInfo now = still(n, before); // the screen may have changed while Jarvis asked
                if (now == null) { hide(); turn.say("Boss, the screen changed, so I didn't press it. Say show numbers again."); return; }
                longPress(now, hold, turn);
            });
        } else longPress(n, hold, turn);
        return true;
    }

    private static void longPress(AccessibilityNodeInfo n, int k, VoiceBus.Turn turn) {
        boolean ok = n.refresh() && !n.isPassword() && WhatsAppSender.controlRoot() != null && WhatsAppSender.longPressNode(n);
        hide();
        if (ok) turn.done(); else turn.say("Boss, I couldn't press number " + k + ".");
    }

    /** Scrolls the list that number n is in (or is). Null when it worked, else what to say. */
    private static String scrollIn(ScreenNumberWords.Act a) {
        List<AccessibilityNodeInfo> list = numbered;
        if (list == null) return "Boss, the numbers are gone. Say show numbers again.";
        if (a.n > list.size()) return "Boss, there is no number " + a.n + ".";
        AccessibilityNodeInfo t = list.get(a.n - 1);
        boolean vertical = a.dir.equals("up") || a.dir.equals("down");
        if (!t.refresh() || WhatsAppSender.controlRoot() == null) return "Boss, number " + a.n + " is gone.";
        while (t != null && (!t.isScrollable() || vertical && WhatsAppSender.sideways(t))) t = t.getParent();
        if (t == null) return "Boss, number " + a.n + " doesn't scroll.";
        boolean back = a.dir.equals("up") || a.dir.equals("left");
        return t.performAction(back ? AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD : AccessibilityNodeInfo.ACTION_SCROLL_FORWARD) ? null
                : "Boss, number " + a.n + " can't scroll " + a.dir + " any more.";
    }

    /** After a scroll: list numbers stay where they are; numbers on buttons moved with the list, so they are drawn again. */
    private static void afterScroll(String why, VoiceBus.Turn turn) {
        if (why != null) { turn.say(why); return; }
        int h = hides;
        if (mode == ALL && numbersView != null) { removeNumbersView(); main.postDelayed(() -> { if (numbersView == null && mode == ALL && h == hides) showNumbers(null); }, 700); }
        else if (mode == PICK) hide();
        turn.done();
    }

    /** "5" or "tap 5" while the numbers are on the screen: taps it. False when it is no number, or none are shown. */
    static boolean take(String heard, VoiceBus.Turn turn) {
        int k = numbered == null || mode == AREAS ? 0 : AgentRules.tapNumber(heard);
        if (k > 0) tapNumber(k, turn, mode == ALL ? 0 : -1); // the "which one?" numbers: one tap, then done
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
            ScreenNumberWords.Act on = ScreenNumberWords.scrollOn(ans);
            if (on != null) {
                String why = scrollIn(on);
                if (why != null) { hide(); turn.say(why); return; }
                removeNumbersView();
                main.postDelayed(() -> numbersRound(turn, round + 1), 900);
                return;
            }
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
        if (list == null) { hide(); turn.say("Boss, the numbers are gone: the screen changed. Say it again."); return; }
        if (k > list.size()) { hide(); turn.say("Boss, there is no number " + k + "."); return; }
        AccessibilityNodeInfo n = list.get(k - 1);
        hide();
        String label = labelOf(n);
        if (risky(n)) {
            TapRecheck before = TapRecheck.of(n);
            turn.ask("That is " + label + ". Shall I tap it, Boss?", ans -> {
                if (!VoiceCommand.isYes(ans)) { turn.say("Okay Boss, not tapped."); return; }
                AccessibilityNodeInfo now = still(n, before); // the screen may have changed while Jarvis asked
                if (now != null) tap(now, k, turn, round);
                else if (round >= 0) turn.sayThen(TapRecheck.CHANGED, () -> numbersRound(turn, round)); // fresh numbers, "Next number?"
                else turn.say("Boss, the screen changed, so I didn't tap. Say it again.");
            });
        } else tap(n, k, turn, round);
    }

    private static void tap(AccessibilityNodeInfo n, int k, VoiceBus.Turn turn, int round) {
        boolean ok = n.refresh() && !n.isPassword() && WhatsAppSender.controlRoot() != null && WhatsAppSender.clickNode(n);
        if (!ok) { turn.say("Boss, I couldn't tap number " + k + "."); return; }
        if (round < 0) turn.done(); else main.postDelayed(() -> numbersRound(turn, round), 1200);
    }

    /**
     * After the owner's yes: the asked-about thing as it is on screen now, or null when the screen changed (it is gone,
     * a list row now shows something else, or it moved). If the app drew it anew, the one thing with the same words in
     * the same place counts. Never a password box, and null when Jarvis may not control this app.
     */
    private static AccessibilityNodeInfo still(AccessibilityNodeInfo n, TapRecheck before) {
        AccessibilityNodeInfo root = WhatsAppSender.controlRoot();
        if (root == null) return null;
        if (n.refresh()) return !n.isPassword() && n.isVisibleToUser() && TapRecheck.same(before, TapRecheck.of(n)) ? n : null;
        List<AccessibilityNodeInfo> hits = new ArrayList<>();
        findSame(root, before, hits, 0);
        return hits.size() == 1 ? hits.get(0) : null;
    }

    private static void findSame(AccessibilityNodeInfo n, TapRecheck before, List<AccessibilityNodeInfo> out, int depth) {
        if (n == null || depth > 40 || out.size() > 1) return;
        if (n.isVisibleToUser() && !n.isPassword() && TapRecheck.same(before, TapRecheck.of(n))) out.add(n);
        for (int i = 0; i < n.getChildCount(); i++) findSame(n.getChild(i), before, out, depth + 1);
    }

    /** A send, pay, delete, call... button: its own words, or those of the button it sits in. Asks first. */
    static boolean risky(AccessibilityNodeInfo n) {
        AccessibilityNodeInfo t = n;
        for (int up = 0; t != null && up < 4; up++, t = t.getParent()) {
            if (AgentRules.sensitive(RiskWords.check(labelOf(t), t.getViewIdResourceName()))) return true;
            if (t.isClickable()) break;
        }
        return false;
    }

    private static int showNumbers() { return showNumbers(null); }

    /** Puts a yellow number on each button, box and switch on screen (or on just these). Returns how many. */
    private static int showNumbers(List<AccessibilityNodeInfo> only) {
        removeNumbersView();
        ScreenGrid.hide();
        WhatsAppSender s = WhatsAppSender.service();
        AccessibilityNodeInfo root = WhatsAppSender.controlRoot();
        if (s == null || root == null) return 0;
        List<AccessibilityNodeInfo> targets = new ArrayList<>();
        if (only == null) collectTargets(root, targets, 0);
        else for (AccessibilityNodeInfo n : only) if (n != null && n.isVisibleToUser() && !n.isPassword() && targets.size() < 60) targets.add(n);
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
        hides++;
        ScreenGrid.hide();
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

    /** Lists and pages that scroll, outermost first (never inside a password box). */
    private static void collectScrollables(AccessibilityNodeInfo n, List<AccessibilityNodeInfo> out, int depth) {
        if (n == null || depth > 40 || out.size() >= 20) return;
        if (n.isVisibleToUser() && n.isScrollable() && !n.isPassword()) {
            Rect r = new Rect(); n.getBoundsInScreen(r);
            if (r.width() > 40 && r.height() > 40) out.add(n);
        }
        for (int i = 0; i < n.getChildCount(); i++) collectScrollables(n.getChild(i), out, depth + 1);
    }

    private TapNumbers() { }
}
