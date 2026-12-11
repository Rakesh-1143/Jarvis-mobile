package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Dialling stored numbers, clearing notifications on the lock screen, and the AI key following KALKI's page. */
public class DeviceFixesTest {
    @Test public void dialsIndianAndInternationalNumbersRight() {
        assertEquals("+919876543210", PhoneActions.dialString("919876543210")); // a contact, stored with its country code
        assertEquals("+919876543210", PhoneActions.dialString("+919876543210"));
        assertEquals("+91 98765 43210", PhoneActions.dialString("+91 98765 43210"));
        assertEquals("9876543210", PhoneActions.dialString("9876543210"));
        assertEquals("9876543210", PhoneActions.dialString("98765 43210"));
        assertEquals("04023456789", PhoneActions.dialString("04023456789")); // landline with STD code
        assertEquals("18001801551", PhoneActions.dialString("18001801551")); // toll-free
        assertEquals("18602677777", PhoneActions.dialString("18602677777"));
        assertEquals("100", PhoneActions.dialString("100"));
        assertEquals("00447911123456", PhoneActions.dialString("00447911123456"));
        assertEquals("+447911123456", PhoneActions.dialString("447911123456")); // a UK contact saved as +44 …
        assertEquals("+14155552671", PhoneActions.dialString("14155552671")); // a US contact saved without its +
        assertEquals("*123#", PhoneActions.dialString("*123#"));
        assertEquals("", PhoneActions.dialString(null));
    }

    @Test public void clearingNotificationsWaitsForUnlock() {
        assertTrue(VoiceCommand.isPrivate(VoiceCommand.Type.NOTIF_CLEAR));
        assertEquals(VoiceCommand.Type.NOTIF_CLEAR, VoiceCommand.parse("clear all notifications").type);
    }

    @Test public void phoneKeyFollowsThePage() {
        // A new key typed on the page is copied.
        assertEquals(AiKeys.PageSync.SAVE, AiKeys.pageSync("key-two", true, "key-one", true));
        assertEquals(AiKeys.PageSync.SAVE, AiKeys.pageSync("key-one", true, "", false));
        // The page's key is unchanged: a key pasted in Jarvis setup since then stays.
        assertEquals(AiKeys.PageSync.NONE, AiKeys.pageSync("key-one", false, "key-setup", false));
        // Removed on the page: the copy goes, but a key pasted in setup stays.
        assertEquals(AiKeys.PageSync.CLEAR_PHONE, AiKeys.pageSync("", true, "key-one", true));
        assertEquals(AiKeys.PageSync.NONE, AiKeys.pageSync("", true, "key-setup", false));
        assertEquals(AiKeys.PageSync.NONE, AiKeys.pageSync(null, false, "", true));
        assertEquals(AiKeys.fingerprint("key-one"), AiKeys.fingerprint(" key-one "));
        assertTrue(!AiKeys.fingerprint("key-one").equals(AiKeys.fingerprint("key-two")));
        assertEquals("", AiKeys.fingerprint(""));
    }
}
