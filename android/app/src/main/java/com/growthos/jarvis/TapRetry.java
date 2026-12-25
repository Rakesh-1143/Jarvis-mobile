package com.growthos.jarvis;

import android.graphics.Rect;
import android.os.Handler;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * A tap that did nothing, like DroidDive's retry: when the screen's fingerprint is exactly the same after a tap has
 * settled (StepCheck), Jarvis tries once more another way before telling the AI, instead of the AI repeating the same
 * tap. The first tap was an accessibility click on the element or its nearest clickable parent (WhatsAppSender.click);
 * many apps (web views, React Native, Flutter, games) ignore that, so the retry is a real finger tap at the element's
 * centre, or, when it has no place on screen, a click on the next clickable parent up.
 *
 * Safety: never retried after a step that asked first or reads like send, pay, delete (a second "Send" could send twice),
 * never on switches and check boxes (a flip may come late or not show, and a retry would flip them back) or text boxes,
 * never on buttons a second press undoes or doubles (like, follow, play, add to cart: repeatSafe), never when the screen
 * changes at one late look (a slow app), never on a long press, and the finger tap is never made over a money or password app.
 */
final class TapRetry {
    static final int NONE = 0, CENTRE = 1, PARENT = 2;
    static final String WORKED = "The first tap did nothing, so I tapped again with a real finger tap; that worked";
    static final String WORKED_PARENT = "The first tap did nothing, so I tapped the larger button around it; that worked";
    /** "(failed)" keeps planned steps from running after it (AgentQueue.lastStepOk). */
    static final String NO_EFFECT = "Tapped it twice, the second time another way, and the screen still did not change (failed). "
            + "Don't tap that again; try another element, scroll, or go back.";

    private TapRetry() { }

    /** How to retry a tap that changed nothing, or NONE. */
    static int plan(boolean mayRetry, boolean checkable, boolean editable, boolean onScreen, boolean parentOk) {
        if (!mayRetry || checkable || editable) return NONE;
        if (onScreen) return CENTRE;
        return parentOk ? PARENT : NONE;
    }

    /** The note after the retry: did the second tap change the screen? */
    static String after(int how, int fpBefore, int fpAfter) {
        if (StepCheck.afterTap(fpBefore, fpAfter) != null) return NO_EFFECT;
        return how == PARENT ? WORKED_PARENT : WORKED;
    }

    /**
     * Buttons whose second press undoes or doubles the first: like, follow, play/pause, mute, add to cart, +/-, save,
     * vote. Their first press often shows nothing the fingerprint sees in time (a toast, an icon tint, a slow server),
     * so a "dead" tap may have worked, and a retry would unlike, pause again, or add a second item.
     */
    private static final java.util.regex.Pattern TWICE_HARMS = java.util.regex.Pattern.compile("(?i).*(?:\\b(?:un)?(?:like|liked|love|heart|follow|following|join|joined"
            + "|add|added|adding|plus|minus|increase|decrease|increment|decrement|more|less|qty|quantity|cart|basket|wishlist|upvote|downvote|vote|star|starred"
            + "|favou?rite|save|saved|bookmark|pin|pinned|play|pause|resume|stop|mute|unmute|shuffle|repeat|loop|record|thumbs|dislike|react|reaction"
            + "|notify|remind|bell|select|selected|check|tick|toggle|on|off|enable|disable)\\b|[+\\u2212\\u2795\\u2796]|^\\s*-\\s*$).*");

    /** True when a second press of this button can't undo or double the first (see TWICE_HARMS; a label in another script could be any of them). */
    static boolean repeatSafe(String label) { return label == null || !TWICE_HARMS.matcher(label).matches() && !RiskWords.otherScript(label); }

    /**
     * May the larger button around the element be clicked instead? Not when it asks first (send, pay, delete), is a switch,
     * or is itself a button a second press undoes or doubles ("Like", "Follow", "Add to cart" around an icon).
     */
    static boolean parentSafe(String parentLabel, boolean checkable) {
        return !checkable && !AgentRules.sensitive(parentLabel == null ? "" : parentLabel) && repeatSafe(parentLabel);
    }

    /** Before the retry, one late look: a screen that changed after all means the first tap worked (slow app or server). */
    static final long LATE_MS = 600;

    /** The tap is still dead at the late look: the screen is what it was right after the tap settled. */
    static boolean stillDead(int fpSettled, int fpLate) { return fpSettled != 0 && fpSettled == fpLate; }

