package com.growthos.jarvis;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** After "Shall I do it, Boss?" and a yes: tap only if the screen still shows the same thing (TapRecheck), and the hooks. */
public class TapRecheckTest {

    private static TapRecheck send(int l, int t, int r, int b) {
        return new TapRecheck("Send", "android.widget.ImageButton", "com.whatsapp:id/send", l, t, r, b);
    }

    @Test public void theSameButtonStillThereIsTapped() {
        assertTrue(TapRecheck.same(send(900, 2000, 1040, 2140), send(900, 2000, 1040, 2140)));
        assertTrue("a few pixels of layout jitter is still the same button", TapRecheck.same(send(900, 2000, 1040, 2140), send(904, 2006, 1044, 2146)));
        assertTrue("case and spaces in the words don't matter", TapRecheck.same(
                new TapRecheck(" Delete  chat", "Button", null, 0, 0, 200, 100), new TapRecheck("delete chat", "Button", "", 0, 0, 200, 100)));
    }

    @Test public void goneMeansDontTap() {
        assertFalse(TapRecheck.same(send(900, 2000, 1040, 2140), null));
        assertFalse(TapRecheck.same(null, send(900, 2000, 1040, 2140)));
    }

    @Test public void anotherThingUnderTheSquareMeansDontTap() {
        TapRecheck before = send(900, 2000, 1040, 2140);
        assertFalse("other words", TapRecheck.same(before, new TapRecheck("Call", "android.widget.ImageButton", "com.whatsapp:id/send", 900, 2000, 1040, 2140)));
        assertFalse("other kind", TapRecheck.same(before, new TapRecheck("Send", "android.widget.TextView", "com.whatsapp:id/send", 900, 2000, 1040, 2140)));
        assertFalse("other id", TapRecheck.same(before, new TapRecheck("Send", "android.widget.ImageButton", "com.whatsapp:id/call", 900, 2000, 1040, 2140)));
    }

    @Test public void aReusedListRowLowerDownIsAnotherOne() {
        TapRecheck row = new TapRecheck("Delete", "android.widget.Button", "app:id/delete", 800, 600, 1000, 700);
        assertFalse("the same Delete button of the next row after a scroll", TapRecheck.same(row, new TapRecheck("Delete", "android.widget.Button", "app:id/delete", 800, 720, 1000, 820)));
        assertFalse("moved sideways", TapRecheck.same(row, new TapRecheck("Delete", "android.widget.Button", "app:id/delete", 500, 600, 700, 700)));
        assertFalse("now much bigger", TapRecheck.same(row, new TapRecheck("Delete", "android.widget.Button", "app:id/delete", 800, 600, 1000, 900)));
    }

    @Test public void theYesIsFollowedByAFreshLook() throws Exception {
        String grid = src("ScreenGrid.java"), numbers = src("TapNumbers.java");
        int ask = grid.indexOf("Shall I do it, Boss?");
        assertTrue("the grid looks again after the yes", ask > 0 && grid.indexOf("TapRecheck.same(before, TapRecheck.of(now))", ask) > ask);
        assertTrue("and again refuses money apps and password boxes", grid.indexOf("look(s, cell2, a, turn, again)", ask) > ask && grid.contains("under.isPassword()"));
        assertTrue("numbers too", numbers.indexOf("still(n, before)", numbers.indexOf("Shall I tap it, Boss?")) > 0
                && numbers.indexOf("still(n, before)", numbers.indexOf("Shall I press it, Boss?")) > 0);
        assertTrue("never a password box after the yes", numbers.contains("return !n.isPassword() && n.isVisibleToUser() && TapRecheck.same("));
        assertTrue(TapRecheck.CHANGED.contains("the screen changed, so I didn't tap"));
    }

    private static String src(String f) throws Exception {
        return new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("src/main/java/com/growthos/jarvis/" + f)), java.nio.charset.StandardCharsets.UTF_8);
    }
}
