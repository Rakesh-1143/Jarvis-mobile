package com.growthos.jarvis;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;

/** {@link SpokenHelp} and the spoken parts of {@link SetupHealth}: short help, the setup check, failures that name the fix. */
public class SpokenHelpTest {

    private static Readiness.Item item(String key, boolean ok) { return new Readiness.Item(key, key, "why", ok); }

    @Test public void helpSentences() {
        for (String t : new String[]{"what commands do you know", "which commands do you know", "what all commands do you know", "what things can you do", "what are you able to do",
                "what commands can i say", "list your commands", "how do i use jarvis", "how does jarvis work", "help karo", "madad karo", "mujhe help chahiye",
                "kya kya kar sakte ho", "tum kya kya kar sakte ho", "aap kya kar sakte ho"})
            assertArrayEquals(t, new String[]{"HELP", ""}, SpokenHelp.parse(t));
    }

    @Test public void setupCheckSentences() {
        for (String t : new String[]{"setup check", "run setup check", "run a setup check", "health check", "is everything okay", "is everything fine", "is everything working",
                "why aren't you working", "why are you not working properly", "why isn't jarvis working", "why don't you work", "why is nothing working", "you're not working",
                "kya sab theek hai", "sab theek hai kya", "kya sab set hai", "setup theek hai kya", "jarvis kaam kyun nahi kar raha hai", "anni set ayyaya", "setup antha okay na"})
            assertArrayEquals(t, new String[]{"READINESS", "check"}, SpokenHelp.parse(t));
    }

    @Test public void openSetupSentences() {
        String[][] said = {{"open jarvis setup", "open"}, {"open settings of jarvis", "open"}, {"open jarvis settings", "open"}, {"open the jarvis setup page", "open"},
                {"open kalki settings", "open"}, {"open your settings", "open"}, {"show me jarvis setup", "open"}, {"go to jarvis's settings", "open"}, {"jarvis setup kholo", "open"},
                {"open jarvis setup ai key", "open:ai"}, {"open jarvis setup for the api key", "open:ai"}, {"open ai key settings", "open:ai"}, {"open the api key settings", "open:ai"},
                {"where do i paste my api key", "open:ai"}, {"open jarvis setup always on", "open:always"}, {"open jarvis battery settings", "open:always"},
                {"open jarvis setup screen jobs", "open:screen"}, {"open jarvis hey jarvis settings", "open:voice"}, {"open jarvis setup basics", "open:basics"}};
        for (String[] s : said) assertArrayEquals(s[0], new String[]{"READINESS", s[1]}, SpokenHelp.parse(s[0]));
        // the phone's own pages and other sentences are not ours
        for (String t : new String[]{"open settings", "open battery settings", "open voice settings", "open wifi settings", "help", "what can you do", "is it raining", "open jarvis"})
            assertNull(t, SpokenHelp.parse(t));
    }

    @Test public void fixModeOnlyWhenAskedToFix() {
        assertTrue(SpokenHelp.fixMode("", "what do you still need"));
        assertTrue(SpokenHelp.fixMode("", "finish the setup"));
        assertTrue(SpokenHelp.fixMode("", "make my phone fully automatic"));
        assertTrue(SpokenHelp.fixMode("", "inka emi kavali"));
        assertFalse(SpokenHelp.fixMode("", "is everything set up"));
        assertFalse(SpokenHelp.fixMode("", "are you ready"));
        assertFalse(SpokenHelp.fixMode("check", "what do you need"));
        assertFalse(SpokenHelp.fixMode("open", "open jarvis setup"));
    }

    @Test public void shortHelpIsShortAndHonestAboutTheKey() {
        String withKey = SpokenHelp.spoken(true, true), noKey = SpokenHelp.spoken(false, false);
        for (String s : new String[]{withKey, noKey}) {
            int sentences = s.split("[.?!](\\s|$)").length;
            assertTrue(s, sentences >= 3 && sentences <= 5);
            assertTrue(s, s.startsWith("Boss, ") && s.contains("call Amma") && s.contains("is everything set up"));
        }
        assertTrue(withKey.contains("notifications") && withKey.contains("ask me anything"));
        assertTrue(noKey.contains("AI service and key") && !noKey.contains("notifications"));
    }

    @Test public void theCardExamplesWork() {
        List<String> wrong = new ArrayList<>();
        for (String[] g : SpokenHelp.CARD)
            for (int i = 1; i < g.length; i++) {
                VoiceCommand c = VoiceCommand.parse(g[i]);
                boolean bigJob = g[0].startsWith("AI"); // questions and many-step jobs go to the AI: not a parsed command
                boolean live = LiveMode.command(g[i]) != null || InterpretWords.start(g[i], "te", "hi") != null || Eyes.command(g[i], false, true) != null || TypingWords.starts(g[i]);
                boolean fact = g[0].startsWith("Facts") && FactsTest.FACTS.find(g[i], java.util.Calendar.getInstance()) != null;
                if (g[0].startsWith("Live") ? !live : !bigJob && !fact && c.type == VoiceCommand.Type.UNKNOWN) wrong.add(g[i]);
            }
        assertEquals("card examples not understood: " + wrong, 0, wrong.size());
        String text = SpokenHelp.cardText();
        assertTrue(text.startsWith("Phone: call Amma · ") && text.contains("\nMessages: ") && text.contains("\nScreen: ") && text.contains("\nFacts (no key or internet needed): ") && text.contains("\nLive (needs a Gemini key): ") && text.contains("\nAI (needs an AI key): ") && text.contains("\nSetup: "));
    }

