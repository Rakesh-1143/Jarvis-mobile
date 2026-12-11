package com.growthos.jarvis;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Collections;
import org.json.JSONObject;
import org.junit.Test;

/** Round seven: typed calls before Contacts is allowed, and the page's file inputs (every type, several files, the camera). */
public class RoundSevenAndroidTest {
    private static String source(String rel) throws Exception {
        for (String root : new String[]{"src/main/", "app/src/main/", "android/app/src/main/"}) {
            File f = new File(root + rel);
            if (f.exists()) return new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
        }
        throw new AssertionError("not found: " + rel);
    }

    private static String[] plan(String typed) {
        VoiceCommand c = TypedCommands.allowed(typed);
        assertEquals(typed, VoiceCommand.Type.CALL, c.type);
        return TypedCommands.callPlan(c.target, false, Collections::emptyList);
    }

    // ---------- A1. "call amma" without Contacts asks for it ----------

    @Test public void namesAskForContacts() {
        for (String t : new String[]{"call amma", "call ravi kumar", "dial priya", "call my mom", "call ravi kumar reddy"})
            assertArrayEquals(t, new String[]{null, TypedCommands.NEEDS_CONTACTS}, plan(t));
        // A number needs no Contacts.
        assertEquals("9876543210", plan("call 9876543210")[0]);
    }

    @Test public void chatAboutCallsStillGoesToTheChat() {
        for (String t : new String[]{"call ravi tomorrow", "call the police", "call stack overflow", "call amma at 5", "call ravi kumar reddy garu"})
            assertNull(t, plan(t));
        assertFalse(TypedCommands.looksLikeName("ravi2"));
        assertFalse(TypedCommands.looksLikeName("a b c d"));
        assertFalse(TypedCommands.looksLikeName(null));
        assertTrue(TypedCommands.looksLikeName("Amma"));
    }

    @Test public void needsContactsAnswer() throws Exception {
        String r = TypedCommands.needsContacts("amma");
        JSONObject o = new JSONObject(r);
        assertTrue(o.getBoolean("handled"));
        assertTrue(o.getBoolean("needsContacts"));
        assertTrue(o.getString("say").contains("amma"));
        assertTrue(TypedCommands.wantsContacts(r));
        assertFalse(TypedCommands.wantsContacts(TypedCommands.handled("Opening the dialer for Amma.")));
        assertEquals("Opening the dialer for Amma.", TypedCommands.sayOf(TypedCommands.handled("Opening the dialer for Amma.")));
        assertNull(TypedCommands.sayOf(TypedCommands.notHandled()));
        assertEquals("Allow Contacts so I can call people by name.", TypedCommands.CONTACTS_DENIED);
    }

    @Test public void appAsksThenRunsAgainAndOnlyDials() throws Exception {
        String main = source("java/com/growthos/jarvis/MainActivity.java");
        assertTrue(main.contains("TypedCommands.wantsContacts(r)"));
        assertTrue(main.contains("pendingCall=t;requestPermissions(new String[]{Manifest.permission.READ_CONTACTS},CONTACTS_REQUEST)"));
        assertTrue(main.contains("finishPendingCall(call)"));
        assertTrue(main.contains("TypedCommands.CONTACTS_DENIED"));
        for (String f : new String[]{"MainActivity.java", "TypedCommands.java", "FilePicker.java"})
            assertFalse(f, source("java/com/growthos/jarvis/" + f).contains("ACTION_CALL"));
    }

    // ---------- A4. every accept type ----------

    @Test public void acceptTypesBecomeMimeTypes() {
        assertArrayEquals(new String[]{"application/pdf", "text/plain", "image/*"},
                FilePicker.mimeTypes(new String[]{".pdf", ".TXT", "image/*"}, e -> null));
        // One entry with commas, and duplicates once.
        assertArrayEquals(new String[]{"application/pdf", "image/png"},
                FilePicker.mimeTypes(new String[]{".pdf, image/png,application/pdf"}, e -> null));
        // Unknown extensions go through the lookup, or are left out.
        assertArrayEquals(new String[]{"application/zip"},
                FilePicker.mimeTypes(new String[]{".zip", ".qqq"}, e -> e.equals("zip") ? "application/zip" : null));
        // Any file, or nothing given: no list (the picker shows everything).
        assertArrayEquals(new String[0], FilePicker.mimeTypes(new String[]{".pdf", "*/*"}, e -> null));
        assertArrayEquals(new String[0], FilePicker.mimeTypes(new String[]{""}, e -> null));
        assertArrayEquals(new String[0], FilePicker.mimeTypes(null, e -> null));
        // Junk is never passed on as a type.
        assertArrayEquals(new String[0], FilePicker.mimeTypes(new String[]{"not a type", "../x"}, e -> null));
    }

    @Test public void cameraOnlyForImageInputs() {
        assertTrue(FilePicker.wantsImage(new String[0]));
        assertTrue(FilePicker.wantsImage(new String[]{"application/pdf", "image/*"}));
        assertFalse(FilePicker.wantsImage(new String[]{"application/pdf", "text/plain"}));
    }

    @Test public void pickerAndCameraAreBuiltAsAsked() throws Exception {
        String src = source("java/com/growthos/jarvis/FilePicker.java");
        assertTrue(src.contains("Intent.ACTION_GET_CONTENT") && src.contains("Intent.CATEGORY_OPENABLE") && src.contains("setType(\"*/*\")"));
        assertTrue(src.contains("Intent.EXTRA_MIME_TYPES") && src.contains("Intent.EXTRA_ALLOW_MULTIPLE"));
        assertTrue(src.contains("MODE_OPEN_MULTIPLE"));
        // A5: the camera writes into a Pictures entry KALKI made, on Android 10+ only, and the entry goes on cancel.
        assertTrue(src.contains("isCaptureEnabled()") && src.contains("Build.VERSION.SDK_INT >= 29"));
        assertTrue(src.contains("MediaStore.ACTION_IMAGE_CAPTURE") && src.contains("MediaStore.EXTRA_OUTPUT") && src.contains("FLAG_GRANT_WRITE_URI_PERMISSION"));
        assertTrue(src.contains("else deletePhoto(shot)"));
        String main = source("java/com/growthos/jarvis/MainActivity.java");
        assertTrue(main.contains("filePicker.show(cb,p)"));
        assertFalse(main.contains("p.createIntent()"));
        assertFalse(source("AndroidManifest.xml").contains("android.permission.CAMERA"));
    }
}
