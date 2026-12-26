package com.growthos.jarvis;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import org.junit.Test;

/** Voice Access style numbers and grid: the words and sums (ScreenNumberWords), and the hooks that wire them in. */
public class ScreenNumberWordsTest {

    private static String act(ScreenNumberWords.Act a) { return a == null ? null : a.toString(); }

    @Test public void scrollOnANumber() {
        assertEquals("scroll down 3", act(ScreenNumberWords.scrollOn("scroll down on 3")));
        assertEquals("scroll up 3", act(ScreenNumberWords.scrollOn("Hey Jarvis, scroll up on number three")));
        assertEquals("scroll down 2", act(ScreenNumberWords.scrollOn("scroll down in list two")));
        assertEquals("scroll right 4", act(ScreenNumberWords.scrollOn("scroll right on 4")));
        assertEquals("scroll down 3", act(ScreenNumberWords.scrollOn("scroll 3 down")));
        assertEquals("finger left = the list moves right", "scroll right 5", act(ScreenNumberWords.scrollOn("swipe left on 5")));
        assertTrue(ScreenNumberWords.isSwipe("swipe left on 5"));
        assertFalse(ScreenNumberWords.isSwipe("scroll down on 5"));
    }

    @Test public void plainScrollIsNotScrollOnANumber() {
        assertNull(ScreenNumberWords.scrollOn("scroll down"));
        assertNull(ScreenNumberWords.scrollOn("scroll down on instagram"));
        assertNull(ScreenNumberWords.scrollOn("scroll down on 0"));
        assertNull(ScreenNumberWords.scrollOn("tap 3"));
    }

    @Test public void gridActions() {
        assertEquals("tap 7", act(ScreenNumberWords.gridAct("tap 7")));
        assertEquals("tap 7", act(ScreenNumberWords.gridAct("7")));
        assertEquals("tap 7", act(ScreenNumberWords.gridAct("seven")));
        assertEquals("tap 12", act(ScreenNumberWords.gridAct("click on square 12")));
        assertEquals("tap 3", act(ScreenNumberWords.gridAct("hey jarvis tap number three")));
        assertEquals("swipe left 7", act(ScreenNumberWords.gridAct("swipe left on 7")));
        assertEquals("swipe up 7", act(ScreenNumberWords.gridAct("swipe up on seven")));
        assertEquals("swipe right 2", act(ScreenNumberWords.gridAct("swipe right 2")));
        assertEquals("swipe down 9", act(ScreenNumberWords.gridAct("swipe 9 down")));
        assertEquals("hold 7", act(ScreenNumberWords.gridAct("long press 7")));
        assertEquals("hold 4", act(ScreenNumberWords.gridAct("press and hold square four")));
        assertEquals("double 5", act(ScreenNumberWords.gridAct("double tap 5")));
        assertEquals("scroll down on a square is a finger swipe up", "swipe up 8", act(ScreenNumberWords.gridAct("scroll down on 8")));
    }

    @Test public void notGridActions() {
        assertNull(ScreenNumberWords.gridAct("tap settings"));
        assertNull(ScreenNumberWords.gridAct("swipe left"));
        assertNull(ScreenNumberWords.gridAct("open whatsapp"));
        assertNull(ScreenNumberWords.gridAct("tap 0"));
        assertNull(ScreenNumberWords.gridAct(""));
    }

    @Test public void holdANumber() {
        assertEquals(3, ScreenNumberWords.holdNumber("long press 3"));
        assertEquals(12, ScreenNumberWords.holdNumber("long tap on number twelve"));
        assertEquals(0, ScreenNumberWords.holdNumber("long press ravi"));
    }

    @Test public void showAndHideTheGrid() {
        assertTrue(ScreenNumberWords.showGrid("show grid"));
        assertTrue(ScreenNumberWords.showGrid("Hey Jarvis, show the grid"));
        assertTrue(ScreenNumberWords.showGrid("show me a grid on the screen"));
        assertTrue(ScreenNumberWords.showGrid("grid mode"));
        assertFalse(ScreenNumberWords.showGrid("show numbers"));
        assertTrue(ScreenNumberWords.hideGrid("hide grid"));
        assertTrue(ScreenNumberWords.hideGrid("hide numbers"));
        assertTrue(ScreenNumberWords.hideGrid("close the grid"));
        assertTrue(ScreenNumberWords.hideGrid("grid off"));
        assertFalse(ScreenNumberWords.hideGrid("hide the keyboard"));
        assertTrue("\"show grid\" was \"show numbers\" before; the grid hook comes first", AgentRules.showNumbers("show grid"));
    }