    @Test public void sectionsMatchTheSetupScreen() throws Exception {
        String screen = new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("src/main/java/com/growthos/jarvis/AssistantSetupActivity.java")), java.nio.charset.StandardCharsets.UTF_8);
        for (String sec : new String[]{"ai", "basics", "voice", "screen", "always", "memory", "advanced"}) {
            String name = SetupHealth.sectionName(sec);
            assertTrue(sec, screen.contains("group(\"" + sec + "\", \"" + name + "\""));
        }
        for (String key : new String[]{"mic", "wake", "assistant", "battery", "saver", "unused", "data", "alarms", "notifications", "control", "write", "contacts", "phone", "gemini"})
            assertFalse(key, SetupHealth.section(key).isEmpty());
    }

    @Test public void everythingSetUp() {
        assertEquals("Everything is set up, Boss.", SetupHealth.spokenCheck(Arrays.asList(item("mic", true), item("control", true))));
        assertEquals("", SetupHealth.sectionToOpen(Arrays.asList(item("mic", true))));
    }

    @Test public void topTwoProblemsWithTheFix() {
        List<Readiness.Item> items = Arrays.asList(item("mic", true), item("battery", false), item("control", false), item("contacts", false), item("gemini", false));
        String said = SetupHealth.spokenCheck(items);
        assertEquals("Boss, 4 things need you. First: There's no AI key yet, so I can't answer questions or do bigger jobs. Say open Jarvis setup and paste one under AI service and key. "
                + "Next: Jarvis control is off, so I can't tap, type or scroll in apps. Turn it on under Basics to get started. 2 more are listed at the top of Jarvis setup.", said);
        assertEquals("ai", SetupHealth.sectionToOpen(items));
        assertEquals("Boss, one thing needs you. Hey Jarvis is off. Say open Jarvis setup and turn it on under Hey Jarvis and your voice.",
                SetupHealth.spokenCheck(Arrays.asList(item("wake", false), item("mic", true))));
        assertTrue(SetupHealth.spokenCheck(Arrays.asList(item("saver", false), item("post", false), item("write", false))).endsWith("One more is listed at the top of Jarvis setup."));
    }

    @Test public void fixModeAndOpenWords() {
        assertEquals("Boss, 2 things left. Next: Jarvis control is off, so I can't tap, type or scroll in apps.",
                SetupHealth.spokenNext(Arrays.asList(item("write", false), item("control", false))));
        assertEquals("Opening Jarvis setup, Boss.", SpokenHelp.openWords("", ""));
        assertEquals("Opening AI service and key in Jarvis setup, Boss. There's no AI key yet, so I can't answer questions or do bigger jobs. Paste one under AI service and key.",
                SpokenHelp.openWords("ai", SetupHealth.shortFix("gemini")));
    }

    @Test public void failuresNameTheFixAndWhere() {
        assertEquals("Boss, Jarvis control is off, so I can't tap, type or scroll in apps. Say open Jarvis setup and turn it on under Basics to get started.", SetupHealth.fixLine("control"));
        assertTrue(SetupHealth.fixLine("battery").endsWith("set the battery to Unrestricted under Always on."));
        assertTrue(SetupHealth.fixLine("post").endsWith("under What to do next."));
        assertTrue(WakeWordService.CONTROL_OFF.contains("under Basics to get started"));
        assertTrue(GeminiClient.problemText(GeminiClient.Problem.NO_KEY, AiProvider.GEMINI).contains("under AI service and key"));
        assertTrue(PhoneTips.stopReason(false, false, false, true).contains("under Always on"));
        assertTrue(PhoneTips.stopReason(false, true, false, false).contains("under Basics to get started"));
    }

    /** No spoken string still points to old places: "KALKI Settings", "under AI key", "Jarvis send". */
    @Test public void noStaleSetupWords() throws Exception {
        List<String> stale = new ArrayList<>();
        try (java.util.stream.Stream<java.nio.file.Path> files = java.nio.file.Files.list(java.nio.file.Paths.get("src/main/java/com/growthos/jarvis"))) {
            for (java.nio.file.Path f : (Iterable<java.nio.file.Path>) files::iterator) {
                String src = new String(java.nio.file.Files.readAllBytes(f), java.nio.charset.StandardCharsets.UTF_8);
                for (String old : new String[]{"in KALKI Settings", "save it in KALKI Settings", "under AI key.", "under AI service.\"", "turn on Jarvis send", "Choose KALKI in Jarvis setup", "allow contacts in Jarvis setup"})
                    if (src.contains(old)) stale.add(f.getFileName() + ": " + old);
            }
        }
        assertEquals(stale.toString(), 0, stale.size());
    }
}
