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
        // VoiceCommand.isYes/isNo now understand these words themselves, so no extra plain word is needed.
        assertNull(AnswerYesNo.plainWord("bhej do"));
        assertNull(AnswerYesNo.plainWord("vaddu"));
        assertNull(AnswerYesNo.plainWord("haan"));
        assertNull(AnswerYesNo.plainWord("open youtube"));
        assertTrue(VoiceCommand.isYes("kar do"));
        assertTrue(VoiceCommand.isYes("cheyyi"));
        assertTrue(VoiceCommand.isNo("mat karo"));
    }

    @Test public void plainAnswerFirstOnlyRightAfterAQuestion() {
        assertEquals(java.util.Arrays.asList("bhej do"), ListenTurns.withPlainAnswer("bhej do", true));
        assertEquals(java.util.Arrays.asList("vaddu"), ListenTurns.withPlainAnswer("vaddu", false));
        assertEquals(java.util.Arrays.asList("open youtube"), ListenTurns.withPlainAnswer("open youtube", true));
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
        assertTrue(ears.contains("heardSoonAfterReply(SystemClock.elapsedRealtime(), s.speech.endedAt, words) && (ListenRecovery.echoOfReply(words, s.lastSpoken) || echoOfQuestion(words, s.lastSpoken))"));
        assertTrue(speech.contains("endedAt = SystemClock.elapsedRealtime();"));
        assertTrue(src("SpeechBridge.java").contains("tts.setSpeechRate(WakeWordService.prefs(activity).getFloat(WakeWordService.KEY_RATE, 1.0f))"));
        // An unclear answer to "15 or 50?" or "For how long?" is asked once more, never guessed.
        assertTrue(conv.contains("if (pick == null && !again && heard && !stop) { askNumber(text, guesses, pair, true); return; }"));
        assertTrue(conv.contains("if (whole == null && unclear && !again) { askMissing(text, kind, true); return; }"));
        // The timer question is asked last, so its answer is read as an answer to a yes/no question.
        assertTrue(conv.contains("+ \" timer as well?\", () -> s.listen("));
    }

    @Test public void olderConfirmationsUnderstandHindiAndTeluguToo() {
        for (String y : new String[] {"bhej do", "kar do", "avunu", "sare", "haan ji", "pampu", "yes please"}) assertTrue(y, VoiceCommand.isYes(y));
        for (String n : new String[] {"vaddu", "rehne do", "mat bhejo", "ledu", "no thanks"}) assertTrue(n, VoiceCommand.isNo(n));
        for (String u : new String[] {"ha ha", "haha", "kar", "vaddu", "nahi", "hmm", "call amma"}) assertFalse(u, VoiceCommand.isYes(u));
        assertFalse(VoiceCommand.isNo("bhej do"));
    }

    private static String src(String name) throws Exception {
        java.io.File f = new java.io.File("").getAbsoluteFile();
        while (f != null && !new java.io.File(f, "android/app/src/main").isDirectory()) f = f.getParentFile();
        String root = f == null ? "." : f.getPath();
        return new String(Files.readAllBytes(Paths.get(root, "android/app/src/main/java/com/growthos/jarvis", name)), "UTF-8");
    }
    // Review fixes

    @Test public void laughterAndHalfAWordAreNeverAYes() {
        for (String w : new String[]{"ha ha", "ha ha ha", "haha", "hahaha", "kar", "lol"}) {
            assertEquals(w, AnswerYesNo.Answer.UNCLEAR, AnswerYesNo.read(w));
            assertNull(w, AnswerYesNo.plainWord(w)); // no "yes" is added for a send confirmation to read
            assertEquals(w, java.util.Arrays.asList(w), ListenTurns.withPlainAnswer(w, true));
        }
        assertEquals(AnswerYesNo.Answer.YES, AnswerYesNo.read("haan kar"));
        assertEquals(AnswerYesNo.Answer.YES, AnswerYesNo.read("ha"));
    }

    @Test public void aMessagesOwnWordsOrANewCommandAreNotAYes() {
        for (String w : new String[]{"haan main aa raha hoon", "ok call amma", "send it to ravi", "bhejo mat", "theek hai baad mein", "send it later", "yes no"})
            assertTrue(w, AnswerYesNo.read(w) != AnswerYesNo.Answer.YES);
    }

    @Test public void messageHerTooMeansTheLatestPerson() {
        // Messaged Ravi, then a WhatsApp call to Amma (which notes no one): "message her too" is Amma.
        assertEquals("amma", SayAgainOrSlower.person(new VoiceCommand(VoiceCommand.Type.WHATSAPP_CALL, "amma"), "Ravi"));
        assertEquals("amma", SayAgainOrSlower.person(new VoiceCommand(VoiceCommand.Type.CALL, "amma"), "Ravi"));
        // Called Amma, then read Ravi's messages: Ravi.
        assertEquals("Ravi", SayAgainOrSlower.person(new VoiceCommand(VoiceCommand.Type.READ_NOTIFICATIONS, "ravi"), "Ravi"));
        assertEquals("Ravi", SayAgainOrSlower.person(new VoiceCommand(VoiceCommand.Type.CALL, "her"), "Ravi"));
        assertEquals("Ravi", SayAgainOrSlower.person(null, "Ravi"));
        assertNull(SayAgainOrSlower.person(new VoiceCommand(VoiceCommand.Type.CALL, "98765 43210"), null));
        assertNull(SayAgainOrSlower.person(null, null));
    }

    @Test public void aLongEchoOfALongReplyIsStillHeardBack() {
        String echo = "Opening YouTube and playing the latest songs by Arijit Singh for you Boss";
        // The words arrive only after they were said: 4 s after the reply ended is still the echo of a long reply.
        assertTrue(ListenTurns.heardSoonAfterReply(13_000, 9_000, echo));
        assertFalse(ListenTurns.heardSoonAfterReply(13_000, 9_000, "timer for 5 minutes")); // the owner saying it again
        assertFalse(ListenTurns.heardSoonAfterReply(60_000, 9_000, echo));
        assertFalse(ListenTurns.heardSoonAfterReply(10_000, 0, echo));
    }
    @Test public void jarvisHearingItsOwnSendQuestionIsNotAYes() {
        String q = "Message to Amma: hi. Send it, Boss?";
        assertTrue(VoiceCommand.isYes("send it boss")); // why it matters: the old confirmation reads this as a yes
        assertTrue(ListenTurns.echoOfQuestion("Send it, Boss", q));
        assertTrue(ListenTurns.echoOfQuestion("hi send it boss", q));
        assertFalse(ListenTurns.echoOfQuestion("send it", q));        // too short to tell: the owner's answer
        assertFalse(ListenTurns.echoOfQuestion("yes send it", q));
        assertFalse(ListenTurns.echoOfQuestion("haan bhej do", q));
        assertFalse(ListenTurns.echoOfQuestion("send it boss", "Message sent, Boss.")); // not a question
    }
}
