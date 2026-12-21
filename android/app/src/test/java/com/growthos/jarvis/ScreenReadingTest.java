package com.growthos.jarvis;

import static org.junit.Assert.*;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;

/** "Read the screen" ordering and grouping (ScreenReading), on plain int coordinates. */
public class ScreenReadingTest {
    private static final int[] WIN = {0, 0, 1080, 2400};

    private static ScreenReading.Piece p(String text, int l, int t, int r, int b) { return new ScreenReading.Piece(text, new int[] {l, t, r, b}, -1, false, false); }

    private static ScreenReading.Piece row(String text, int group, int l, int t, int r, int b) { return new ScreenReading.Piece(text, new int[] {l, t, r, b}, group, true, false); }

    private static ScreenReading.Piece tap(String text, int l, int t, int r, int b) { return new ScreenReading.Piece(text, new int[] {l, t, r, b}, -1, true, false); }

    private static ScreenReading.Piece web(String text, int l, int t, int r, int b) { return new ScreenReading.Piece(text, new int[] {l, t, r, b}, -1, true, true); }

    @Test public void readsTopToBottomThenLeftToRight() {
        List<int[]> rects = Arrays.asList(new int[] {600, 500, 900, 560}, new int[] {40, 200, 400, 260}, new int[] {40, 505, 400, 555}, new int[] {700, 210, 1000, 250});
        assertEquals(Arrays.asList(1, 3, 2, 0), ScreenReading.readingOrder(rects));
    }

    @Test public void aTallPictureDoesNotPullTheWholeColumnIntoOneLine() {
        assertTrue(ScreenReading.sameLine(new int[] {0, 100, 10, 160}, new int[] {50, 110, 60, 150}));
        assertFalse(ScreenReading.sameLine(new int[] {0, 0, 300, 2000}, new int[] {400, 100, 900, 160}));
        assertFalse(ScreenReading.sameLine(new int[] {0, 100, 10, 160}, new int[] {0, 170, 10, 230}));
    }

    @Test public void aChatRowIsOneSentenceWithItsTimeLast() {
        List<ScreenReading.Piece> ps = new ArrayList<>();
        ps.add(p("Chats", 40, 150, 300, 220));
        ps.add(row("Rahul", 1, 200, 300, 500, 360));
        ps.add(row("10:42 AM", 1, 850, 305, 1040, 350));
        ps.add(row("Coming in 5 min", 1, 200, 370, 800, 420));
        ps.add(row("Amma", 2, 200, 480, 500, 540));
        ps.add(row("Yesterday", 2, 850, 485, 1040, 530));
        ps.add(row("Call me", 2, 200, 550, 800, 600));
        ps.add(row("2", 2, 980, 555, 1040, 600));
        assertEquals(Arrays.asList("Chats", "Rahul, Coming in 5 min, 10:42 AM", "Amma, Call me, Yesterday, 2"), ScreenReading.sentences(ps, WIN));
    }

    @Test public void aBottomNavigationBarIsSkippedButADialogsTwoButtonsAreNot() {
        List<ScreenReading.Piece> ps = new ArrayList<>();
        ps.add(p("Hello", 40, 400, 400, 460));
        ps.add(tap("Home", 40, 2250, 200, 2300));
        ps.add(tap("Search", 300, 2250, 500, 2300));
        ps.add(tap("Library", 600, 2250, 800, 2300));
        ps.add(tap("Profile", 880, 2250, 1040, 2300));
        assertEquals(Arrays.asList("Hello"), ScreenReading.sentences(ps, WIN));
        List<ScreenReading.Piece> dialog = Arrays.asList(tap("Cancel", 500, 2250, 700, 2300), tap("OK", 800, 2250, 1000, 2300));
        assertEquals(Arrays.asList("Cancel", "OK"), ScreenReading.sentences(dialog, WIN));
    }

    @Test public void repeatsAreSaidOnce() {
        List<ScreenReading.Piece> ps = Arrays.asList(p("Reply", 40, 300, 200, 350), p("Post one", 40, 400, 600, 450), p("reply", 40, 500, 200, 550));
        assertEquals(Arrays.asList("Reply", "Post one"), ScreenReading.sentences(ps, WIN));
    }

    @Test public void aWrapperThatSaysItsChildrensWordsIsReadOnce() {
        List<ScreenReading.Piece> ps = new ArrayList<>();
        ps.add(p("Rahul, Coming in 5 min", 0, 300, 1080, 450)); // a Compose row's merged words
        ps.add(p("Rahul", 200, 310, 500, 360));
        ps.add(p("Coming in 5 min", 200, 370, 800, 420));
        assertEquals(Arrays.asList("Rahul, Coming in 5 min"), ScreenReading.sentences(ps, WIN));
    }

