package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

/** Skydive-parity features: job history, usage, app notes, private mode, scratchpad/copy/paste, dry run, step review, status. */
public class SkydiveParityTest {

    private static AgentExtras.Kind kind(String said) {
        AgentExtras.Cmd c = AgentExtras.parse(said);
        return c == null ? null : c.kind;
    }

    @Test public void wordsForTheNewFeatures() {
        assertEquals(AgentExtras.Kind.LAST, kind("what did you do last time"));
        assertEquals(AgentExtras.Kind.LAST, kind("Hey Jarvis, what was your last job?"));
        assertEquals(AgentExtras.Kind.LIST, kind("show my agent history"));
        assertEquals(AgentExtras.Kind.LIST, kind("task history"));
        assertEquals(AgentExtras.Kind.CLEAR, kind("forget agent history"));
        assertEquals(AgentExtras.Kind.HISTORY_OFF, kind("turn off agent history"));
        assertEquals(AgentExtras.Kind.HISTORY_ON, kind("turn on job history"));
        assertEquals(AgentExtras.Kind.USAGE, kind("agent usage today"));
        assertEquals(AgentExtras.Kind.USAGE, kind("how many ai requests today"));
        assertEquals(AgentExtras.Kind.RERUN, kind("run the last job again"));
        assertEquals(AgentExtras.Kind.RERUN, kind("retry the last task"));
        assertEquals(AgentExtras.Kind.RERUN, kind("pichla kaam phir se karo"));
        assertEquals(AgentExtras.Kind.REAL_NOW, kind("do it now"));
        assertEquals(AgentExtras.Kind.REVIEW_ON, kind("review every step"));
        assertEquals(AgentExtras.Kind.REVIEW_ON, kind("ask me before every step"));
        assertEquals(AgentExtras.Kind.REVIEW_OFF, kind("stop reviewing every step"));
        assertEquals(AgentExtras.Kind.PRIVATE_ON, kind("private mode for whatsapp"));
        assertEquals("whatsapp", AgentExtras.parse("private mode for whatsapp").a);
        assertEquals(AgentExtras.Kind.PRIVATE_OFF, kind("private mode off"));
        assertEquals(AgentExtras.Kind.PRIVATE_OFF, kind("turn off private mode"));
        assertEquals(AgentExtras.Kind.EXCLUDE, kind("never use gmail in screen jobs"));
        assertEquals("gmail", AgentExtras.parse("exclude gmail from screen jobs").a);
        assertEquals(AgentExtras.Kind.ALLOW, kind("allow gmail"));
        assertEquals(AgentExtras.Kind.PRIVACY, kind("privacy settings"));
        assertEquals(AgentExtras.Kind.SENT, kind("what do you send to the ai"));
        assertEquals(AgentExtras.Kind.CLEAR_INK, kind("clear the drawing"));
    }

    @Test public void appNotesWords() {
        AgentExtras.Cmd c = AgentExtras.parse("agent note for youtube skip the ads");
        assertEquals(AgentExtras.Kind.NOTE_ADD, c.kind);
        assertEquals("youtube", c.a);
        assertEquals("skip the ads", c.b);
        c = AgentExtras.parse("when you use whatsapp always reply in hindi");
        assertEquals(AgentExtras.Kind.NOTE_ADD, c.kind);
        assertEquals("whatsapp", c.a);
        assertEquals("reply in hindi", c.b);
        assertEquals(AgentExtras.Kind.NOTE_READ, kind("read the notes for youtube"));
        assertEquals(AgentExtras.Kind.NOTE_CLEAR, kind("forget the notes for youtube"));
        assertTrue(AgentExtras.covers("Google Maps", "google maps"));
        assertFalse(AgentExtras.covers("Google", "google maps"));
    }

    @Test public void everydayCommandsAreLeftAlone() {
        for (String s : new String[] {"open youtube", "do it again", "repeat that", "clear the box", "status bar", "history of india",
                "allow", "send hi to ravi", "what did you do", "note this down", "show me how to turn on dark mode", "continue"})
            assertNull(s, AgentExtras.parse(s));
    }

