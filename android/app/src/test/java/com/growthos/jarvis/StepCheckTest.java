package com.growthos.jarvis;

import static org.junit.Assert.*;
import org.junit.Test;

public class StepCheckTest {
    private static final int[] AT = {100, 400, 300, 480};

    @Test public void sameButtonInTheSamePlaceIsTapped() {
        assertTrue(StepCheck.sameTarget(true, AT, new int[] {100, 400, 300, 480}, "Send", "Send", null, null));
        assertTrue(StepCheck.sameTarget(true, AT, new int[] {110, 410, 310, 490}, null, null, "Like", "Like")); // tiny shift
    }

    @Test public void movedOrChangedTargetIsNotTapped() {
        assertFalse(StepCheck.sameTarget(true, AT, new int[] {100, 700, 300, 780}, "Send", "Send", null, null)); // list scrolled
        assertFalse(StepCheck.sameTarget(true, AT, AT, "Send", "Delete", null, null)); // something else is there now
        assertFalse(StepCheck.sameTarget(true, AT, AT, null, null, "Like", "Unlike"));
        assertFalse(StepCheck.sameTarget(false, AT, AT, "Send", "Send", null, null)); // hidden behind a dialog
        assertFalse(StepCheck.sameTarget(true, AT, null, "Send", "Send", null, null));
    }

    @Test public void aTapThatChangedNothingIsNoted() {
        assertEquals(StepCheck.NO_CHANGE, StepCheck.afterTap(42, 42));
        assertNull(StepCheck.afterTap(42, 43));
        assertNull(StepCheck.afterTap(0, 0)); // no screen to compare (or the tap failed)
    }
}
