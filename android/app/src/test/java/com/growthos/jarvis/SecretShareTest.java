package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

/** "send ravi the otp", "send my atm pin to ravi", "otp ravi ko bhejo": refused in one line, nothing is opened or sent. */
public class SecretShareTest {
    private static String said(String s) { VoiceCommand c = VoiceCommand.parse(s); return c.type + "|" + c.target; }

    @Test public void neverSendsSecrets() {
        for (String s : new String[]{"send ravi the otp", "share the otp with ravi", "forward the otp to amma", "send my atm pin to ravi",
                "otp ravi ko bhejo", "send ravi my password", "na otp ravi ki pampu"})
            assertEquals(s, "INFO|moto14:nosecret", said(s));
    }

    @Test public void everydaySendsUnchanged() {
        assertEquals("OPEN_CHAT|ravi", said("send ravi a photo"));
        assertNull(SecretShare.parse("send ravi my location"));
        assertEquals("Boss, I never send an OTP, PIN, password or card number to anyone. Banks and real companies never ask for them.", SecretShare.WORDS);
    }
}
