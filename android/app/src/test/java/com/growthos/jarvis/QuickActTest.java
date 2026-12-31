package com.growthos.jarvis;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Locale;
import org.junit.Test;

/**
 * Plain opens act at once while Jarvis speaks (QuickAct), and nothing sensitive ever does: sending, calling, paying,
 * deleting and questions keep saying first and acting only after the owner's yes.
 */
public class QuickActTest {
    private static String src(String name) throws Exception {
        java.nio.file.Path p = java.nio.file.Paths.get("android/app/src/main/java/com/growthos/jarvis/" + name);
        if (!java.nio.file.Files.exists(p)) p = java.nio.file.Paths.get("src/main/java/com/growthos/jarvis/" + name);
        return new String(java.nio.file.Files.readAllBytes(p), java.nio.charset.StandardCharsets.UTF_8);
    }

    @Test public void openAppNoLongerWaitsForTheWords() throws Exception {
        String r = src("CommandRunner.java");
        assertFalse("\"Opening X.\" then opening, after the words", r.contains("s.say(\"Opening \" + app.label + \".\", () -> { AppOpener.open"));
        assertTrue(r.contains("QuickAct.open(s, \"Opening \" + app.label + \".\""));
        assertTrue(src("OpenWords.java").contains("QuickAct.open(s, \"Opening \" + site"));
    }

    @Test public void nothingSensitiveActsBeforeTheWords() throws Exception {
        for (String f : new String[]{"CommandRunner.java", "OpenWords.java", "AppPlaces.java", "EverydayJobs.java", "PeopleActions.java", "InApp.java"}) {
            for (String line : src(f).split("\n")) {
                if (!line.contains("QuickAct.")) continue;
                String l = line.toLowerCase(Locale.ROOT);
                for (String bad : new String[]{"send(", "sent", "call(", "dial", "pay", "delete", "remove", "post", "share", "confirm", "listen(", "?\""})
                    assertFalse(f + ": QuickAct on a sensitive step (" + bad + "): " + line.trim(), l.contains(bad));
            }
        }
    }

    @Test public void questionsAndConfirmsStaySayThenListen() throws Exception {
        String r = src("CommandRunner.java");
        assertTrue(r.contains("s.say(\"Forget everything you told me to remember, Boss?\", () -> s.listen("));
        String n = src("NoteCommands.java"); // notes: the question, then the answer, and only then are they deleted
        int asked = n.indexOf("notes, Boss?\""), heard = n.indexOf("() -> s.listen(", asked), deleted = n.indexOf("Notes.remove(");
        assertTrue(asked > 0 && heard > asked && deleted > heard);
        assertFalse(n.contains("QuickAct."));
        assertTrue("asking an AI app keeps saying first", r.contains("s.say(\"Asking \" + ai.label + \".\", () -> { AppOpener.open(s, share)"));
    }
}