    @Test public void webTextSplitByALinkReadsAsOneSentence() {
        List<ScreenReading.Piece> ps = new ArrayList<>();
        ps.add(web("Read our", 40, 600, 220, 650));
        ps.add(web("privacy policy", 230, 600, 520, 650));
        ps.add(web("for details", 530, 600, 760, 650));
        ps.add(web("Accept", 40, 800, 240, 860));
        assertEquals(Arrays.asList("Read our privacy policy for details", "Accept"), ScreenReading.sentences(ps, WIN));
    }

    @Test public void oneTimeCodesAreNeverReadOut() {
        assertEquals("Your OTP is [code]. Do not share it.", ScreenReading.maskCodes("Your OTP is 482913. Do not share it."));
        assertEquals("Verification code: [code]", ScreenReading.maskCodes("Verification code: 4829 13"));
        assertEquals("Order 12345 shipped", ScreenReading.maskCodes("Order 12345 shipped"));
        List<ScreenReading.Piece> ps = Arrays.asList(p("Your OTP is 482913", 40, 300, 900, 360));
        assertEquals(Arrays.asList("Your OTP is [code]"), ScreenReading.sentences(ps, WIN));
    }

    @Test public void secretBoxesAreKnownByWhatTheyAreFor() {
        assertTrue(ScreenReading.secretBox("Enter OTP"));
        assertTrue(ScreenReading.secretBox("UPI PIN"));
        assertTrue(ScreenReading.secretBox("Card number"));
        assertFalse(ScreenReading.secretBox("Search"));
        assertFalse(ScreenReading.secretBox("Message"));
        assertFalse(ScreenReading.secretBox(null));
    }

    @Test public void navigationChromeByClassOrDeveloperName() {
        assertTrue(ScreenReading.chrome("com.google.android.material.bottomnavigation.BottomNavigationView", null));
        assertTrue(ScreenReading.chrome("com.google.android.material.tabs.TabLayout", ""));
        assertTrue(ScreenReading.chrome("android.widget.FrameLayout", "com.app:id/bottom_nav"));
        assertFalse(ScreenReading.chrome("android.widget.TextView", "com.app:id/toolbar_title"));
        assertFalse(ScreenReading.chrome(null, null));
    }

    @Test public void iconsAreSmallNextToTheScreen() {
        assertTrue(ScreenReading.iconSized(new int[] {0, 0, 120, 120}, 1080));
        assertFalse(ScreenReading.iconSized(new int[] {0, 0, 1080, 400}, 1080));
    }

    @Test public void anUnlabeledBoxTakesTheTextLeftOfItOrAboveIt() {
        List<int[]> rects = Arrays.asList(new int[] {40, 300, 240, 360}, new int[] {40, 500, 400, 550}, new int[] {40, 900, 900, 950});
        List<String> texts = Arrays.asList("Name", "Email", "A long paragraph about terms and conditions that is not a label");
        assertEquals("Name", ScreenReading.nearestLabel(new int[] {300, 290, 1000, 370}, rects, texts)); // left, same line
        assertEquals("Email", ScreenReading.nearestLabel(new int[] {40, 560, 1000, 660}, rects, texts)); // just above
        assertEquals("", ScreenReading.nearestLabel(new int[] {40, 1500, 1000, 1600}, rects, texts)); // nothing close
        assertEquals("", ScreenReading.nearestLabel(new int[] {40, 960, 1000, 1060}, rects, texts)); // a paragraph is no label
    }

    @Test public void aSwitchStateInItsRowComesAfterTheRowsWords() {
        List<ScreenReading.Piece> ps = Arrays.asList(row("switch on", 1, 1039, 300, 1040, 420), row("Wi-Fi", 1, 40, 310, 400, 360), row("Connected", 1, 40, 365, 400, 410));
        assertEquals(Arrays.asList("Wi-Fi, Connected, switch on"), ScreenReading.sentences(ps, WIN));
    }

    @Test public void speakJoinsSentencesAndStopsInTime() {
        assertEquals("Chats. Rahul, Coming in 5 min. Are you there?", ScreenReading.speak(Arrays.asList("Chats", "Rahul, Coming in 5 min.", "Are you there?"), 700));
        assertEquals("One.", ScreenReading.speak(Arrays.asList("One", "A sentence that is far too long"), 10));
        assertEquals("", ScreenReading.speak(new ArrayList<>(), 700));
    }
}
