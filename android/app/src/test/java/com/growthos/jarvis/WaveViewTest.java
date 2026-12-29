package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** How high the blades of the wave stand for a sound: still in a quiet room, all the way up for a voice close to the phone. */
public class WaveViewTest {
    private static short[] tone(int high) {
        short[] s = new short[1600];
        for (int i = 0; i < s.length; i++) s[i] = (short) (high * Math.sin(i * .2));
        return s;
    }

    private static float loud(short[] s) { return WaveView.loudness(s, 0, s.length); }

    @Test public void aRoomIsLowAndAVoiceIsHigh() {
        assertEquals(0f, loud(new short[1600]), 0f);
        assertEquals(0f, loud(tone(30)), 0f);
        assertTrue(loud(tone(600)) > .3f && loud(tone(600)) < .7f);
        assertTrue(loud(tone(8000)) > .9f);
        assertEquals(1f, loud(tone(32000)), 0f);
    }

    @Test public void onlyTheAskedPartCounts() {
        short[] s = new short[1600];
        System.arraycopy(tone(20000), 0, s, 800, 800);
        assertEquals(0f, WaveView.loudness(s, 0, 800), 0f);
        assertEquals(1f, WaveView.loudness(s, 800, 1600), .05f);
        assertEquals("nothing recorded", 0f, WaveView.loudness(s, 5, 5), 0f);
    }

    @Test public void theListenersOwnMeterFits() { // WakeWordService.liveDb; -99 and less = silent
        assertEquals(0f, WaveView.ofDb(-99), 0f);
        assertEquals(1f, WaveView.ofDb(0), 0f);
        assertEquals(.5f, WaveView.ofDb(-38), .01f);
    }
}