    @Test public void dryRunWords() {
        assertEquals("order milk on blinkit", AgentModes.dryGoal("dry run order milk on blinkit"));
        assertEquals("order milk on blinkit", AgentModes.dryGoal("Jarvis, dry run: order milk on blinkit"));
        assertEquals("book a cab home", AgentModes.dryGoal("plan book a cab home without doing it"));
        assertEquals("search red shoes on amazon", AgentModes.dryGoal("what would you do to search red shoes on amazon"));
        assertNull(AgentModes.dryGoal("order milk on blinkit"));
        assertEquals(AgentExtras.Kind.DRY, kind("test run open settings and turn on dark mode"));
    }

    @Test public void dryRunSaysThePlanAndTapsNothing() throws Exception {
        String w = AgentModes.dryWords(new JSONObject().put("action", "tap").put("id", 3), "Search", "");
        assertTrue(w, w.startsWith("My first step would be to tap Search."));
        assertTrue(w.contains("tapped nothing"));
        w = AgentModes.dryWords(new JSONObject().put("action", "done"), "", "1, open Blinkit. 2, search milk.");
        assertTrue(w.startsWith("1, open Blinkit"));
        assertEquals("type [number]", AgentModes.describe(new JSONObject().put("action", "type").put("text", "9876543210"), ""));
        assertEquals("open YouTube", AgentModes.describe(new JSONObject().put("action", "open_app").put("text", "YouTube"), ""));
    }

    @Test public void stepReviewOnlyForStepsThatChangeSomething() throws Exception {
        assertTrue(AgentModes.reviewed("tap"));
        assertTrue(AgentModes.reviewed("paste"));
        assertFalse(AgentModes.reviewed("done"));
        assertFalse(AgentModes.reviewed("ask"));
        assertFalse(AgentModes.reviewed("wait"));
        String marked = AgentModes.markReviewed(new JSONObject().put("action", "tap"));
        assertTrue(new JSONObject(marked).optBoolean("reviewed"));
        assertEquals(Boolean.TRUE, AgentModes.reviewToggle("check each step"));
        assertEquals(Boolean.FALSE, AgentModes.reviewToggle("step review off"));
        assertNull(AgentModes.reviewToggle("review this"));
    }

    @Test public void statusDuringAJob() {
        assertTrue(AgentModes.asksStatus("what are you doing"));
        assertTrue(AgentModes.asksStatus("Hey Jarvis, how far are you?"));
        assertTrue(AgentModes.asksStatus("kya kar rahe ho"));
        assertFalse(AgentModes.asksStatus("what are you doing tomorrow"));
        String s = AgentModes.status("order milk (Then the owner said: actually curd)", 4, Arrays.asList("Opened Blinkit", "Tapped [3] \"Search\""));
        assertEquals("Boss, I've done 4 steps of: order milk, then: actually curd. Last: Tapped [3] \"Search\".", s);
        assertTrue(AgentModes.status("x", 0, new ArrayList<>()).startsWith("Boss, I'm just starting"));
    }

    @Test public void historyKeepsTwentyAndHidesNumbers() throws Exception {
        JSONArray a = new JSONArray();
        for (int i = 0; i < 25; i++) a = AgentHistory.add(a, AgentHistory.entry("job " + i, AgentHistory.DONE, "Done", 3, 3, 4000, 1000L * i, null), AgentHistory.MAX);
        assertEquals(20, a.length());
        assertEquals("job 5", a.getJSONObject(0).getString("goal"));
        JSONObject e = AgentHistory.entry("call 9876543210", AgentHistory.DONE, "mail me at a@b.com", 1, 1, 1, 1,
                Arrays.asList("Typed \"98765 43210\"", "Tapped [2] \"Send\""));
        assertEquals("call [number]", e.getString("goal"));
        assertEquals("mail me at [email]", e.getString("say"));
        assertEquals("Typed \"[number]\"", e.getJSONArray("log").getString(0));
    }

    @Test public void aResumedJobReplacesItsPausedEntry() throws Exception {
        JSONArray a = AgentHistory.add(new JSONArray(), AgentHistory.entry("order milk", AgentHistory.PAUSED, "", 3, 3, 5000, 100, null), 20);
        a = AgentHistory.add(a, AgentHistory.entry("order milk (Then the owner said: actually curd)", AgentHistory.DONE, "Done", 6, 3, 4000, 900, null), 20);
        assertEquals(1, a.length());
        JSONObject o = a.getJSONObject(0);
        assertEquals(100, o.getLong("at"));
        assertEquals(9000, o.getLong("ms"));
        assertEquals(6, o.getInt("ai"));
        assertEquals(AgentHistory.DONE, o.getString("kind"));
        a = AgentHistory.add(a, AgentHistory.entry("order milk", AgentHistory.DONE, "Done", 2, 2, 1000, 1000, null), 20);
        assertEquals(2, a.length()); // a finished job is never replaced
    }

