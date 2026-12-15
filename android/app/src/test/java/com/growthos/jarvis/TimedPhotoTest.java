package com.growthos.jarvis;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

/** "Take a selfie in 3 seconds" waits so you can get in the picture; "take a screen recording" records the screen. */
public class TimedPhotoTest {
    private static String[] a(String p) { return new String[]{"INFO", "moto14:timedphoto", p}; }

    @Test public void photosOnATimer() {
        assertArrayEquals(a("selfie|3"), TimedPhoto.parse("take a selfie in 3 seconds"));
        assertArrayEquals(a("photo|5"), TimedPhoto.parse("take a photo in five seconds"));
        assertArrayEquals(a("photo|10"), TimedPhoto.parse("take a picture after 10 seconds"));
        assertArrayEquals(a("selfie|3"), TimedPhoto.parse("selfie with timer"));
        assertArrayEquals(a("photo|10"), TimedPhoto.parse("take a photo with a 10 second timer"));
        assertArrayEquals(a("photo|5"), TimedPhoto.parse("5 second mein photo lo"));
        assertNull(TimedPhoto.parse("take a photo in 90 seconds"));
        assertNull(TimedPhoto.parse("set a timer for 5 seconds"));
        assertEquals(VoiceCommand.Type.PHOTO, VoiceCommand.parse("take a photo").type);
        assertEquals("Get ready, Boss. Taking it 3 seconds after the camera opens.", TimedPhoto.words(3, true));
    }

    @Test public void screenRecordingWords() {
        for (String x : new String[]{"take a screen recording", "screen recording start karo", "record my screen"}) {
            VoiceCommand v = VoiceCommand.parse(x);
            assertEquals(x, "OPEN_SCREEN|screen_record", v.type + "|" + v.target);
        }
    }

    @Test public void frontCameraOpensWithoutTakingAPhoto() {
        for (String x : new String[]{"open front camera", "switch to the selfie camera", "flip the camera"}) {
            VoiceCommand v = VoiceCommand.parse(x);
            assertEquals(x, "INFO|moto14:timedphoto|selfie|0", v.type + "|" + v.target + "|" + v.message);
        }
    }
}
