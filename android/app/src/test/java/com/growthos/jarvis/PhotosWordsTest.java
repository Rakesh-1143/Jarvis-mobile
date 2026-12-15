package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** "search photos for beach", "show me photos of amma", "open the last screenshot". */
public class PhotosWordsTest {
    private static String said(String t) { VoiceCommand c = VoiceCommand.parse(t); return c.type + "|" + c.target + "|" + c.message; }

    @Test public void photoSearches() {
        assertEquals("SEARCH|google photos|beach", said("search photos for beach"));
        assertEquals("SEARCH|google photos|yesterday", said("show photos from yesterday"));
        assertEquals("SEARCH|google photos|amma", said("show me photos of amma"));
        assertEquals("SEARCH|google photos|dogs", said("search for dogs on google photos"));
    }

    @Test public void screenshots() {
        assertEquals("OPEN_SCREEN|gallery|", said("open the last screenshot"));
        assertEquals("OPEN_SCREEN|gallery|", said("show my last photo"));
        org.junit.Assert.assertTrue(AppMatcher.isKnownApp("screenshots"));
    }
}