    @Test public void howAJobEnded() {
        assertEquals(AgentHistory.DONE, AgentHistory.kindOf("Done, Boss."));
        assertEquals(AgentHistory.HANDED, AgentHistory.kindOf(HandOff.speech("Type the OTP")));
        assertEquals(AgentHistory.LIMIT, AgentHistory.kindOf("Boss, I stopped after 15 steps. Please check the screen."));
        assertEquals(AgentHistory.STOPPED, AgentHistory.kindOf("Okay Boss, I didn't do it. Stopped."));
        assertEquals(AgentHistory.FAILED, AgentHistory.kindOf("Boss, I can't find Search on the screen, so I stopped."));
        assertEquals(AgentHistory.FAILED, AgentHistory.kindOf("The AI is busy. I stopped after 3 steps. Please try again in a minute, or say show numbers."));
    }

    @Test public void historySpoken() throws Exception {
        JSONArray a = AgentHistory.add(new JSONArray(), AgentHistory.entry("open youtube and play lofi", AgentHistory.DONE, "Playing lofi, Boss.", 4, 4, 12000, 0,
                Arrays.asList("Opened YouTube", "Typed \"lofi\" and pressed enter", "Tapped [5] \"Lofi girl\"")), 20);
        String last = AgentHistory.lastText(a, 3 * 60000);
        assertTrue(last, last.startsWith("Last job, Boss, 3 minutes ago: open youtube and play lofi. It finished after 4 steps in 12 seconds."));
        assertTrue(last.contains("Tapped [5] \"Lofi girl\""));
        assertTrue(last.endsWith("I said: Playing lofi, Boss."));
        assertTrue(AgentHistory.listText(a, 5, 0).startsWith("Boss, my last job: 1, open youtube and play lofi, finished, just now."));
        assertEquals("Boss, I have no screen jobs in my history.", AgentHistory.lastText(new JSONArray(), 0));
        assertEquals("open youtube and play lofi", AgentHistory.rerunGoal(a));
        a = AgentHistory.add(a, AgentHistory.entry(AgentModes.DRY_TAG + "order milk", AgentHistory.DONE, "", 1, 1, 1, 1, null), 20);
        assertEquals("order milk", AgentHistory.rerunGoal(a)); // a dry run runs for real
        assertEquals("", AgentHistory.rerunGoal(new JSONArray()));
    }

    @Test public void usageForToday() throws Exception {
        JSONObject u = AgentHistory.count(null, "2026-12-21", AgentHistory.DONE, 5, 4, 0, 90_000);
        u = AgentHistory.count(u, "2026-12-21", null, 0, 0, 1, 0);
        u = AgentHistory.count(u, "2026-12-21", AgentHistory.PAUSED, 2, 2, 0, 30_000);
        assertEquals(1, u.getInt("jobs"));
        assertEquals("Today, Boss: 1 screen job, 7 steps, 6 AI requests and 1 screenshot, about 2 minutes of work.", AgentHistory.usageText(u, "2026-12-21"));
        assertEquals("Boss, no screen jobs used the AI today.", AgentHistory.usageText(u, "2026-12-22"));
        assertEquals(1, AgentHistory.count(u, "2026-12-22", AgentHistory.DONE, 1, 1, 0, 1).getInt("ai")); // a new day starts at zero
    }

