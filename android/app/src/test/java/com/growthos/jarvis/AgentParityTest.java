package com.growthos.jarvis;

import static org.junit.Assert.*;
import org.junit.Test;

/** Skyfall / DroidDive parity: hand a step to the owner, guide mode, swipe, open a link, Stop in the notification. */
public class AgentParityTest {
    // ---------- hand_to_user ----------

    @Test public void ownerSaysTheHandedStepIsDone() {
        assertTrue(HandOff.finished("done"));
        assertTrue(HandOff.finished("Hey Jarvis, I'm done"));
        assertTrue(HandOff.finished("ok done boss"));
        assertTrue(HandOff.finished("finished"));
        assertTrue(HandOff.finished("ho gaya"));
        assertTrue(HandOff.finished("I typed it"));
        assertFalse(HandOff.finished("open youtube"));
        assertFalse(HandOff.finished("done with this chat, send it"));
        assertFalse(HandOff.finished(""));
    }

    @Test public void handOffSpeechSaysWhatAndHowToGoOn() {
        String s = HandOff.speech("Please type the OTP from your SMS.");
        assertTrue(s.startsWith("Boss, Please type the OTP from your SMS"));
        assertTrue(s.endsWith("tap Continue, or say Hey Jarvis, done."));
        assertFalse(s.contains(".."));
        assertTrue(HandOff.speech("").startsWith("Boss, Please do this step yourself."));
        assertTrue(HandOff.speech(null).contains("Continue"));
        assertTrue(HandOff.speech("Boss, enter your password").startsWith("Boss, enter your password."));
        StringBuilder longer = new StringBuilder();
        for (int i = 0; i < 80; i++) longer.append("word ");
        assertTrue(HandOff.speech(longer.toString()).length() < 280);
    }

    // ---------- guide mode ----------

    @Test public void guideModeWords() {
        assertEquals("turn on dark mode", GuideMode.goal("show me how to turn on dark mode"));
        assertEquals("turn on dark mode", GuideMode.goal("Hey Jarvis, show me how to turn on dark mode"));
        assertEquals("the wifi settings", GuideMode.goal("guide me to the wifi settings"));
        assertEquals("setting up a status", GuideMode.goal("walk me through setting up a status"));
        assertEquals("block a contact on whatsapp", GuideMode.goal("teach me how to block a contact on whatsapp"));
        assertEquals("wifi band", GuideMode.goal("wifi band kaise karte hain sikhao"));
        assertNull(GuideMode.goal("show me the settings icon"));
        assertNull(GuideMode.goal("open youtube"));
        assertNull(GuideMode.goal("show me how it"));
        assertNull(GuideMode.goal("guide me"));
    }

    @Test public void guideModeLeavesHandsOnStepsToTheOwner() {
        for (String a : new String[] {"tap", "long_press", "type", "scroll", "swipe", "back", "home", "open_app", "open_url"}) assertTrue(a, GuideMode.ownerDoes(a));
        for (String a : new String[] {"ask", "show", "wait", "done", "fail", "hand_to_user", "", null}) assertFalse(String.valueOf(a), GuideMode.ownerDoes(a));
    }

    @Test public void guideInstructions() {
        assertEquals("Tap the gear at the top right.", GuideMode.instruction("tap", "Settings", "", "", "Tap the gear at the top right."));
        assertEquals("Tap Display.", GuideMode.instruction("tap", "Display", "", "", ""));
        assertEquals("Tap the highlighted spot.", GuideMode.instruction("tap", "", "", "", null));
        assertEquals("Press and hold Ravi.", GuideMode.instruction("long_press", "Ravi", "", "", ""));
        assertEquals("Tap the box and type red shoes.", GuideMode.instruction("type", "Search", "red shoes", "", ""));
        assertEquals("Scroll up.", GuideMode.instruction("scroll", "", "", "up", ""));
        assertEquals("Scroll down.", GuideMode.instruction("scroll", "", "", "sideways", ""));
        assertEquals("Open WhatsApp.", GuideMode.instruction("open_app", "", "WhatsApp", "", ""));
        assertEquals("Press back.", GuideMode.instruction("back", "", "", "", ""));
        assertEquals("Type it in the box yourself.", GuideMode.instruction("type", "Code", "482193", "", ""));
        assertEquals("Type it in the box yourself.", GuideMode.instruction("type", "Code", "", "", "Type 4821 93 in the box"));
        assertEquals("Tap Step 2.", GuideMode.instruction("tap", "Step 2", "", "", ""));
        assertEquals("Tap Album.", GuideMode.instruction("tap", "Album", "", "", "Tap the 2024 7788 album"));
    }

