package com.growthos.jarvis;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.After;
import org.junit.Test;

/** "Take a photo and send it to Ravi" means the photo, not a picture of the camera on the screen. */
public class ScreenShareTest {
    @After public void forget() { ScreenShare.photoAt = 0; }

    @Test public void itIsThePhotoJustTaken() {
        ScreenShare.photoAt = 1_000_000;
        assertTrue(ScreenShare.photoMeant("send it to ravi", 1_010_000));
        assertTrue(ScreenShare.photoMeant("click a photo and send it to ravi", 1_010_000));
        assertFalse("the screen is named", ScreenShare.photoMeant("send this screen to ravi", 1_010_000));
        assertFalse(ScreenShare.photoMeant("take a screenshot and send it to ravi", 1_010_000));
        assertFalse("long ago", ScreenShare.photoMeant("send it to ravi", 1_000_000 + 4 * 60_000));
    }

    @Test public void withoutAPhotoItIsTheScreen() {
        assertFalse(ScreenShare.photoMeant("send it to ravi", 10_000));
        ScreenShare.photoAt = 5_000;
        assertFalse(ScreenShare.photoMeant(null, 10_000));
    }

    @Test public void inTheSameSentenceTheOwnerPressesTheShutterFirst() {
        assertTrue(ScreenShare.takenNow("take a selfie and send it to priya"));
        assertFalse(ScreenShare.takenNow("send it to priya"));
    }
}
