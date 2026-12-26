package com.growthos.jarvis;

import static org.junit.Assert.*;
import android.media.AudioDeviceInfo;
import org.junit.Test;

/** "Scroll down" said again and again: the second one fell into a pause between two listens, or was drowned by the video. */
public class RepeatedCommandsTest {
    @Test public void theNextListenStartsAtOnceAfterARealOne() {
        ActiveSession s = new ActiveSession(600_000);
        s.start(0);
        for (int i = 0; i < 20; i++) assertEquals(150, s.missed(5000));
        long first = s.missed(100), later = first;
        for (int i = 0; i < 6; i++) later = s.missed(100);
        assertTrue("a microphone that fails at once isn't asked without end", later > first);
        assertEquals("until it listens again", 150, s.missed(5000));
    }

    @Test public void theButtonsMinuteStartsAgainWithEachCommand() {
        ActiveSession s = new ActiveSession(600_000);
        s.start(0, ActiveSession.BUTTON_WINDOW_MS);
        assertEquals(40_000, s.quietFor(40_000));
        s.touch(40_000);
        assertTrue(s.active(99_000));
        assertFalse(s.active(100_001));
        s.start(200_000);
        assertTrue("\"Hey Jarvis\" keeps its usual window", s.active(700_000));
        s.end();
        assertEquals(0, s.quietFor(700_001));
    }

    /** Through earphones a video isn't heard by the microphone, so it needn't be lowered. */
    @Test public void earphonesAreNotLoud() {
        for (int t : new int[] {AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_USB_HEADSET, 26}) assertTrue(PhoneSound.earphones(t));
        assertFalse(PhoneSound.earphones(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER));
    }
}
