package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.nio.file.Files;
import java.nio.file.Paths;
import org.junit.Test;

public class RoundTenConversationTest {
    @Test public void yesInEnglishHindiAndTelugu() {
        for (String w : new String[]{"haan", "haan ji", "ha", "kar do", "bhej do", "theek hai", "avunu", "sare", "cheyyi", "pampu",
                "yes please", "go ahead", "yep", "sure", "Haan, bhej do.", "ok cheyyi", "हाँ", "ठीक है", "అవును", "సరే", "yes send it", "jarvis kar do"})
            assertEquals(w, AnswerYesNo.Answer.YES, AnswerYesNo.read(w));
    }

    @Test public void noInEnglishHindiAndTelugu() {
        for (String w : new String[]{"nahi", "mat karo", "rehne do", "vaddu", "ledu", "no thanks", "nope", "cancel", "no, set it for 7",
                "nahi yaar", "వద్దు", "नहीं", "wait"})
            assertEquals(w, AnswerYesNo.Answer.NO, AnswerYesNo.read(w));
    }

    @Test public void unclearAnswersAreNotGuessed() {
        for (String w : new String[]{"", null, "hmm", "what", "maybe", "the blue one", "haan nahi"})
            assertEquals(String.valueOf(w), AnswerYesNo.Answer.UNCLEAR, AnswerYesNo.read(w));
    }

    @Test public void olderConfirmationsGetAPlainYesOrNo() {
        assertEquals("yes", AnswerYesNo.plainWord("bhej do"));
        assertEquals("yes", AnswerYesNo.plainWord("cheyyi"));
        assertEquals("no", AnswerYesNo.plainWord("vaddu"));
        assertEquals("no", AnswerYesNo.plainWord("rehne do"));
        assertNull(AnswerYesNo.plainWord("haan"));   // already understood
        assertNull(AnswerYesNo.plainWord("nahi"));   // already understood
        assertNull(AnswerYesNo.plainWord("open youtube"));
        assertTrue(VoiceCommand.isYes(AnswerYesNo.plainWord("kar do")));
        assertTrue(VoiceCommand.isNo(AnswerYesNo.plainWord("mat karo")));
    }

    @Test public void plainAnswerFirstOnlyRightAfterAQuestion() {
        assertEquals(java.util.Arrays.asList("yes", "bhej do"), ListenTurns.withPlainAnswer("bhej do", true));
        assertEquals(java.util.Arrays.asList("bhej do", "yes"), ListenTurns.withPlainAnswer("bhej do", false));
        assertEquals(java.util.Arrays.asList("no", "vaddu"), ListenTurns.withPlainAnswer("vaddu", true));
        assertEquals(java.util.Arrays.asList("open youtube"), ListenTurns.withPlainAnswer("open youtube", true));
        assertEquals(java.util.Arrays.asList("haan"), ListenTurns.withPlainAnswer("haan", true));
    }

    @Test public void knowsWhichRepliesAreYesNoQuestions() {
        assertTrue(AnswerYesNo.yesNoQuestion("Message to Amma: hi. Send it, Boss?"));
        assertTrue(AnswerYesNo.yesNoQuestion("That is Settings. Shall I tap it, Boss?"));
        assertTrue(AnswerYesNo.yesNoQuestion("Boss, Android doesn't let me stop the timer that's running; stop the old one in the Clock app. Should I start a new 10 minute timer as well?"));
        assertFalse(AnswerYesNo.yesNoQuestion("Did you say 15 or 50?"));
        assertFalse(AnswerYesNo.yesNoQuestion("What should I say to Amma?"));
        assertFalse(AnswerYesNo.yesNoQuestion("For how long?"));
        assertFalse(AnswerYesNo.yesNoQuestion("Timer for 5 minutes is set."));
        assertFalse(AnswerYesNo.yesNoQuestion("Sorry Boss, was that a yes or a no?"));
        assertFalse(AnswerYesNo.yesNoQuestion(null));
    }

    @Test public void repeatInThreeLanguages() {
        for (String w : new String[]{"repeat that", "say that again", "kya bola", "phir se bolo", "malli cheppu", "kya kaha", "inkosari cheppu",
                "sorry what did you say", "dobara bolo please", "jarvis kya bola"}) {
            VoiceCommand c = SayAgainOrSlower.command(w, null);
            assertTrue(w, c != null && c.type == VoiceCommand.Type.REPEAT);
        }
    }

    @Test public void speedInThreeLanguages() {
        String[][] cases = {{"dheere bolo", "slower"}, {"thoda dheere bolo", "slower"}, {"speak slowly", "slower"}, {"slow down", "slower"},
                {"talk a bit slower please", "slower"}, {"nemmadiga cheppu", "slower"}, {"jaldi bolo", "faster"}, {"speak faster", "faster"},
                {"twaraga cheppu", "faster"}, {"speak normally", "normal"}};
        for (String[] k : cases) {
            VoiceCommand c = SayAgainOrSlower.command(k[0], null);
            assertTrue(k[0], c != null && c.type == VoiceCommand.Type.SPEECH_SPEED);
            assertEquals(k[0], k[1], c.target);
        }
    }

