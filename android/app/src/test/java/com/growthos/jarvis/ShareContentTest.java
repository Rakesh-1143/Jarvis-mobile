package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;
import org.junit.Test;

public class ShareContentTest {
    @Test public void readsOnlyTypesTheAiTakes() {
        assertEquals("image", ShareContent.kindOf("image/jpeg"));
        assertEquals("image", ShareContent.kindOf("image/png"));
        assertEquals("image", ShareContent.kindOf("image/webp"));
        assertEquals("image", ShareContent.kindOf("image/heic"));
        assertEquals("pdf", ShareContent.kindOf("application/pdf"));
        assertEquals("text", ShareContent.kindOf("text/plain"));
        assertEquals("text", ShareContent.kindOf("text/csv"));
        assertNull(ShareContent.kindOf("image/svg+xml"));
        assertNull(ShareContent.kindOf("video/mp4"));
        assertNull(ShareContent.kindOf("application/vnd.openxmlformats-officedocument.wordprocessingml.document"));
        assertNull(ShareContent.kindOf(null));
    }

    @Test public void capsSizes() {
        assertEquals(4 * 1024 * 1024, ShareContent.limitFor("image"));
        assertEquals(4 * 1024 * 1024, ShareContent.limitFor("pdf"));
        assertEquals(200 * 1024, ShareContent.limitFor("text"));
        assertTrue(ShareContent.tooBig("pdf", 5L * 1024 * 1024));
        assertFalse(ShareContent.tooBig("image", 3L * 1024 * 1024));
        assertFalse("unknown size is read with the cap", ShareContent.tooBig("image", -1));
        assertFalse("long text is cut, not skipped", ShareContent.tooBig("text", 10L * 1024 * 1024));
    }

    @Test public void prefersTheProvidersTypeOverWildcards() {
        assertEquals("image/png", ShareContent.resolveMime("image/png", "image/*", "x"));
        assertEquals("application/pdf", ShareContent.resolveMime(null, "*/*", "Report.PDF"));
        assertEquals("text/plain", ShareContent.resolveMime("text/plain; charset=UTF-8", null, null));
        assertEquals("image/jpeg", ShareContent.resolveMime("application/octet-stream", "image/jpeg", "a"));
        assertEquals("text/plain", ShareContent.resolveMime(null, null, "notes.md"));
        assertNull(ShareContent.resolveMime(null, "*/*", "archive.zip"));
    }

    @Test public void readsOnlyOtherAppsContentStreams() {
        assertTrue(ShareContent.readable("content", "com.android.providers.media.documents", "com.growthos.jarvis"));
        assertFalse(ShareContent.readable("file", "", "com.growthos.jarvis"));
        assertFalse(ShareContent.readable("file", null, "com.growthos.jarvis"));
        assertFalse(ShareContent.readable("content", "com.growthos.jarvis.fileprovider", "com.growthos.jarvis"));
        assertFalse(ShareContent.readable("content", "com.growthos.jarvis", "com.growthos.jarvis"));
        assertTrue(ShareContent.readable("content", "com.growthos.jarvisx", "com.growthos.jarvis"));
        assertFalse(ShareContent.readable(null, "x", "com.growthos.jarvis"));
    }

    @Test public void dropsAHalfCharacterAtTheCut() {
        byte[] full = "నమస్కారం".getBytes(StandardCharsets.UTF_8);
        byte[] cut = java.util.Arrays.copyOf(full, full.length - 1);
        String text = ShareContent.decodeText(cut, true);
        assertFalse(text.contains("�"));
        assertTrue("నమస్కారం".startsWith(text));
        assertEquals("hello", ShareContent.decodeText("hello".getBytes(StandardCharsets.UTF_8), false));
    }
}
