package com.growthos.jarvis;

import static org.junit.Assert.*;
import java.util.Arrays;
import java.util.List;
import org.json.JSONObject;
import org.junit.Test;

/** Bugs found reviewing the Dec 21 batch E code (TapRetry, AgentFind, AgentLoop, fuzzy contacts, AskMissing PLACE). */
public class ReviewBatchETest {

    // ---------- the agent's step grammar names find ----------

    @Test public void theActionListNamesFind() {
        assertTrue(ScreenAgent.SYSTEM.contains("|find|"));
        assertTrue(ScreenAgent.SYSTEM.contains("- find:"));
    }

    @Test public void guideModeLeavesFindToTheOwnerAndTheDryRunNamesIt() throws Exception {
        assertTrue("guide mode: the owner scrolls, Jarvis only points", GuideMode.ownerDoes("find"));
        assertEquals("Scroll down until you see Dark mode.", GuideMode.instruction("find", "", "Dark mode", "", ""));
        assertEquals("Scroll up.", GuideMode.instruction("find", "", "", "up", ""));
        assertEquals("scroll to find Dark mode", AgentModes.describe(new JSONObject("{\"action\":\"find\",\"text\":\"Dark mode\"}"), ""));
    }

    // ---------- steps planned ahead never trip the loop guard ----------

    @Test public void plannedScrollsOnOneLookAreNotTheSameStepThreeTimes() throws Exception {
        AgentLoop l = new AgentLoop();
        JSONObject scroll = new JSONObject("{\"action\":\"scroll\",\"direction\":\"down\"}");
        assertNull(l.see(100, scroll, "", false)); // the reply's own step
        assertNull(l.see(100, scroll, "", true)); // planned in "then": same look, so same fingerprint
        assertNull(l.see(100, scroll, "", true));
        JSONObject back = new JSONObject("{\"action\":\"back\"}");
        assertNull(l.see(200, back, "", false));
        assertNull(l.see(200, back, "", true));
        assertNull(l.see(200, back, "", true));
        // Fresh looks still count: a real loop is stopped.
        assertNull(l.see(100, scroll, "", false));
        assertNotNull(l.see(100, scroll, "", false));
    }

    // ---------- a retried tap never presses a toggle or counter twice ----------

    @Test public void buttonsASecondPressUndoesOrDoublesAreNeverRetried() {
        for (String l : new String[] {"Like", "Unlike", "Follow", "Add", "ADD", "Add to cart", "+", "-", "Play", "Pause", "Mute", "Save",
                "Upvote", "Join", "Bookmark", "Remind me", "Add to Wishlist", "Increase quantity"})
            assertFalse(l, TapRetry.repeatSafe(l));
        for (String l : new String[] {"Search", "Profile", "Settings", "Dark mode settings", "Chats", "Home", "Next", "", null})
            assertTrue(String.valueOf(l), TapRetry.repeatSafe(l));
    }

    @Test public void aScreenThatChangedLateMeansTheTapWorked() {
        assertTrue(TapRetry.stillDead(42, 42));
        assertFalse("slow app: the first tap worked, no second press", TapRetry.stillDead(42, 43));
        assertFalse(TapRetry.stillDead(0, 0));
        assertTrue(TapRetry.LATE_MS > 0);
    }

    // ---------- a longer or shorter name is another person, never picked without asking ----------

    private static final List<AppMatcher.App> FEW = Arrays.asList(new AppMatcher.App("Priya", "+911"), new AppMatcher.App("Ramesh", "+912"),
            new AppMatcher.App("Rahul", "+913"));

    @Test public void aNameThatOnlyBeginsLikeAContactIsAskedAbout() {
        assertNull("Priyanka is not Priya", AppMatcher.matchName("priyanka", FEW));
        assertNull("Rameshwar is not Ramesh", AppMatcher.matchName("rameshwar", FEW));
        assertFalse(AppMatcher.soundPick("priyanka", FEW.get(0)));
        // A speech slip of the same name still goes through (and the call or message asks first as usual).
        assertEquals("Rahul", AppMatcher.matchName("rahool", FEW).label);
        assertTrue(AppMatcher.soundPick("rahool", FEW.get(2)));
        // The close-contacts question still offers the look-alike.
        assertEquals("Priya", NameSuggest.similar("priyanka", Arrays.asList("Priya", "Ramesh", "Rahul"), 3).get(0));
    }

    // ---------- "where to?" answered with another command ----------

    @Test public void anotherCommandIsNeverAPlaceToDriveTo() {
        assertNull(AskMissing.complete(AskMissing.Kind.PLACE, "call rahul"));
        assertNull(AskMissing.complete(AskMissing.Kind.PLACE, "set an alarm for 6"));
        assertNull(AskMissing.complete(AskMissing.Kind.PLACE, "turn on wifi"));
        assertNull(AskMissing.complete(AskMissing.Kind.PLACE, "open whatsapp"));
        assertNull(AskMissing.complete(AskMissing.Kind.PLACE, "message rahul i am coming"));
        assertEquals("navigate to the airport", AskMissing.complete(AskMissing.Kind.PLACE, "the airport"));
        assertEquals("navigate to the railway station", AskMissing.complete(AskMissing.Kind.PLACE, "take me to the railway station"));
        assertEquals("navigate to home", AskMissing.complete(AskMissing.Kind.PLACE, "home"));
        assertEquals("navigate to home", AskMissing.complete(AskMissing.Kind.PLACE, "ghar"));
        assertEquals("navigate to india gate", AskMissing.complete(AskMissing.Kind.PLACE, "india gate"));
        assertEquals("navigate to mg road", AskMissing.complete(AskMissing.Kind.PLACE, "mg road"));
        assertEquals("navigate to nearest petrol pump", AskMissing.complete(AskMissing.Kind.PLACE, "nearest petrol pump"));
    }
}