    @Test public void messageHerTooMeansWhoeverWasJustCalled() {
        for (String w : new String[]{"message her too", "usko bhi message karo", "text him as well", "and message her too", "isko bhi whatsapp karo",
                "aameki kuda message pampu"}) {
            VoiceCommand c = SayAgainOrSlower.command(w, "Amma");
            assertTrue(w, c != null && c.type == VoiceCommand.Type.SEND_MESSAGE);
            assertEquals("Amma", c.target);
            assertEquals("", c.message); // asks what to say; never sends "too"
        }
        VoiceCommand call = SayAgainOrSlower.command("usko bhi call karo", "Ravi");
        assertTrue(call != null && call.type == VoiceCommand.Type.CALL && "Ravi".equals(call.target));
        assertNull(SayAgainOrSlower.command("message her too", null));
        assertNull(SayAgainOrSlower.command("open youtube", "Amma"));
        assertNull(SayAgainOrSlower.command("message amma", "Ravi"));
        assertTrue(SayAgainOrSlower.isFollowUpToPerson("message her too"));
        assertFalse(SayAgainOrSlower.isFollowUpToPerson("tell her I'm coming"));
    }

    @Test public void makeItTenAfterATimerKeepsTheUnit() {
        VoiceCommand fiveMin = new VoiceCommand(VoiceCommand.Type.TIMER, "300");
        assertEquals("make it 10 minutes", SayAgainOrSlower.withTimerUnit("make it 10", "300"));
        assertEquals(600, FollowUps.newTimer(fiveMin, SayAgainOrSlower.withTimerUnit("make it 10", "300")));
        assertEquals("make it 2 hours", SayAgainOrSlower.withTimerUnit("make it 2", "3600"));
        assertEquals("make it 45 seconds", SayAgainOrSlower.withTimerUnit("make it 45", "30"));
        assertNull(SayAgainOrSlower.withTimerUnit("make it 10 minutes", "300")); // already has a unit
        assertNull(SayAgainOrSlower.withTimerUnit("open youtube", "300"));
        assertNull(SayAgainOrSlower.withTimerUnit("make it 10", "abc"));
        assertEquals(600, FollowUps.newTimer(fiveMin, "make it 10 minutes")); // already worked
    }

    @Test public void echoOnlyRightAfterTheReply() {
        assertTrue(ListenTurns.heardSoonAfterReply(10_000, 9_000));
        assertFalse(ListenTurns.heardSoonAfterReply(13_000, 9_000)); // the owner saying "timer for 5 minutes" again
        assertFalse(ListenTurns.heardSoonAfterReply(10_000, 0));     // nothing said yet
    }

    @Test public void wiredIntoTheConversation() throws Exception {
        String conv = src("Conversation.java"), ears = src("ListenTurns.java"), speech = src("Speech.java");
        assertTrue(conv.contains("SayAgainOrSlower.command(text, recentPerson())"));
        assertTrue(conv.contains("AnswerYesNo.read(g) == AnswerYesNo.Answer.YES"));
        assertTrue(ears.contains("h.accept(withPlainAnswer(words, answersQuestion));"));
        assertTrue(ears.contains("heardSoonAfterReply(SystemClock.elapsedRealtime(), s.speech.endedAt) && ListenRecovery.echoOfReply"));
        assertTrue(speech.contains("endedAt = SystemClock.elapsedRealtime();"));
        assertTrue(src("SpeechBridge.java").contains("tts.setSpeechRate(WakeWordService.prefs(activity).getFloat(WakeWordService.KEY_RATE, 1.0f))"));
        // An unclear answer to "15 or 50?" or "For how long?" is asked once more, never guessed.
        assertTrue(conv.contains("if (pick == null && !again && heard && !stop) { askNumber(text, guesses, pair, true); return; }"));
        assertTrue(conv.contains("if (whole == null && unclear && !again) { askMissing(text, kind, true); return; }"));
        // The timer question is asked last, so its answer is read as an answer to a yes/no question.
        assertTrue(conv.contains("+ \" timer as well?\", () -> s.listen("));
    }

    private static String src(String name) throws Exception {
        java.io.File f = new java.io.File("").getAbsoluteFile();
        while (f != null && !new java.io.File(f, "android/app/src/main").isDirectory()) f = f.getParentFile();
        String root = f == null ? "." : f.getPath();
        return new String(Files.readAllBytes(Paths.get(root, "android/app/src/main/java/com/growthos/jarvis", name)), "UTF-8");
    }
}
