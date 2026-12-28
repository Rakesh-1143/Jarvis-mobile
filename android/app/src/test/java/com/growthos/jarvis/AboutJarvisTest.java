package com.growthos.jarvis;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import org.junit.Test;

/** Questions about Jarvis itself: answered on the phone, with commands that really work. */
public class AboutJarvisTest {
    @Test public void answersQuestionsAboutItself() {
        StringBuilder wrong = new StringBuilder();
        for (String l : KnowledgeLists.read("about-jarvis.txt")) {
            int eq = l.lastIndexOf(" = ");
            String q = l.substring(0, eq), a = AboutJarvis.answer(q);
            if (a == null || !a.contains(l.substring(eq + 3))) wrong.append("\n  ").append(q).append(" -> ").append(a);
            else if (!VoiceCommand.parse(q).target.equals(AboutJarvis.JOB)) wrong.append("\n  ").append(q).append(" is heard as ").append(VoiceCommand.parse(q).type);
        }
        assertEquals("wrong:" + wrong, 0, wrong.length());
    }

    /** Commands and questions about the world are never taken for one about Jarvis. */
    @Test public void otherWordsAreLeftAlone() {
        StringBuilder wrong = new StringBuilder();
        for (String list : new String[]{"not-questions.txt", "facts-asked.txt", "talk-goes-on.txt", "talk-new-job.txt"}) for (String l : KnowledgeLists.read(list)) {
            int eq = l.lastIndexOf(" = ");
            String q = eq < 0 ? l : l.substring(l.startsWith("~") ? 1 : 0, eq);
            if (AboutJarvis.parse(q) != null) wrong.append("\n  ").append(list).append(": ").append(q);
        }
        assertEquals("taken:" + wrong, 0, wrong.length());
    }

    /** Older rules keep their questions: what I can do, what is new, the setup check, the AI in use, "can you hear me". */
    @Test public void whatOthersAnswerStaysTheirs() {
        for (String t : new String[]{"what can you do", "what's new", "is everything set up", "what do you remember about me", "what model are you using", "can you hear me", "can you hear me now", "why are you not listening", "how do i use this app"}) {
            assertNull(t, AboutJarvis.parse(t));
            assertTrue(t, VoiceCommand.parse(t).type != VoiceCommand.Type.UNKNOWN);
        }
    }

    @Test public void smallTalkIsKnownButLeftToAnAi() {
        for (String t : new String[]{"how old are you", "are you a robot", "are you better than siri", "do you sleep", "are you married", "tum kaise ho", "where do you live", "what do you think about me"}) {
            assertNotNull(t, AboutJarvis.talk(t));
            assertNull(t, AboutJarvis.parse(t));
        }
        assertNull(AboutJarvis.talk("how old is virat kohli"));
    }

    /** The answers name these commands ("Say: open Jarvis setup"): each must do what is promised. */
    @Test public void theCommandsItNamesWork() {
        String[][] named = {{"open Jarvis setup AI key", "READINESS"}, {"open Jarvis setup", "READINESS"}, {"is everything set up", "READINESS"}, {"switch to Gemini", "INFO"}, {"change your voice", "CHANGE_VOICE"},
                {"speak slower", "SPEECH_SPEED"}, {"speak faster", "SPEECH_SPEED"}, {"answer in Telugu", "INFO"}, {"answer in Hindi", "INFO"}, {"stop Jarvis", "END_SESSION"}, {"turn off Hey Jarvis", "STOP_LISTENING"},
                {"read the screen", "READ_SCREEN"}, {"what am I looking at", "SCREEN_LOOK"}, {"what do you remember about me", "READ_MEMORY"}, {"remember that my bike number is 4321", "REMEMBER"}, {"what is my bike number", "RECALL"},
                {"what can you do", "HELP"}, {"call Amma", "CALL"}, {"set an alarm for 6 AM", "ALARM"}};
        for (String[] n : named) assertEquals(n[0], n[1], VoiceCommand.parse(n[0]).type.name());
        assertEquals(Boolean.TRUE, LiveMode.command("start live mode"));
        assertEquals(Boolean.FALSE, LiveMode.command("stop live mode"));
        assertArrayEquals(new String[]{"te", "ta"}, codes(InterpretWords.start("translate live between Telugu and Tamil", "te", "hi")));
        assertNotNull(InterpretWords.start("translate live between Telugu and Hindi", "te", "hi"));
        assertTrue(InterpretWords.stop("stop translating"));
        assertTrue(TypingWords.starts("start typing"));
        assertTrue(TypingWords.stops("stop typing"));
        assertEquals(Boolean.TRUE, Eyes.command("open your eyes", false, true));
        assertEquals(Boolean.FALSE, Eyes.command("close your eyes", true, true));
        assertNotNull(Lessons.talk("let me teach you something"));
        assertNotNull(Lessons.talk("remember, when I say lights, turn on the torch"));
        assertNotNull(Lessons.talk("that was wrong, do it like this, open the camera"));
    }

    private static String[] codes(String[] pair) { return pair == null ? null : Arrays.stream(pair).map(p -> p.length() > 2 ? p.substring(0, 2) : p).toArray(String[]::new); }

    @Test public void thePhoneFillsInTheAiAndTheVersion() {
        String with = AboutJarvis.fill(AboutJarvis.answer("which ai do you use"), "Groq", false, "0.7.1");
        assertTrue(with, with.endsWith("I ask an AI: right now that is Groq."));
        String without = AboutJarvis.fill(AboutJarvis.answer("which ai do you use"), "", false, "0.7.1");
        assertTrue(without, without.contains("you haven't saved a key for one yet"));
        assertTrue(AboutJarvis.fill(AboutJarvis.answer("what is live mode"), "Groq", false, "").endsWith("It needs a free Gemini key: add it in Jarvis setup, under AI service and key."));
        assertTrue(AboutJarvis.fill(AboutJarvis.answer("what is live mode"), "Gemini", true, "").endsWith("stop live mode."));
        assertTrue(AboutJarvis.fill(AboutJarvis.answer("which version are you"), "", false, "0.7.123401").startsWith("This is version 0.7.123401, Boss."));
        for (String l : KnowledgeLists.read("about-jarvis.txt")) {
            String a = AboutJarvis.fill(AboutJarvis.answer(l.substring(0, l.lastIndexOf(" = "))), "Groq", false, "1");
            assertTrue("can't be spoken: " + a, !a.matches(".*[{}*_<>|\\[\\]#].*") && a.length() < 460);
        }
    }
}
