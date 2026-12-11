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
        // Contacts, call log, calendar and SMS would be read with KALKI's own permissions: never.
        for (String a : new String[]{"com.android.contacts", "contacts", "call_log", "com.android.calendar", "calendar", "sms", "mms", "mms-sms", "telephony", "10@com.android.contacts", "COM.ANDROID.CONTACTS"})
            assertFalse(a, ShareContent.readable("content", a, "com.growthos.jarvis"));
        assertFalse(ShareContent.readable("content", "0@com.growthos.jarvis.fileprovider", "com.growthos.jarvis"));
        assertTrue(ShareContent.readable("content", "media", "com.growthos.jarvis"));
        assertTrue(ShareContent.readable("content", "com.whatsapp.provider.media", "com.growthos.jarvis"));
    }

    @Test public void dropsAHalfCharacterAtTheCut() {
        byte[] full = "నమస్కారం".getBytes(StandardCharsets.UTF_8);
        byte[] cut = java.util.Arrays.copyOf(full, full.length - 1);
        String text = ShareContent.decodeText(cut, true);
        assertFalse(text.contains("�"));
        assertTrue("నమస్కారం".startsWith(text));
        assertEquals("hello", ShareContent.decodeText("hello".getBytes(StandardCharsets.UTF_8), false));
    }

    @Test public void tooBigForMemoryKeepsOnlyTheName() throws Exception {
        org.json.JSONObject p = new org.json.JSONObject().put("mimeType", "image/*").put("previewOnly", true)
                .put("files", new org.json.JSONArray().put(new org.json.JSONObject().put("name", "a.png")));
        org.json.JSONObject small = ShareContent.withoutContent(p.put("content", new org.json.JSONObject().put("base64", "AAAA")), "a.png", "image/png");
        assertFalse(small.has("content"));
        assertTrue(p.has("content")); // the original is left alone
        assertEquals("too_big", small.getJSONObject("contentSkipped").getString("skipped"));
        assertEquals("a.png", small.getJSONObject("contentSkipped").getString("name"));
        assertEquals(ShareContent.MAX_BINARY_BYTES, small.getJSONObject("contentSkipped").getInt("limitBytes"));
        assertTrue(small.getBoolean("previewOnly"));
    }
}
