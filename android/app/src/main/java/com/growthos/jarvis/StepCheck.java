package com.growthos.jarvis;

/**
 * Checks each tap, like Freedive: right before tapping, the target must still be where it was and say the same
 * (a list can scroll or a dialog appear while Jarvis thinks or waits for a "yes"), or Jarvis looks again instead of
 * tapping something else. After the tap, a screen that did not change at all is noted for the next step.
 */
final class StepCheck {
    /** How far (pixels) an element may shift and still count as the same target. */
    static final int SLACK_PX = 24;
    static final String NO_CHANGE = "That changed nothing on screen; try another way.";

    private StepCheck() { }

    /** True when the element after a refresh is still the one seen: visible, about the same place, same words. */
    static boolean sameTarget(boolean visible, int[] before, int[] after, CharSequence text0, CharSequence text1,
                              CharSequence desc0, CharSequence desc1) {
        if (!visible || before == null || after == null || before.length < 4 || after.length < 4) return false;
        for (int i = 0; i < 4; i++) if (Math.abs(before[i] - after[i]) > SLACK_PX) return false;
        return same(text0, text1) && same(desc0, desc1);
    }

    private static boolean same(CharSequence a, CharSequence b) {
        String x = a == null ? "" : a.toString().trim(), y = b == null ? "" : b.toString().trim();
        return x.equals(y);
    }

    /** The note for the next step when a tap changed nothing, else null. */
    static String afterTap(int fingerprintBefore, int fingerprintAfter) {
        return fingerprintBefore != 0 && fingerprintBefore == fingerprintAfter ? NO_CHANGE : null;
    }
}