    @Test public void guideSpotIsAFingerBoxOnScreen() {
        android.graphics.Rect r = GuideMode.spot(50, 50, 1000, 2000, 40);
        assertNotNull(r);
        assertEquals(460, r.left); assertEquals(960, r.top); assertEquals(540, r.right); assertEquals(1040, r.bottom);
        android.graphics.Rect edge = GuideMode.spot(1, 99, 1000, 2000, 40);
        assertEquals(0, edge.left); assertEquals(2000, edge.bottom);
        assertNull(GuideMode.spot(0, 50, 1000, 2000, 40));
        assertNull(GuideMode.spot(50, 100, 1000, 2000, 40));
    }

    @Test public void guideWaitsForAChangeThatSettles() {
        assertFalse(GuideMode.settledAfterChange(1, 1, 1, 5000, 1200)); // nothing happened yet
        assertFalse(GuideMode.settledAfterChange(1, 2, 3, 5000, 1200)); // still changing
        assertFalse(GuideMode.settledAfterChange(1, 2, 2, 500, 1200));  // changed, not quiet long enough
        assertTrue(GuideMode.settledAfterChange(1, 2, 2, 1300, 1200));
        assertFalse(GuideMode.settledAfterChange(1, 2, 2, 2000, GuideMode.TYPE_QUIET_MS)); // typing: wait longer
    }

    // ---------- swipe ----------

    @Test public void swipePointsMustBeOnScreenAndApart() {
        assertTrue(AgentMore.swipeOk(50, 80, 50, 20));
        assertTrue(AgentMore.swipeOk(10, 50, 90, 50));
        assertFalse(AgentMore.swipeOk(0, 50, 90, 50));
        assertFalse(AgentMore.swipeOk(50, 50, 50, 101));
        assertFalse(AgentMore.swipeOk(50, 50, 51, 51)); // too short to be a swipe
        assertFalse(AgentMore.swipeOk(Double.NaN, 50, 90, 50));
    }

    @Test public void swipeTimeIsClamped() {
        assertEquals(400, AgentMore.swipeMs(0));
        assertEquals(100, AgentMore.swipeMs(20));
        assertEquals(1500, AgentMore.swipeMs(1500));
        assertEquals(3000, AgentMore.swipeMs(60_000));
    }

    // ---------- open_url ----------

    @Test public void onlySafeWebLinksOpen() {
        assertEquals("https://www.amazon.in/deals", AgentMore.safeUrl("https://www.amazon.in/deals"));
        assertEquals("https://amazon.in/deals", AgentMore.safeUrl("amazon.in/deals"));
        assertEquals("http://example.com", AgentMore.safeUrl(" http://example.com "));
        assertNull(AgentMore.safeUrl("upi://pay?pa=x@y"));
        assertNull(AgentMore.safeUrl("intent://scan#Intent;end"));
        assertNull(AgentMore.safeUrl("javascript:alert(1)"));
        assertNull(AgentMore.safeUrl("file:///sdcard/a.txt"));
        assertNull(AgentMore.safeUrl("https://user:pw@example.com"));
        assertNull(AgentMore.safeUrl("https://netbanking.hdfcbank.com/login"));
        assertNull(AgentMore.safeUrl("https://www.paypal.com"));
        assertNull(AgentMore.safeUrl("https://pay.google.com"));
        assertNull(AgentMore.safeUrl("https://vault.bitwarden.com"));
        assertNull(AgentMore.safeUrl("not a link"));
        assertNull(AgentMore.safeUrl("localhost"));
        assertNull(AgentMore.safeUrl(""));
        assertNull(AgentMore.safeUrl(null));
    }

    @Test public void linkOpensWithoutAskingOnlyWhenTheOwnerNamedTheSite() {
        assertEquals("amazon.in", AgentMore.host("https://www.amazon.in/deals"));
        assertTrue(AgentMore.named("https://www.amazon.in/deals", "open amazon deals"));
        assertTrue(AgentMore.named("https://www.bbc.co.uk/news", "show me bbc news"));
        assertTrue(AgentMore.named("https://example.com/x", "go to example.com"));
        assertFalse(AgentMore.named("https://amazon.evil.com", "open amazon deals"));
        assertFalse(AgentMore.named("https://evil.com", "search shoes on flipkart"));
        assertFalse(AgentMore.named("https://evil.com", ""));
    }

    // ---------- Stop in the notification ----------

    @Test public void jobNotificationTextIsShortAndHidesNumbers() {
        assertEquals("order milk on blinkit", JobNotice.text("order milk on blinkit"));
        assertEquals("order milk on blinkit", JobNotice.text("order milk on blinkit (Then the owner said: actually two)"));
        assertFalse(JobNotice.text("message 9876543210 hello").contains("9876543210"));
        assertTrue(JobNotice.text(new String(new char[200]).replace('\0', 'a')).length() <= 80);
        assertEquals("Working on your screen job", JobNotice.text(null));
    }
}
