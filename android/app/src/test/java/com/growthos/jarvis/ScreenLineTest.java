package com.growthos.jarvis;

import static org.junit.Assert.*;
import java.util.Arrays;
import java.util.Collections;
import org.junit.Test;

public class ScreenLineTest {
    @Test public void togglesAreNamedByWhatTheyAre() {
        assertEquals("switch on", ScreenLine.toggleKind("android.widget.Switch", true));
        assertEquals("switch off", ScreenLine.toggleKind("androidx.appcompat.widget.SwitchCompat", false));
        assertEquals("checkbox checked", ScreenLine.toggleKind("android.widget.CheckBox", true));
        assertEquals("checkbox unchecked", ScreenLine.toggleKind("android.widget.CheckedTextView", false));
        assertEquals("radio button selected", ScreenLine.toggleKind("android.widget.RadioButton", true));
        assertEquals("chip not selected", ScreenLine.toggleKind("com.google.android.material.chip.Chip", false));
        assertEquals("switch off", ScreenLine.toggleKind(null, false));
    }

    @Test public void tabsAreRecognised() {
        assertTrue(ScreenLine.isTab("com.google.android.material.tabs.TabLayout$TabView", "android.widget.LinearLayout"));
        assertTrue(ScreenLine.isTab("android.widget.LinearLayout", "android.widget.TabWidget"));
        assertTrue(ScreenLine.isTab("com.google.android.material.bottomnavigation.BottomNavigationItemView", null));
        assertFalse(ScreenLine.isTab("android.widget.Button", "android.widget.LinearLayout"));
    }

    @Test public void slidersAndProgressGiveTheirValue() {
        assertEquals("40%", ScreenLine.rangeValue(2, 0, 100, 40));
        assertEquals("50%", ScreenLine.rangeValue(1, 0, 1, 0.5f));
        assertEquals("3 of 15", ScreenLine.rangeValue(0, 0, 15, 3));
        assertEquals("2.5 of 5", ScreenLine.rangeValue(1, 0, 5, 2.5f));
        assertEquals("5 (1 to 10)", ScreenLine.rangeValue(0, 1, 10, 5));
    }

    @Test public void scrollWaysTellWhetherMoreIsThere() {
        assertEquals("can scroll down, up", ScreenLine.scrollWays(true, true, false, false));
        assertEquals("can scroll down", ScreenLine.scrollWays(false, true, false, false));
        assertEquals("", ScreenLine.scrollWays(false, false, false, false));
        // Plain forward/backward: down/up for a normal list, right/left for a sideways one.
        assertArrayEquals(new boolean[] {false, true, false, false}, ScreenLine.ways(true, false, false));
        assertArrayEquals(new boolean[] {false, false, true, false}, ScreenLine.ways(false, true, true));
        assertTrue(ScreenLine.sideways(1, 8));
        assertFalse(ScreenLine.sideways(20, 1));
    }

    @Test public void listPositions() {
        assertEquals("item 3 of 25", ScreenLine.position(2, 0, 25, 1));
        assertEquals("item 1", ScreenLine.position(0, 0, -1, -1));
        assertEquals("item 2 of 6", ScreenLine.position(0, 1, 1, 6)); // sideways carousel
        assertEquals("row 2, column 3", ScreenLine.position(1, 2, 10, 4));
        assertEquals("", ScreenLine.position(-1, -1, 5, 1));
        assertEquals("item 30", ScreenLine.position(29, 0, 25, 1)); // a count that doesn't fit is left out
    }

    @Test public void extraStatesOnlyWhenTheyAddSomething() {
        assertEquals("", ScreenLine.state("On", "switch on", "Wi-Fi"));
        assertEquals("", ScreenLine.state("Not checked", "checkbox unchecked", "Remember"));
        assertEquals("", ScreenLine.state("", "button", "x"));
        assertEquals("", ScreenLine.state("40%", "slider 40%", "Volume"));
        assertEquals("Downloading", ScreenLine.state("Downloading", "button", "Song"));
        assertEquals("", ScreenLine.state("a very long state description that goes on and on and on", "button", "x"));
    }

    @Test public void nearWordsAreShortAndUnique() {
        assertEquals("Wi-Fi, Connected", ScreenLine.near(Arrays.asList("Wi-Fi", " ", "Connected", "wi-fi"), ""));
        assertEquals("Connected", ScreenLine.near(Arrays.asList("Wi-Fi", "Connected"), "wi-fi"));
        assertEquals("", ScreenLine.near(Collections.<String>emptyList(), ""));
        assertTrue(ScreenLine.near(Arrays.asList("A rather long first label here", "and a second long one", "third"), "").length() <= ScreenLine.MAX_NEAR + 1);
    }

