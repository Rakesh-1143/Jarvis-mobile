package com.growthos.jarvis;

import static org.junit.Assert.*;

import org.junit.Test;

/** Voice unlock's typing on the lock screen: the right keys, only there, and never more than one try. */
public class PinTyperTest {
    /** A lock screen that opens for one PIN. Time only passes between the steps. */
    private static final class Pretend implements PinTyper.LockScreen {
        String opensWith = "2580", missing = "", typed = "", result;
        boolean locked = true, byItself, noPad;
        long padAfter, now, wait;
        int swipes, openedByFingerAfter = -1;
        Runnable next;

        @Override public boolean locked() { return locked; }
        @Override public boolean shows(String key) { return locked && !noPad && now >= padAfter && key.matches("key(\\d|_enter)") && !missing.equals(key); }
        @Override public boolean press(String key) {
            if (!shows(key)) return false;
            if (key.equals("key_enter")) { typed += "E"; if (typed.equals(opensWith + "E")) locked = false; return true; }
            typed += key.substring(3);
            if (byItself && typed.equals(opensWith) || typed.length() == openedByFingerAfter) locked = false;
            return true;
        }
        @Override public void swipeUp() { swipes++; }
        @Override public void later(Runnable r, long ms) { assertNull("one step at a time", next); next = r; wait = ms; }

        String type(String pin) {
            PinTyper.waitForPad(this, pin, r -> { assertNull("one answer", result); result = r; }, 0);
            while (next != null) { Runnable r = next; next = null; now += wait; assertTrue("must end by itself", now < 60_000); r.run(); }
            return result;
        }
    }

    @Test public void typesTheNumbersInOrderAndEnterOnce() {
        Pretend p = new Pretend();
        assertEquals(PinTyper.OK, p.type("2580"));
        assertEquals("2580E", p.typed);
        assertEquals("no need to swipe when the pad is there", 0, p.swipes);
    }

    @Test public void aPhoneThatOpensWithoutEnterGetsNoEnter() {
        Pretend p = new Pretend(); p.byItself = true;
        assertEquals(PinTyper.OK, p.type("2580"));
        assertEquals("2580", p.typed);
    }

    @Test public void aWrongSavedPinIsTriedOnlyOnce() {
        Pretend p = new Pretend();
        assertEquals(PinTyper.WRONG, p.type("1111"));
        assertEquals("1111E", p.typed); // Android locks people out after a few wrong tries
    }

    @Test public void typesNothingOnAnOpenPhone() {
        Pretend p = new Pretend(); p.locked = false;
        assertEquals(PinTyper.OK, p.type("2580"));
        assertEquals("", p.typed);
    }

    @Test public void waitsForThePadAndSwipesOnce() {
        Pretend late = new Pretend(); late.padAfter = 3000;
        assertEquals(PinTyper.OK, late.type("2580"));
        assertEquals("2580E", late.typed);
        assertEquals(1, late.swipes);
        Pretend pattern = new Pretend(); pattern.noPad = true;
        assertEquals("a pattern or a password lock", PinTyper.NO_PAD, pattern.type("2580"));
        assertEquals("", pattern.typed);
        assertEquals(1, pattern.swipes);
        assertTrue("gives up after about 5 seconds, not " + pattern.now, pattern.now >= 4000 && pattern.now <= 6000);
    }

    @Test public void stopsAtAKeyItCannotPress() {
        Pretend p = new Pretend(); p.missing = "key8";
        assertEquals(PinTyper.ERROR, p.type("2580"));
        assertEquals("25", p.typed);
        Pretend letters = new Pretend();
        assertEquals(PinTyper.ERROR, letters.type("ab12"));
        assertEquals("", letters.typed);
    }

    @Test public void openedByAFingerMeanwhileIsNoError() {
        Pretend p = new Pretend(); p.openedByFingerAfter = 2;
        assertEquals(PinTyper.OK, p.type("2580"));
        assertEquals("25", p.typed);
    }

    @Test public void onlyTheLockScreensOwnKeysCount() {
        String five = "com.android.systemui:id/key5";
        assertNotNull(PinTyper.inRoot(FakeNode.window("com.android.systemui", FakeNode.text("5").id(five)), "key5"));
        assertNull("another app that draws a PIN pad", PinTyper.inRoot(FakeNode.window("com.evil.pad", FakeNode.text("5").id(five)), "key5"));
        assertNull("not on screen", PinTyper.inRoot(FakeNode.window("com.android.systemui", FakeNode.text("5").id(five).hidden()), "key5"));
        assertNull(PinTyper.inRoot(FakeNode.window("com.android.systemui"), "key5"));
        assertNull(PinTyper.inRoot(null, "key5"));
    }
}
