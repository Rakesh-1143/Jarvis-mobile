package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import org.junit.Test;

/** Round 11: after "Send it, Boss?" a clear short yes/no ends the listen after a short pause, not the full silence. */
public class RoundElevenShortAnswerTest {
    private static String src(String name) throws Exception {
        Path p = Paths.get("android/app/src/main/java/com/growthos/jarvis", name);
        if (!Files.exists(p)) p = Paths.get("src/main/java/com/growthos/jarvis", name);
        return new String(Files.readAllBytes(p), StandardCharsets.UTF_8);
    }

    @Test public void clearShortAnswersInThreeLanguagesAreComplete() {
        for (String a : new String[]{"yes", "Yes.", "yeah", "ok", "send it", "yes send it", "haan", "haan bhej do", "bhej do",
                "theek hai", "avunu", "sare", "cheyyi", "no", "nahi", "vaddu", "rehne do", "cancel", "हाँ", "వద్దు"}) {
            assertTrue(a, ShortAnswer.complete(a));
        }
    }

    @Test public void correctionsAndLongerAnswersKeepTheNormalWait() {
        for (String a : new String[]{"", null, "no wait", "wait", "ruko", "aagu", "no call ravi", "no call", "yes but",
                "no message amma instead", "yes send it to ravi please now", "hmm", "ha ha", "kar", "call ravi",
                "open youtube", "yesterday"}) {
            assertFalse(String.valueOf(a), ShortAnswer.complete(a));
        }
    }

    @Test public void endsOnlyWhenExpectedAndAfterAShortPause() {
        assertFalse("no question asked", ShortAnswer.endEarly(false, "yes", 100));
        assertFalse("words still changing", ShortAnswer.endEarly(true, "yes", ShortAnswer.YES_STABLE_CHUNKS - 1));
        assertTrue(ShortAnswer.endEarly(true, "yes", ShortAnswer.YES_STABLE_CHUNKS));
        // A no waits a little longer, so "no ... call Ravi" is still heard whole.
        assertFalse(ShortAnswer.endEarly(true, "no", ShortAnswer.YES_STABLE_CHUNKS));
        assertTrue(ShortAnswer.endEarly(true, "no", ShortAnswer.NO_STABLE_CHUNKS));
        assertFalse(ShortAnswer.endEarly(true, "no wait", 100));
    }

    @Test public void earlyEndIsShorterThanTheNormalSilence() {
        // Fast listening ends normally after 0.8 s of pause; the phone recognizer after 1.0 to 1.5 s.
        assertTrue(ShortAnswer.YES_STABLE_CHUNKS * 80 < 800);
        assertTrue(ShortAnswer.NO_STABLE_CHUNKS * 80 < 800);
        assertTrue(ShortAnswer.PARTIAL_STABLE_MS < PhoneRecognizer.MAYBE_END_SILENCE_MS);
        assertEquals(-1, ShortAnswer.stableChunksNeeded("open camera"));
    }

    @Test public void flagIsPassedIntoBothListenPaths() throws Exception {
        String turns = src("ListenTurns.java"), service = src("WakeWordService.java"), phone = src("PhoneRecognizer.java"), ears = src("FastEars.java");
        assertTrue(turns.contains("volatile boolean shortAnswer"));
        assertTrue(turns.contains("shortAnswer = answersQuestion;"));
        assertTrue(service.contains("asr.feed(chunk, ears.shortAnswer)"));
        assertTrue(ears.contains("ShortAnswer.endEarly(shortAnswer, text, stableChunks)"));
        assertTrue(phone.contains("final boolean shortAnswer = s.ears.shortAnswer;"));
        assertTrue(phone.contains("mine.stopListening()"));
        // Other users of a fast listening session (interrupt listening) keep the normal end.
        assertTrue(src("InterruptEars.java").contains("session.feed(chunk)"));
        assertTrue("the service did not grow", service.split("\n", -1).length - 1 <= 960);
    }

    @Test public void hindiFullStopReadTheSameInBothChecks() {
        assertEquals("nahi", ShortAnswer.clean("Nahi\u0964"));
        assertEquals(ShortAnswer.stableChunksNeeded("nahi"), ShortAnswer.stableChunksNeeded("nahi\u0964"));
        assertEquals(ShortAnswer.NO_STABLE_CHUNKS, ShortAnswer.stableChunksNeeded("No."));
    }
}
