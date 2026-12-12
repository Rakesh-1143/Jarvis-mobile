package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;

/** Round 9: the wake word and the listening loop (retries, alternatives, follow-ups, pauses, mishearings). */
public class RoundNineListenTest {
    private static String src(String name) throws Exception {
        java.nio.file.Path p = Paths.get("android/app/src/main/java/com/growthos/jarvis/" + name);
        if (!Files.exists(p)) p = Paths.get("src/main/java/com/growthos/jarvis/" + name);
        if (!Files.exists(p)) p = Paths.get("app/src/main/java/com/growthos/jarvis/" + name);
        return new String(Files.readAllBytes(p), StandardCharsets.UTF_8);
    }

    @Test public void wakeWithTheCommandInOneBreath() {
        assertEquals("call amma", WakePhrase.command("hey jarvis call amma"));
        assertEquals("call amma", WakePhrase.command("hi jarvis call amma"));
        assertEquals("call amma", WakePhrase.command("a jarvis call amma"));
        assertEquals("call amma", WakePhrase.command("hey jervis call amma"));
        assertEquals("call amma", WakePhrase.command("jarvis call amma"));
        assertEquals("", WakePhrase.command("jarvis"));
    }

    @Test public void moreMishearingsOfTheName() {
        assertEquals("open camera", WakePhrase.command("hey jarbis open camera"));
        assertEquals("open camera", WakePhrase.command("hey jarviz open camera"));
        assertEquals("open camera", WakePhrase.command("hey jarvez open camera"));
        assertEquals("open camera", WakePhrase.command("hey jaravis open camera"));
        assertTrue(WakePhrase.soundsLike("jarbis"));
    }

    @Test public void passingRecognizerErrorsAreRetriedWithGrowingWaits() {
        assertEquals(500, ListenRecovery.glitchRetryDelay(ListenRecovery.ERROR_RECOGNIZER_BUSY, 0));
        assertEquals(1000, ListenRecovery.glitchRetryDelay(ListenRecovery.ERROR_CLIENT, 1));
        assertEquals(-1, ListenRecovery.glitchRetryDelay(ListenRecovery.ERROR_AUDIO, 2)); // gives up: no endless loop
        assertEquals(-1, ListenRecovery.glitchRetryDelay(ListenRecovery.ERROR_NETWORK, 0));
        assertEquals(-1, ListenRecovery.glitchRetryDelay(ListenRecovery.ERROR_INSUFFICIENT_PERMISSIONS, 0));
    }

    @Test public void newerNetworkAndLanguageErrorsGetTheRightWords() {
        assertTrue(ListenRecovery.offline(ListenRecovery.ERROR_SERVER_DISCONNECTED));
        assertTrue(ListenRecovery.offline(ListenRecovery.ERROR_TOO_MANY_REQUESTS));
        assertFalse(ListenRecovery.offline(ListenRecovery.ERROR_NO_MATCH));
        assertTrue(PhoneRecognizer.errorWords(ListenRecovery.ERROR_SERVER_DISCONNECTED, true).contains("no internet"));
        assertTrue(PhoneRecognizer.errorWords(ListenRecovery.ERROR_LANGUAGE_UNAVAILABLE, false).contains("language pack"));
        assertEquals("language pack missing", PhoneRecognizer.speechError(ListenRecovery.ERROR_LANGUAGE_NOT_SUPPORTED));
    }

    @Test public void blankAndRepeatedGuessesAreDropped() {
        assertEquals(Arrays.asList("open camera", "open cinema"),
                ListenRecovery.tidyGuesses(Arrays.asList("  ", null, "open camera", "Open Camera", "open cinema ")));
        assertTrue(ListenRecovery.tidyGuesses(null).isEmpty());
    }