    /** A parent worth clicking is at most a quarter of the screen (a row or a card), never a whole page. */
    static boolean smallEnough(int w, int h, int screenW, int screenH) {
        return w > 0 && h > 0 && (long) w * h <= (long) screenW * screenH / 4;
    }

    /** A spot on the screen, in percent of its size (for ScreenGestures.tapAt). */
    static float percent(int px, int size) { return size <= 0 ? -1 : px * 100f / size; }

    // ---------- on the phone ----------

    /**
     * Like ScreenAgent.laterChecked: waits for the screen to settle after a tap, and when it changed nothing and node
     * may be retried (null = never), taps once more another way. done gets the note for the next step, or null.
     */
    static void check(Handler h, long ms, int fpBefore, AccessibilityNodeInfo node, BooleanSupplier alive, Consumer<String> done) {
        ScreenSettle.then(h, ms, fpBefore, fpAfter -> {
            String note = StepCheck.afterTap(fpBefore, fpAfter);
            if (note == null || node == null || !alive.getAsBoolean()) { done.accept(note); return; }
            h.postDelayed(() -> {
                if (!alive.getAsBoolean()) { done.accept(note); return; }
                int late = ScreenSettle.fingerprint(WhatsAppSender.controlRoot());
                if (!stillDead(fpAfter, late)) { done.accept(null); return; } // it worked, only slowly: never press it twice
                int how = retry(node);
                if (how == NONE) { done.accept(note); return; }
                ScreenSettle.then(h, ms, late, fp2 -> done.accept(after(how, late, fp2)));
            }, LATE_MS);
        });
    }

    /** Taps once more, another way; what it did, or NONE when no retry was made. */
    private static int retry(AccessibilityNodeInfo node) {
        WhatsAppSender s = WhatsAppSender.service();
        if (s == null || WhatsAppSender.controlRoot() == null || !node.refresh() || !node.isVisibleToUser()) return NONE;
        CharSequence pkg = node.getPackageName();
        if (pkg != null && (WhatsAppSender.blocked(pkg) || WhatsAppSender.payApp(pkg.toString()))) return NONE;
        if (!repeatSafe(WhatsAppSender.label(node)) || !repeatSafe(clickedLabel(node))) return NONE; // like, add, play...
        Rect r = new Rect();
        node.getBoundsInScreen(r);
        int[] size = ScreenGestures.screenSize(s);
        boolean onScreen = !r.isEmpty() && r.centerX() > 0 && r.centerY() > 0 && r.centerX() < size[0] && r.centerY() < size[1];
        AccessibilityNodeInfo parent = upperClickable(node);
        Rect pr = new Rect();
        if (parent != null) parent.getBoundsInScreen(pr);
        boolean parentOk = parent != null && parentSafe(WhatsAppSender.label(parent), parent.isCheckable())
                && smallEnough(pr.width(), pr.height(), size[0], size[1]); // a row or card, not the whole screen
        int how = plan(true, checkableUp(node), node.isEditable(), onScreen, parentOk);
        if (how == CENTRE && ScreenGestures.tapAt(percent(r.centerX(), size[0]), percent(r.centerY(), size[1]))) return CENTRE;
        if (how == PARENT && parent.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return PARENT;
        return NONE;
    }

    /** The words on what the first tap clicked: the element or its nearest clickable parent. */
    private static String clickedLabel(AccessibilityNodeInfo n) {
        AccessibilityNodeInfo t = n;
        while (t != null && !t.isClickable()) t = t.getParent();
        return t == null ? "" : WhatsAppSender.label(t);
    }

    /** The element or a parent up to the first clickable one is a switch or check box. */
    private static boolean checkableUp(AccessibilityNodeInfo n) {
        for (AccessibilityNodeInfo t = n; t != null; t = t.getParent()) {
            if (t.isCheckable()) return true;
            if (t.isClickable()) return false;
        }
        return false;
    }

    /** The clickable parent above the one the first tap clicked (the element itself, or its nearest clickable parent). */
    private static AccessibilityNodeInfo upperClickable(AccessibilityNodeInfo n) {
        AccessibilityNodeInfo t = n;
        while (t != null && !t.isClickable()) t = t.getParent();
        t = t == null ? null : t.getParent();
        while (t != null && !t.isClickable()) t = t.getParent();
        return t;
    }
}
