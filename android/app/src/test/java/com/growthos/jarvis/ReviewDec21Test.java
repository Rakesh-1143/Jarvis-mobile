package com.growthos.jarvis;

import static org.junit.Assert.*;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;

/** Bugs found reviewing the code added on Dec 21 (screenshots off the main thread, cut-off stream retry, filler, vision). */
public class ReviewDec21Test {
    private static String p(String s) { VoiceCommand c = VoiceCommand.parse(s); return c.type + "|" + c.target + "|" + (c.message == null ? "" : c.message); }

    // ---------- screenshots ----------

    @Test public void aPictureIsKeptWhenTheScreenBecameUnsafeWhileItWasMade() {
        byte[] jpeg = {1, 2, 3};
        assertNull("a password box or money app came up meanwhile", ShotWork.deliver(jpeg, () -> false));
        assertSame(jpeg, ShotWork.deliver(jpeg, () -> true));
        assertNull(ShotWork.deliver(null, () -> true));
    }

    @Test public void anyOffLimitsWindowOnScreenCounts() {
        List<CharSequence> split = Arrays.asList("com.whatsapp", "com.bank.app");
        assertTrue("a bank app beside WhatsApp (split screen)", ScreenGestures.anyBlocked(split, p -> p == null || p.toString().contains("bank")));
        assertFalse(ScreenGestures.anyBlocked(Arrays.asList("com.whatsapp", "com.android.chrome"), p -> p == null || p.toString().contains("bank")));
        List<CharSequence> unknown = new ArrayList<>();
        unknown.add(null);
        assertTrue("an app with no package name counts as off-limits", ScreenGestures.anyBlocked(unknown, p -> p == null));
    }

    @Test public void screenshotsAndBlindTapsCheckEveryWindowOnScreen() throws Exception {
        String g = source("ScreenGestures.java");
        String capture = between(g, "static void capture(", "\n    }\n") + between(g, "static void shoot(", "\n    }\n"); // the live caption goes off the screen in between
        assertTrue("checked before the picture", capture.indexOf("shotAllowed(s)") < capture.indexOf("takeScreenshot"));
        assertTrue("checked again before it is handed over", capture.contains("ShotWork.deliver(shot, () -> shotAllowed("));
        assertTrue("an out-of-memory still answers the caller", capture.contains("catch (Throwable"));
        String allowed = between(g, "static boolean shotAllowed(", "\n    }\n");
        assertTrue(allowed.contains("offLimitsOnScreen(s)") && allowed.contains("passwordOnScreen()"));
        assertTrue("password boxes in every app window", between(g, "static boolean passwordOnScreen()", "\n    }\n").contains("appRoots(s)"));
        String tapAt = between(g, "static boolean tapAt(", "\n    }\n");
        assertTrue(tapAt.indexOf("offLimitsOnScreen(s)") < tapAt.indexOf("dispatchGesture"));
        String w = source("WhatsAppSender.java");
        String click = between(w, "static boolean click(WhatsAppSender s, AccessibilityNodeInfo n)", "\n    }\n");
        assertTrue(click.indexOf("ScreenGestures.offLimitsOnScreen(s)") < click.indexOf("dispatchGesture"));
        String hold = between(w, "static boolean longPressNode(AccessibilityNodeInfo n)", "\n    }\n");
        int check = hold.indexOf("AgentRules.tapSafe(");
        assertTrue("the blind hold is checked like the blind tap", check > hold.indexOf("ACTION_LONG_CLICK") && check < hold.indexOf("dispatchGesture"));
    }

    // ---------- cut-off streamed step ----------

    @Test public void aFirstStepTheCallerTurnsDownDoesNotCountAsActedOn() {
        boolean[] fired = {false};
        List<String> got = new ArrayList<>();
        LiveText out = AgentCall.earlyText(fired, got::add);
        // no "sensitive" yet: ScreenAgent (AgentQueue.earlyOk) would not act on it
        out.add("{\"action\":\"tap\",\"id\":3,\"then\":[{\"action\":\"tap\",\"id\":5");
        assertFalse("not acted on, so a cut-off reply is still asked again", fired[0]);
        assertTrue(got.isEmpty());
    }

    @Test public void aFirstStepTheCallerTakesFiresOnce() {
        boolean[] fired = {false};
        List<String> got = new ArrayList<>();
        LiveText out = AgentCall.earlyText(fired, got::add);
        out.add("{\"action\":\"tap\",\"id\":3,\"sensitive\":false,\"then\":[{\"action\":\"tap\",");
        out.add("\"id\":5,\"sensitive\":false}]}");
        assertTrue(fired[0]);
        assertEquals(1, got.size());
        assertTrue(AgentQueue.earlyOk(got.get(0)));
    }

    // ---------- filler around a command ----------

