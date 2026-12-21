package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Known risks: review-mode phrasings, blind taps over money apps, cut-off streamed agent replies. */
public class KnownRisksTest {

    // ---------- 1. review mode phrasings ----------

    @Test public void reviewModeNaturalOnPhrasings() {
        for (String s : new String[] {"turn on review mode", "review mode on", "switch on step review", "check with me before each step",
                "Jarvis, turn on the review mode", "please enable review mode", "turn review mode on", "start step review mode",
                "ask me before every step", "ask before each step", "wait for my ok before every step", "review each step"}) {
            assertEquals(s, Boolean.TRUE, AgentModes.reviewToggle(s));
        }
    }

    @Test public void reviewModeNaturalOffPhrasings() {
        for (String s : new String[] {"turn off review mode", "review mode off", "switch off step review", "stop asking before each step",
                "stop asking me before every step", "stop checking with me before each step", "disable review mode", "exit review mode",
                "don't ask me before each step", "no need to ask before every step", "turn review mode off", "step review off"}) {
            assertEquals(s, Boolean.FALSE, AgentModes.reviewToggle(s));
        }
    }

    @Test public void reviewModeLeavesOtherCommandsAlone() {
        for (String s : new String[] {"review my messages", "review this", "turn on dark mode", "turn on reading mode", "check my steps",
                "how many steps today", "review mode", "ask me before sending", "stop asking", "turn on bluetooth", "check each message"}) {
            assertNull(s, AgentModes.reviewToggle(s));
        }
    }

    @Test public void reviewModeReachesTheAgentCommand() {
        AgentExtras.Cmd on = AgentExtras.parse("turn on review mode");
        assertNotNull(on);
        assertEquals(AgentExtras.Kind.REVIEW_ON, on.kind);
        AgentExtras.Cmd off = AgentExtras.parse("stop asking before each step");
        assertNotNull(off);
        assertEquals(AgentExtras.Kind.REVIEW_OFF, off.kind);
    }

    // ---------- 2. no blind tap over a money or password app ----------

    @Test public void noScreenTapWhenAMoneyAppIsInFrontOrTapped() {
        assertFalse("money or password app in front", AgentRules.tapSafe(false, true, true));
        assertFalse("the node itself is in a money app", AgentRules.tapSafe(true, false, true));
        assertFalse("nothing Jarvis may control on screen", AgentRules.tapSafe(false, false, false));
        assertTrue("ordinary app in front", AgentRules.tapSafe(false, false, true));
    }

    @Test public void clickChecksTheFrontAppBeforeTheGestureFallback() throws Exception {
        String src = source("WhatsAppSender.java");
        String click = src.substring(src.indexOf("static boolean click(WhatsAppSender s, AccessibilityNodeInfo n)"));
        click = click.substring(0, click.indexOf("\n    }\n"));
        int check = click.indexOf("AgentRules.tapSafe(");
        assertTrue(check > 0);
        assertTrue("checked before the gesture", check < click.indexOf("dispatchGesture"));
        assertTrue("the node click still comes first", click.indexOf("ACTION_CLICK") < check);
        assertTrue("same off-limits check as controlRoot()", click.contains("blocked(front.getPackageName())") && click.contains("blocked(nodePkg)"));
        assertTrue(click.contains("s.getRootInActiveWindow()") && click.contains("s.appRoot() != null"));
    }

    private static String source(String name) throws Exception {
        java.nio.file.Path p = java.nio.file.Paths.get("android/app/src/main/java/com/growthos/jarvis/" + name);
        if (!java.nio.file.Files.exists(p)) p = java.nio.file.Paths.get("src/main/java/com/growthos/jarvis/" + name);
        return new String(java.nio.file.Files.readAllBytes(p), java.nio.charset.StandardCharsets.UTF_8);
    }

    // ---------- 3. cut-off streamed agent replies ----------

    @Test public void usableNeedsAWholeStepWithAnAction() {
        assertTrue(AgentCall.usable("{\"action\":\"tap\",\"id\":3}"));
        assertTrue(AgentCall.usable("```json\n{\"action\":\"done\",\"say\":\"ok\"}\n```"));
        assertFalse(AgentCall.usable("{\"action\":\"tap\",\"id\":3,\"say\":\"Tapping"));
        assertFalse(AgentCall.usable("{\"id\":3}"));
        assertFalse(AgentCall.usable("{\"action\":\"  \"}"));
        assertFalse(AgentCall.usable(""));
        assertFalse(AgentCall.usable(null));
    }

    @Test public void cutOffStreamIsStreamedAgainOnceOnly() {
        String cut = "{\"action\":\"tap\",\"id\":3,\"sensitive\":false,\"sa";
        assertNull("nothing was acted on early", AgentStream.firstStep(cut));
        assertTrue(AgentCall.restream(0, true, 200, cut));
        assertTrue("a dropped connection mid-reply", AgentCall.restream(0, true, -1, cut));
        assertFalse("only one retry", AgentCall.restream(1, true, 200, cut));
    }

    @Test public void noRestreamWhenNotCutOff() {
        assertFalse("a whole step is used as is", AgentCall.restream(0, true, 200, "{\"action\":\"back\"}"));
        assertFalse("nothing arrived: the usual way handles it", AgentCall.restream(0, false, 429, ""));
        assertFalse("too slow: the usual way starts with another model", AgentCall.restream(0, true, -2, "{\"action\""));
        assertFalse("busy server", AgentCall.restream(0, true, 503, "{\"action\""));
    }

    @Test public void earlyFirstStepStillFiresBeforeACutOff() {
        String cut = "{\"action\":\"tap\",\"id\":2,\"then\":[{\"action\":\"type\",\"id\":2,\"te";
        String first = AgentStream.firstStep(cut);
        assertNotNull(first);
        assertTrue(AgentCall.usable(first));
    }
}