    @Test public void whichOneAnswers() {
        assertEquals(2, ScreenNumberWords.pick("2"));
        assertEquals(2, ScreenNumberWords.pick("tap 2"));
        assertEquals(2, ScreenNumberWords.pick("number two"));
        assertEquals(2, ScreenNumberWords.pick("the second one"));
        assertEquals(1, ScreenNumberWords.pick("first"));
        assertEquals(3, ScreenNumberWords.pick("tap the third one"));
        assertEquals(0, ScreenNumberWords.pick("agent"));
        assertEquals(0, ScreenNumberWords.pick("never mind"));
    }

    @Test public void agentAnswers() {
        assertEquals("", ScreenNumberWords.agent("agent"));
        assertEquals("", ScreenNumberWords.agent("okay agent"));
        assertEquals("", ScreenNumberWords.agent("agent please"));
        assertEquals("", ScreenNumberWords.agent("let the AI try"));
        assertEquals("", ScreenNumberWords.agent("use the ai"));
        assertEquals("open the reel menu", ScreenNumberWords.agent("agent, open the reel menu"));
        assertNull(ScreenNumberWords.agent("3"));
        assertNull(ScreenNumberWords.agent("no"));
        assertNull(ScreenNumberWords.agent("tap settings"));
    }

    @Test public void gridCells() {
        // 1080 x 2400 screen, 3 across, 4 down
        assertArrayEquals(new int[]{0, 0, 360, 600}, ScreenNumberWords.cell(1, 3, 4, 0, 0, 1080, 2400));
        assertArrayEquals(new int[]{720, 0, 1080, 600}, ScreenNumberWords.cell(3, 3, 4, 0, 0, 1080, 2400));
        assertArrayEquals(new int[]{0, 600, 360, 1200}, ScreenNumberWords.cell(4, 3, 4, 0, 0, 1080, 2400));
        assertArrayEquals(new int[]{360, 1200, 720, 1800}, ScreenNumberWords.cell(8, 3, 4, 0, 0, 1080, 2400));
        assertArrayEquals(new int[]{720, 1800, 1080, 2400}, ScreenNumberWords.cell(12, 3, 4, 0, 0, 1080, 2400));
        assertArrayEquals(new int[]{540, 1500}, ScreenNumberWords.middle(ScreenNumberWords.cell(8, 3, 4, 0, 0, 1080, 2400)));
        assertNull(ScreenNumberWords.cell(13, 3, 4, 0, 0, 1080, 2400));
        assertNull(ScreenNumberWords.cell(0, 3, 4, 0, 0, 1080, 2400));
        assertNull(ScreenNumberWords.cell(1, 3, 4, 0, 0, 0, 0));
        // an odd size still covers the whole box, squares side by side
        int[] last = ScreenNumberWords.cell(12, 3, 4, 0, 0, 1081, 2401);
        assertEquals(1081, last[2]);
        assertEquals(2401, last[3]);
        assertEquals(ScreenNumberWords.cell(1, 3, 4, 0, 0, 1081, 2401)[2], ScreenNumberWords.cell(2, 3, 4, 0, 0, 1081, 2401)[0]);
    }

    @Test public void gridSwipesStartInTheSquareAndStayOnScreen() {
        int[] c7 = ScreenNumberWords.cell(7, 3, 4, 0, 0, 1080, 2400); // bottom-left area: 0..360 x 1200..1800
        int[] left = ScreenNumberWords.swipe(c7, "left", 0, 0, 1080, 2400);
        assertArrayEquals(new int[]{180, 1500, 2, 1500}, left);
        int[] up = ScreenNumberWords.swipe(c7, "up", 0, 0, 1080, 2400);
        assertArrayEquals(new int[]{180, 1500, 180, 780}, up);
        int[] right = ScreenNumberWords.swipe(ScreenNumberWords.cell(5, 3, 4, 0, 0, 1080, 2400), "right", 0, 0, 1080, 2400);
        assertArrayEquals(new int[]{540, 900, 918, 900}, right);
        int[] down = ScreenNumberWords.swipe(ScreenNumberWords.cell(11, 3, 4, 0, 0, 1080, 2400), "down", 0, 0, 1080, 2400);
        assertEquals(2398, down[3]);
    }

    @Test public void threeLikeButtonsAreAllChoices() {
        int[] scores = {105, 105, 105};
        int[][] rects = {{900, 1500, 1000, 1600}, {900, 300, 1000, 400}, {900, 900, 1000, 1000}};
        assertEquals("reading order: top first", Arrays.asList(1, 2, 0), ScreenNumberWords.choose(scores, rects));
    }

