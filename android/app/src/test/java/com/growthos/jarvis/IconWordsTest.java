package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import org.junit.Test;

public class IconWordsTest {
    private static String corner(String words) { String[] i = IconWords.icon(words); return i == null ? null : i[i.length - 1]; }
    private static boolean has(String words, String label) { String[] i = IconWords.icon(words); return i != null && Arrays.asList(i).contains(label); }
    private static String tap(String said) { VoiceCommand c = VoiceCommand.parse(said); return c.type + "|" + c.target; }

    @Test public void menuWords() {
        for (String w : new String[]{"hamburger", "the hamburger", "hamburger menu", "hamburger icon", "three lines", "3 lines", "two lines", "menu", "menu icon",
                "side menu", "navigation", "navigation drawer", "drawer", "sidebar", "nav menu", "three horizontal lines"}) {
            assertEquals(w, "top-left", corner(w));
            assertTrue(w, has(w, "open navigation menu"));
            assertFalse(w, has(w, "more options")); // three dots are another button
        }
    }

    @Test public void otherIcons() {
        assertEquals("top-right", corner("three dots"));
        assertEquals("top-right", corner("more options"));
        assertEquals("top-right", corner("3 dots"));
        assertFalse(has("three dots", "menu"));
        assertEquals("top-left", corner("back arrow"));
        assertTrue(has("back", "navigate up"));
        assertTrue(has("send", "send message"));
        assertTrue(has("arrow", "send"));
        assertTrue(has("send button", "send"));
        assertTrue(has("magnifying glass", "search"));
        assertTrue(has("search icon", "search"));
        assertTrue(has("cross", "close"));
        assertTrue(has("x", "close"));
        assertTrue(has("plus", "add"));
        assertTrue(has("add", "add files"));
        assertTrue(has("new chat", "start new chat"));
        assertTrue(has("pencil", "edit"));
        assertTrue(has("edit icon", "compose"));
        // No blind corner guess for these: the wrong button could be tapped.
        for (String w : new String[]{"send", "search", "close", "plus", "pencil", "new chat"}) assertEquals(w, "", corner(w));
        assertNull(IconWords.icon("projects"));
        assertNull(IconWords.icon("login"));
    }

    @Test public void fallbackCorner() {
        assertEquals("top-left", IconWords.fallbackCorner(IconWords.icon("three lines"), "three lines", ""));
        assertEquals("top-left", IconWords.fallbackCorner(IconWords.icon("three lines"), "three lines", "top"));
        assertEquals("bottom-left", IconWords.fallbackCorner(IconWords.icon("menu"), "menu", "bottom"));
        assertEquals("top-right", IconWords.fallbackCorner(IconWords.icon("menu"), "menu", "right"));
        assertEquals("bottom-right", IconWords.fallbackCorner(IconWords.icon("three dots"), "three dots", "bottom-right"));
        assertEquals("top-right", IconWords.fallbackCorner(null, "", "top-right")); // "tap the top right icon"
        assertEquals("bottom-right", IconWords.fallbackCorner(null, "icon", "bottom-right"));
        assertEquals("", IconWords.fallbackCorner(null, "projects", "bottom"));
        assertEquals("", IconWords.fallbackCorner(IconWords.icon("send"), "send", "bottom-right"));
        assertEquals("", IconWords.fallbackCorner(null, "", ""));
    }

    @Test public void pickCorner() {
        // 1080x2400 screen: a "Chats" text tab at the very corner, the icon-only menu just right of it, three dots top-right.
        int[][] boxes = {{0, 100, 120, 200}, {130, 100, 250, 200}, {960, 100, 1080, 200}, {960, 2200, 1080, 2300}};
        boolean[] iconOnly = {false, true, true, true};
        assertEquals(1, IconWords.pickCorner("top-left", boxes, iconOnly, 1080, 2400));
        assertEquals(2, IconWords.pickCorner("top-right", boxes, iconOnly, 1080, 2400));
        assertEquals(3, IconWords.pickCorner("bottom-right", boxes, iconOnly, 1080, 2400));
        assertEquals(-1, IconWords.pickCorner("bottom-left", boxes, iconOnly, 1080, 2400));
        assertEquals(0, IconWords.pickCorner("top-left", new int[][]{{0, 100, 120, 200}}, new boolean[]{false}, 1080, 2400));
        assertEquals(-1, IconWords.pickCorner("", boxes, iconOnly, 1080, 2400));
    }

    @Test public void pointedSentences() {
        assertEquals("three lines at the top", IconWords.tapPhrase("on top there are three lines can you click on it"));
        assertEquals("three lines at the top", IconWords.tapPhrase("On top, there are three lines. Can you click on it?"));
        assertEquals("three lines at the top", IconWords.tapPhrase("there are three lines on top can you tap it"));
        assertEquals("pencil at the top left", IconWords.tapPhrase("at the top left there is a pencil icon tap it"));
        assertEquals("three dots", IconWords.tapPhrase("there are three dots please press it"));
        assertEquals("login", IconWords.tapPhrase("there is a button called login can you click on it"));
        assertEquals("side menu", IconWords.tapPhrase("open the side menu"));
        assertEquals("navigation drawer", IconWords.tapPhrase("open navigation drawer"));
        assertEquals("hamburger menu", IconWords.tapPhrase("open the hamburger menu"));
        assertNull(IconWords.tapPhrase("open whatsapp"));
        assertNull(IconWords.tapPhrase("there are three lines"));
        assertNull(IconWords.tapPhrase("on top there are so many things that are not working in real time can you fix it"));
    }

    /** YouTube's button says "Enter fullscreen", and "subtitles" are "captions" there. */
    @Test public void videoButtons() {
        assertTrue(java.util.Arrays.asList(IconWords.icon("full screen")).contains("enter fullscreen"));
        assertTrue(java.util.Arrays.asList(IconWords.icon("subtitles")).contains("captions"));
        assertEquals("no guess by place", "", IconWords.fallbackCorner(IconWords.icon("full screen"), "full screen", ""));
    }

    @Test public void reachesTap() {
        assertEquals("TAP|three lines at the top", tap("on top there are three lines can you click on it"));
        assertEquals("TAP|three lines at the top", tap("Hey Jarvis, on top there are three lines. Can you click on it?"));
        assertEquals("TAP|hamburger", tap("click on the hamburger"));
        assertEquals("TAP|three lines at the top", tap("tap the three lines at the top"));
        assertEquals("TAP|side menu", tap("open the side menu"));
        assertEquals("TAP|menu", tap("click the menu icon"));
        assertEquals("TAP|menu", tap("open the menu"));
        assertEquals("TAP|more options", tap("open the three dots menu"));
        assertEquals("TAP|top right", tap("tap the top right icon"));
        assertEquals("TAP|send", tap("click send"));
        assertEquals("OPEN_APP|whatsapp", tap("open whatsapp"));
    }
}