    @Test public void aGuessWithTheCommandBeatsAWakeOnlyTopGuess() {
        List<String> r = ListenRecovery.tidyGuesses(Arrays.asList("hey jarvis", "hey jarvis call amma", "hey jarvis call mom"));
        assertEquals("hey jarvis call amma", r.get(0));
        assertEquals(3, r.size());
        // A normal top guess keeps its place.
        assertEquals("call amma", ListenRecovery.tidyGuesses(Arrays.asList("call amma", "hey jarvis call mom")).get(0));
        // Only the wake phrase everywhere: unchanged, so Jarvis asks for the command.
        assertEquals("hey jarvis", ListenRecovery.tidyGuesses(Arrays.asList("hey jarvis", "hey jervis")).get(0));
    }

    @Test public void wordsThatEndAFollowUp() {
        for (String s : new String[]{"never mind", "Nevermind.", "cancel", "forget it", "that's all, thanks", "no thanks jarvis", "", "stop", "leave it"}) {
            assertTrue(s, ListenRecovery.endsFollowUp(s));
        }
        assertFalse(ListenRecovery.endsFollowUp("and tomorrow"));
        assertFalse(ListenRecovery.endsFollowUp("cancel my alarm"));
        assertFalse(ListenRecovery.endsFollowUp("what about delhi"));
    }

    @Test public void aPauseBeforeANameDoesNotEndTheCommand() {
        assertTrue(ListenRecovery.dangling("call"));
        assertTrue(ListenRecovery.dangling("hey jarvis call"));
        assertTrue(ListenRecovery.dangling("send a message to"));
        assertTrue(ListenRecovery.dangling("set an alarm for"));
        assertFalse(ListenRecovery.dangling("call amma"));
        assertFalse(ListenRecovery.dangling("turn on the torch"));
        assertFalse(ListenRecovery.dangling("hey jarvis"));
        assertFalse(ListenRecovery.dangling(""));
        assertFalse(ListenRecovery.dangling("stop"));
    }

    @Test public void lateRecognizerCallbacksAreIgnored() throws Exception {
        String p = src("PhoneRecognizer.java");
        assertTrue(p.contains("if (s.recognizer != mine) { s.remember(\"\", \"late result"));
        assertTrue(p.contains("if (s.recognizer != mine) return; // an old recognizer's error"));
        assertTrue(p.contains("ListenRecovery.tidyGuesses("));
        assertTrue(p.contains("ListenRecovery.glitchRetryDelay(e, attempt)"));
    }

    @Test public void jarvisDoesNotObeyItsOwnReplyHeardBack() {
        assertTrue(ListenRecovery.echoOfReply("please say that again", "Sorry Boss, please say that again."));
        assertTrue(ListenRecovery.echoOfReply("the weather in delhi is", "Boss, the weather in Delhi is 31 degrees and sunny."));
        // The owner repeating words of a question is an answer, not an echo.
        assertFalse(ListenRecovery.echoOfReply("set an alarm for 6", "Shall I set an alarm for 6?"));
        // Short answers and new words are never taken for an echo.
        assertFalse(ListenRecovery.echoOfReply("yes", "Done, Boss."));
        assertFalse(ListenRecovery.echoOfReply("call amma now", "Sorry Boss, please say that again."));
        assertFalse(ListenRecovery.echoOfReply("please say that", null));
    }

    @Test public void followUpAndFastEarsUseTheHelpers() throws Exception {
        assertTrue(src("WakeWordService.java").contains("ListenRecovery.endsFollowUp(t)"));
        assertTrue(src("FastEars.java").contains("ListenRecovery.dangling(text)"));
        assertTrue(src("ListenTurns.java").contains("ListenRecovery.echoOfReply(words, s.lastSpoken)"));
    }

    // Review fix: "turn the torch on" is a whole command; no extra wait before it runs.
    @Test public void switchedOnIsNotDangling() {
        assertFalse(ListenRecovery.dangling("turn the torch on"));
        assertFalse(ListenRecovery.dangling("hey jarvis wifi on"));
        assertFalse(ListenRecovery.dangling("turn it on"));
        assertTrue(ListenRecovery.dangling("play believer on"));
        assertTrue(ListenRecovery.dangling("set an alarm on"));
        assertTrue(ListenRecovery.dangling("hey jarvis call"));
    }
}