    @Test public void anExactMatchBeatsLooserOnes() {
        int[] scores = {105, 85, 65, 50};
        int[][] rects = {{0, 0, 100, 100}, {0, 200, 100, 300}, {0, 400, 100, 500}, {0, 600, 100, 700}};
        assertEquals(Collections.singletonList(0), ScreenNumberWords.choose(scores, rects));
        assertEquals("two that both start with the words", Arrays.asList(1, 2), ScreenNumberWords.choose(new int[]{0, 85, 80, 50}, rects));
    }

    @Test public void oneTapTargetCountsOnce() {
        // the text "Ravi" and the description "Ravi" both inside one tappable chat row: one choice, not two
        int[] scores = {100, 105};
        int[][] rects = {{0, 300, 1080, 450}, {0, 300, 1080, 450}};
        assertEquals(1, ScreenNumberWords.choose(scores, rects).size());
        // a row that holds a smaller matching button: the smaller one
        int[][] nested = {{0, 300, 1080, 450}, {900, 320, 1000, 420}};
        assertEquals(Collections.singletonList(1), ScreenNumberWords.choose(new int[]{100, 100}, nested));
    }

    @Test public void nothingMatches() {
        assertTrue(ScreenNumberWords.choose(new int[]{0, 0}, new int[][]{{0, 0, 10, 10}, {0, 20, 10, 30}}).isEmpty());
        assertTrue(ScreenNumberWords.choose(new int[0], new int[0][]).isEmpty());
        assertTrue("an empty box is never a choice", ScreenNumberWords.choose(new int[]{100}, new int[][]{{5, 5, 5, 5}}).isEmpty());
    }

    @Test public void bands() {
        assertEquals(3, ScreenNumberWords.band(105));
        assertEquals(3, ScreenNumberWords.band(100));
        assertEquals(2, ScreenNumberWords.band(85));
        assertEquals(1, ScreenNumberWords.band(65));
        assertEquals(0, ScreenNumberWords.band(55));
    }

    @Test public void hooksAreWiredIn() throws Exception {
        String runner = src("CommandRunner.java"), agent = src("ScreenAgent.java"), numbers = src("TapNumbers.java"), grid = src("ScreenGrid.java");
        int tap = runner.indexOf("case TAP:");
        int hook = runner.indexOf("TapChoice.handle(s, heard, c.target)", tap), none = runner.indexOf("if (seen == null) {", tap), ai = runner.indexOf("on screen: asking the AI", tap);
        assertTrue("the TAP case asks which one before it taps", hook > tap && hook < runner.indexOf("String label = WhatsAppSender.tap(c.target);", tap));
        assertTrue("own words with no such button (\"mute this chat\") go to the AI at once, \"tap mute\" gets the numbers",
                none > tap && ai > none && ai < hook && runner.substring(none, ai).contains("!heard.toLowerCase(Locale.ROOT).matches(\".*\\\\b(?:tap|click|press|touch|hit)\\\\b.*\")"));
        assertTrue("never for the AI's own taps", runner.contains("if (!fromBrain && TapChoice.handle("));
        int cmd = agent.indexOf("TapNumbers.command(heard, turn)");
        assertTrue("before show numbers (\"show grid\") and before the whole-screen swipe (\"swipe left on 7\")",
                cmd > agent.indexOf("WhatsAppSender.controlRoot() == null) return false") && cmd < agent.indexOf("AgentRules.showNumbers(heard)") && cmd < agent.indexOf("AgentRules.swipe(heard)"));
        assertTrue("taps still ask first on send/pay/delete", numbers.contains("if (risky(n))") && numbers.contains("AgentRules.sensitive(RiskWords.check("));
        assertTrue("no password boxes", numbers.contains("!n.isPassword()") && grid.contains("under.isPassword()"));
        assertTrue("the grid lets touches through", grid.contains("FLAG_NOT_TOUCHABLE") && grid.contains("ScreenAgent.overlayParams("));
        assertTrue("the grid never touches money apps", grid.contains("WhatsAppSender.controlRoot()") && grid.contains("ScreenGestures.offLimitsOnScreen(s)"));
        assertTrue("the grid goes when the screen changes", numbers.contains("ScreenGrid.windowChanged(pkg, cls)"));
    }

    private static String src(String f) throws Exception {
        return new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("src/main/java/com/growthos/jarvis/" + f)), java.nio.charset.StandardCharsets.UTF_8);
    }
}