    @Test public void spotIsTheMiddleOfWhatIsOnScreen() {
        int[] screen = {0, 0, 1000, 2000};
        assertArrayEquals(new int[] {50, 5}, ScreenLine.spot(new int[] {0, 0, 1000, 200}, screen));
        // Half off the bottom: the middle of the part that shows, not a spot below the screen.
        assertArrayEquals(new int[] {50, 98}, ScreenLine.spot(new int[] {0, 1900, 1000, 2300}, screen));
        assertNull(ScreenLine.spot(new int[] {0, 2100, 1000, 2300}, screen));
    }

    @Test public void repeatsAndNesting() {
        int[] frame = {0, 0, 100, 100}, icon = {5, 5, 95, 95}, other = {200, 0, 300, 100};
        assertTrue(ScreenLine.repeats("Search", frame, "search", icon));
        assertFalse(ScreenLine.repeats("Search", frame, "Search", other));
        assertFalse(ScreenLine.repeats("Search", frame, "Menu", icon));
        assertFalse(ScreenLine.repeats("", frame, "", icon));
        assertFalse(ScreenLine.repeats(null, null, "Search", icon));
        assertTrue(ScreenLine.inside(frame, icon));
        assertFalse(ScreenLine.inside(icon, frame));
    }

    @Test public void opaqueViewsNeedAPicture() {
        int[] screen = {0, 0, 1000, 2000};
        assertEquals(0.5f, ScreenLine.share(new int[] {0, 0, 1000, 1000}, screen), 0.001f);
        assertTrue(ScreenLine.opaque("android.webkit.WebView", 0, 0.6f));
        assertFalse(ScreenLine.opaque("android.webkit.WebView", 12, 0.6f)); // the page is in the tree
        assertFalse(ScreenLine.opaque("android.webkit.WebView", 0, 0.05f)); // a tiny ad box
        assertTrue(ScreenLine.opaque("io.flutter.embedding.android.FlutterView", 0, 0.9f));
        assertFalse(ScreenLine.opaque("android.view.TextureView", 0, 0.9f)); // a video: text still works
        assertTrue(AgentVision.needsShot(0, 20, 1, true, 0, "open the menu"));
        assertFalse(AgentVision.needsShot(0, 20, 0, true, 0, "open the menu"));
    }

    @Test public void popUpsAreToldApartFromTheApp() {
        int[] screen = {0, 0, 1080, 2400};
        assertTrue(ScreenLine.popup(new int[] {80, 900, 1000, 1500}, screen, false));    // a dialog
        assertFalse(ScreenLine.popup(new int[] {0, 63, 1080, 2268}, screen, false));     // the app between the bars
        assertFalse(ScreenLine.popup(new int[] {0, 63, 1080, 1400}, screen, true));      // shrunk by the keyboard
        assertTrue(ScreenLine.popup(new int[] {0, 1700, 1080, 2400}, screen, false));    // a bottom menu
        assertFalse(ScreenLine.popup(new int[] {0, 0, 0, 0}, screen, false));
    }

    @Test public void aSwitchInsideItsRowIsNotASecondChoice() {
        AgentScreen.Snapshot s = new AgentScreen.Snapshot();
        s.labels.add("Wi-Fi"); s.rects.add(new int[] {0, 100, 1080, 250});   // the row
        s.labels.add("Wi-Fi"); s.rects.add(new int[] {900, 140, 1040, 210}); // its switch, named by the row
        s.labels.add("Bluetooth"); s.rects.add(new int[] {0, 250, 1080, 400});
        int best = s.find("wi-fi");
        assertEquals(0, best);
        assertEquals(-1, s.tie("wi-fi", best));
        s.labels.add("Wi-Fi"); s.rects.add(new int[] {0, 900, 1080, 1050});  // a real second "Wi-Fi" elsewhere
        assertEquals(3, s.tie("wi-fi", best));
    }

    @Test public void linesReadClearly() {
        assertEquals("[3] button \"Search\" @(50%,8%)", ScreenLine.line(3, "button", "Search", "", null, 50, 8));
        assertEquals("[4] switch on \"Wi-Fi\" (item 2 of 9) @(88%,31%)",
                ScreenLine.line(4, "switch on", "Wi-Fi", "", Arrays.asList("item 2 of 9"), 88, 31));
        assertEquals("[5] button (no label) next to \"Ravi\" @(10%,20%)", ScreenLine.line(5, "button", "", "Ravi", null, 10, 20));
        assertEquals("[6] list (40 items, can scroll down) @(50%,50%)",
                ScreenLine.line(6, "list", "", "", Arrays.asList("40 items", "can scroll down"), 50, 50));
        assertEquals("[7] text \"He said 'hi'\" @(1%,2%)", ScreenLine.line(7, "text", "He said \"hi\"", "", null, 1, 2));
        assertEquals("abc…", ScreenLine.clip("abc  def", 3));
    }
}
