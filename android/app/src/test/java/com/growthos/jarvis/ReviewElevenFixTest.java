package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.List;

import org.junit.Test;

/** Fixes from review 11 of the Telugu script, "open youtube.com" and typing-detail changes. */
public class ReviewElevenFixTest {
    // ---------- Telugu script: a mark said with a word ----------

    @Test public void aKnownWordWithAFullStopStaysKnown() {
        // "ఆన్." was spelled "aan." letter by letter: "wifi on." became "wifi aan." and nothing was switched.
        VoiceCommand c = VoiceCommand.parse("వైఫై ఆన్.");
        assertEquals(VoiceCommand.Type.TOGGLE, c.type);
        assertEquals("wifi", c.target);
        assertEquals("on", c.message);
        c = VoiceCommand.parse("యూట్యూబ్ ఓపెన్.");
        assertEquals(VoiceCommand.Type.OPEN_APP, c.type);
        assertEquals("youtube", c.target);
        assertEquals("call.", TeluguScript.word("కాల్."));
        assertEquals("\"hi\"", TeluguScript.word("\"హాయ్\""));
        assertEquals("wifi", TeluguScript.word("వై-ఫై")); // a listed word with its own mark is still found whole
    }

    @Test public void aMessageEndingInAFullStopKeepsItsTeluguWords() {
        // The parser drops the "." the recognizer wrote, so the words weren't found and went out in Latin letters.
        VoiceCommand c = VoiceCommand.parse("రవి కి మెసేజ్ పంపు నేను వస్తున్నా.");
        assertEquals(VoiceCommand.Type.SEND_MESSAGE, c.type);
        assertEquals("ravi", c.target);
        assertTrue(c.message, c.message.startsWith("నేను వస్తున్నా"));
        c = VoiceCommand.parse("నేను వస్తున్నా. అని రవి కి మెసేజ్ పంపు");
        assertEquals(VoiceCommand.Type.SEND_MESSAGE, c.type);
        assertTrue(c.message, c.message.startsWith("నేను వస్తున్నా"));
        assertEquals("నేను వస్తున్నా.", TeluguScript.original("రవి కి మెసేజ్ పంపు నేను వస్తున్నా.", "nenu vastunna"));
    }

    @Test public void messagesWithoutMarksAreUnchanged() {
        VoiceCommand c = VoiceCommand.parse("రవి కి హాయ్ అని మెసేజ్ పంపు");
        assertEquals("హాయ్", c.message);
        assertEquals("సురేష్", TeluguScript.original("సురేష్ కి", "suresh"));
        assertEquals("not said", TeluguScript.original("సురేష్ కి", "not said"));
    }

    // ---------- "open <address>" ----------

    @Test public void moneyAndPasswordWebsitesAreNotOpenedByVoice() {
        assertTrue(OpenWords.refused(OpenWords.url("hdfcbank.com")));
        assertTrue(OpenWords.refused(OpenWords.url("paytm.com")));
        assertTrue(OpenWords.refused(OpenWords.url("hdfcbank.com.secure-kyc.online")));
        assertTrue(OpenWords.refused(OpenWords.url("1password.com")));
        assertTrue(OpenWords.refused(null));
        assertFalse(OpenWords.refused(OpenWords.url("youtube.com")));
        assertFalse(OpenWords.refused(OpenWords.url("google.com/maps")));
    }

    @Test public void onlyPlainWebAddressesBecomeLinks() {
        for (String t : new String[]{"javascript:alert(1)", "intent://x#intent;end", "file:///sdcard/a.html", "content://media/x", "market://details?id=x", "tel:123"})
            assertNull(t, OpenWords.url(t));
        assertEquals("https://google.com/maps", OpenWords.url("google.com/maps"));
        assertEquals("https://youtube.com", OpenWords.url("http://youtube.com")); // always https
    }

    @Test public void anInstalledAppSaidAsAnAddressOpensTheApp() {
        List<AppMatcher.App> apps = Arrays.asList(new AppMatcher.App("Booking.com", "com.booking"), new AppMatcher.App("YouTube", "com.google.android.youtube"));
        assertTrue(OpenWords.anApp("booking.com", apps));
        assertTrue(OpenWords.anApp("booking dot com", apps)); // was opened as a website
        assertFalse(OpenWords.anApp("wikipedia.org", apps));
    }

    // ---------- typing the owner's details ----------

    @Test public void writingWordsThatStartWithMyStillTypes() {
        // "my mom and dad are coming" is not two remembered details: it is typed as said.
        VoiceCommand c = VoiceCommand.parse("write my mom and dad are coming");
        assertEquals(VoiceCommand.Type.TYPE, c.type);
        assertEquals("my mom and dad are coming", c.message);
        assertFalse(Reword8.two("my mom and dad are coming"));
        assertTrue(Reword8.two("my name and number"));
        assertTrue(Reword8.two("mera naam aur number"));
        assertTrue(Reword8.two("my phone number and email"));
        assertNotEquals(VoiceCommand.Type.TYPE, VoiceCommand.parse("write my name and number").type);
    }
}