    @Test public void fillerAtTheEndStaysInAMessage() {
        assertEquals("SEND_MESSAGE|ravi|i am coming now", p("hey message ravi saying i am coming now"));
        assertEquals("SEND_MESSAGE|bhai|come fast", p("quickly message bhai saying come fast"));
        assertEquals("SEND_MESSAGE|ravi|call me yaar", p("yaar message ravi saying call me yaar"));
        assertEquals("SEND_MESSAGE|amma|i'll be there in like 5 minutes", p("would you mind sending a message to amma saying i'll be there in like 5 minutes"));
    }

    @Test public void fillerAtTheEndStaysInTypedText() {
        assertEquals("TYPE||i love you na", p("hey type i love you na"));
    }

    @Test public void aNameThatLooksLikeFillerIsKept() {
        assertEquals("CALL|bhai|", p("hey call bhai"));
        assertEquals("CALL|papa|", p("hey bhai call papa"));
    }

    @Test public void fillerInANameLeavesTheMessageAlone() {
        assertEquals("SEND_MESSAGE|rahul yaar|kal milte hain na", p("bhai rahul yaar ko message bhejo ki kal milte hain na"));
        assertEquals("SEND_MESSAGE|rahul yaar|come home na", p("message rahul yaar saying come home na"));
    }

    @Test public void fillerIsStillDroppedAroundOtherCommands() {
        assertEquals("TOGGLE|wifi|on", p("can you please just quickly turn on the wifi for me"));
        assertEquals("TIMER|300|", p("set a timer for like 5 minutes"));
        assertEquals("OPEN_APP|youtube|", p("hey open youtube please"));
        assertEquals("CALL|rahul|", p("call rahul yaar"));
        assertEquals("CALL|ravi|", p("hey call ravi please"));
    }

    @Test public void fillerNeverMakesAPayment() {
        for (String s : new String[]{"hey pay ravi 500 now", "can you please pay ravi 500 rupees now", "bhai pay ravi 500 na"}) {
            VoiceCommand c = VoiceCommand.parse(s);
            // MONEY is the refusal ("I never send money"): it pays nothing. Nothing else may act on these words.
            assertTrue(s + ": " + c.type, c.type == VoiceCommand.Type.MONEY || c.type == VoiceCommand.Type.UNKNOWN);
            if (c.type == VoiceCommand.Type.MONEY) assertEquals(s, "ravi", c.target);
        }
    }

    @Test public void unleadKeepsTheEnd() {
        assertEquals("message ravi saying i am coming now", Reword2.unlead("hey can you message ravi saying i am coming now"));
        assertEquals("turn on the torch", Reword2.unlead("would you mind turning on the torch"));
        assertNull("bhai ko: a person", Reword2.unlead("bhai ko call karo"));
        assertTrue(Reword2.cutsTail("hey message ravi saying hi now"));
        assertFalse(Reword2.cutsTail("hey message ravi saying hi"));
    }

    // ---------- a model that can't see pictures ----------

    @Test public void aTextOnlyModelGetsNoScreenshot() {
        assertFalse("Groq's default is text only", AiRoute.seesImages(new AiProvider.Choice(AiProvider.GROQ, "openai/gpt-oss-120b", "")));
        assertFalse(AiRoute.seesImages(new AiProvider.Choice(AiProvider.DEEPSEEK, "deepseek-v4-pro", "")));
        assertTrue(AiRoute.seesImages(new AiProvider.Choice(AiProvider.OPENAI, "gpt-6-luna", "")));
        assertTrue(AiRoute.seesImages(new AiProvider.Choice(AiProvider.GEMINI, "gemini-3.6-flash", "")));
        assertTrue(AiRoute.seesImages(new AiProvider.Choice(AiProvider.CLAUDE, "claude-sonnet-5-5", "")));
        assertTrue("an empty model means the service's default", AiRoute.seesImages(new AiProvider.Choice(AiProvider.MISTRAL, "", "")));
    }

    @Test public void theAgentAsksForAScreenshotOnlyWhenTheModelSees() throws Exception {
        String a = source("ScreenAgent.java");
        int shot = a.indexOf("ScreenGestures.screenshot(marks(snap)");
        int check = a.lastIndexOf("AiRoute.seesImages(c)", shot);
        assertTrue(check > 0 && shot - check < 300);
    }

    private static String between(String src, String start, String end) {
        String s = src.substring(src.indexOf(start));
        return s.substring(0, s.indexOf(end));
    }

    private static String source(String name) throws Exception {
        java.nio.file.Path p = java.nio.file.Paths.get("android/app/src/main/java/com/growthos/jarvis/" + name);
        if (!java.nio.file.Files.exists(p)) p = java.nio.file.Paths.get("src/main/java/com/growthos/jarvis/" + name);
        return new String(java.nio.file.Files.readAllBytes(p), java.nio.charset.StandardCharsets.UTF_8);
    }
}