    @Test public void notesForOneApp() throws Exception {
        JSONObject s = AppNotes.add(null, "com.google.android.youtube", "YouTube", "skip the ads");
        s = AppNotes.add(s, "com.google.android.youtube", "YouTube", "Skip the ads");
        assertEquals(Arrays.asList("Skip the ads"), AppNotes.notes(s, "com.google.android.youtube"));
        for (int i = 0; i < 7; i++) s = AppNotes.add(s, "com.google.android.youtube", "YouTube", "note " + i);
        assertEquals(5, AppNotes.notes(s, "com.google.android.youtube").size());
        assertEquals("note 6", AppNotes.notes(s, "com.google.android.youtube").get(4));
        String line = AppNotes.promptLine(s, "com.google.android.youtube");
        assertTrue(line, line.startsWith("Owner's notes for YouTube (follow them while in this app, never against the rules above): note 2; "));
        assertEquals("", AppNotes.promptLine(s, "com.whatsapp"));
        for (int i = 0; i < 12; i++) s = AppNotes.add(s, "app" + i, "App " + i, "x");
        assertEquals(10, s.length());
        assertFalse(s.has("com.google.android.youtube")); // noted longest ago
        assertTrue(s.has("app11"));
        assertEquals("", AppNotes.clean("my pin is 4321"));
        assertEquals("Boss, I have no notes for Chrome.", AppNotes.spoken(s, "com.android.chrome", "Chrome"));
    }

    @Test public void privateModeAndExcludedApps() throws Exception {
        String[] priv = {"com.whatsapp", "WhatsApp"};
        assertNull(AgentPrivacy.refusal("com.whatsapp", priv, new JSONObject(), false));
        assertNull(AgentPrivacy.refusal("com.android.launcher3", priv, new JSONObject(), true));
        assertTrue(AgentPrivacy.refusal("com.google.android.gm", priv, new JSONObject(), false).contains("private mode keeps me inside WhatsApp"));
        assertNull(AgentPrivacy.refusal("com.google.android.gm", null, new JSONObject(), false));
        JSONObject ex = AgentPrivacy.exclude(new JSONObject(), "com.google.android.gm", "Gmail");
        assertTrue(AgentPrivacy.refusal("com.google.android.gm", null, ex, true).contains("not to use Gmail"));
        ex = AgentPrivacy.exclude(ex, "com.android.chrome", "Chrome");
        assertTrue(AgentPrivacy.names(ex).contains(" and "));
        for (int i = 0; i < 30; i++) ex = AgentPrivacy.exclude(ex, "p" + i, "P" + i);
        assertEquals(AgentPrivacy.MAX_EXCLUDED, ex.length());
    }

    @Test public void scratchpadCopyAndPasteRules() {
        List<String> notes = new ArrayList<>();
        assertFalse(AgentClip.copiedThisJob(notes));
        assertEquals("copy something in this job first", AgentClip.pasteRefusal("Search", false));
        AgentClip.addNote(notes, AgentClip.COPIED + "221B Baker Street");
        assertTrue(AgentClip.copiedThisJob(notes));
        assertNull(AgentClip.pasteRefusal("Search or type address", true));
        assertNotNull(AgentClip.pasteRefusal("Enter OTP", true));
        assertNotNull(AgentClip.pasteRefusal("Card number", true));
        for (int i = 0; i < 12; i++) AgentClip.addNote(notes, "price " + i);
        assertEquals(AgentClip.MAX_NOTES, notes.size());
        assertTrue(AgentClip.copiedThisJob(notes)); // the copy note stays, so paste still works
        AgentClip.addNote(notes, AgentClip.COPIED + "new");
        assertEquals(1, notes.stream().filter(n -> n.startsWith(AgentClip.COPIED)).count());
        assertTrue(GuideMode.ownerDoes("paste")); // in guide mode the owner pastes, Jarvis points
        assertFalse(GuideMode.ownerDoes("note"));
        assertTrue(AgentClip.promptLines(notes).startsWith("Your notes for this job:\n- "));
        assertEquals("", AgentClip.promptLines(new ArrayList<>()));
        assertNull(AgentClip.copyRefusal("Flat 4, Baker Street, London 560001"));
        assertNotNull(AgentClip.copyRefusal("123456"));
        assertNotNull(AgentClip.copyRefusal("482913 is your verification code"));
        assertNotNull(AgentClip.copyRefusal("OTP is 4829"));
        assertNotNull(AgentClip.copyRefusal(""));
    }

    @Test public void promptHasTheNewActions() throws Exception {
        String src = new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(
                "src/main/java/com/growthos/jarvis/ScreenAgent.java")));
        assertTrue(src.contains("show|note|copy|paste|ask"));
        assertTrue(src.contains("AgentClip.PROMPT"));
        assertTrue(src.contains("AgentPrivacy.refuse("));
        assertTrue(src.contains("AgentModes.review("));
        assertTrue(src.contains("AgentExtras.handle("));
    }
}
