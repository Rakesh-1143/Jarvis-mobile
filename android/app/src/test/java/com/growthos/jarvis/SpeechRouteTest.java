package com.growthos.jarvis;

import static org.junit.Assert.*;
import com.growthos.jarvis.SpeechRoute.Score;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import org.junit.Test;

/** Which of the phone's two speech engines hears the next command, after what each of them did before. */
public class SpeechRouteTest {
    private static final boolean PHONE = true, ONLINE = false, WORDS = true, NOTHING = false;

    @Test public void theOnlineEngineIsAskedFirst() { assertFalse(new Score().phoneNext()); }

    @Test public void anEmptyResultMakesWayForTheOtherEngine() {
        Score s = new Score();
        s.result(ONLINE, NOTHING);
        assertTrue(s.phoneNext());
        s.result(PHONE, NOTHING);
        assertFalse(s.phoneNext());
        s.result(ONLINE, NOTHING);
        assertTrue(s.phoneNext());
    }

    /** The moto g31 of December 2026: nothing in nine listens on the phone, while Google's own search heard the same voice. */
    @Test public void anEngineThatNeverHearsIsLeftAlone() {
        Score s = new Score();
        int phone = 0, lost = 0;
        for (int i = 0; i < 40; i++) {
            boolean onPhone = s.phoneNext(), heard = !onPhone && i % 5 != 0; // the online one misses every fifth sentence
            if (onPhone) phone++;
            if (!heard) lost++;
            s.result(onPhone, heard);
        }
        assertEquals("tried once, when nothing was known about it yet", 1, phone);
        assertTrue("sentences lost: " + lost, lost <= 9);
    }

    /** The same phone some weeks earlier: the online engine came back empty, the one on the phone had the words. */
    @Test public void theEngineThatHearsIsKept() {
        Score s = new Score();
        int online = 0;
        for (int i = 0; i < 40; i++) {
            boolean onPhone = s.phoneNext();
            if (!onPhone) online++;
            s.result(onPhone, onPhone && i % 7 != 6);
        }
        assertEquals(1, online);
        assertTrue(Score.read(s.keep()).phoneNext());
    }

    @Test public void whenNeitherHearsTheyTakeTurns() {
        Score s = new Score();
        int phone = 0;
        for (int i = 0; i < 40; i++) { boolean onPhone = s.phoneNext(); if (onPhone) phone++; s.result(onPhone, NOTHING); }
        assertTrue("on the phone " + phone + " of 40", phone >= 18 && phone <= 22);
        s.result(PHONE, WORDS);
        assertTrue(s.phoneNext());
    }

    /** After an update of Google's app the engine that was bad may be the good one. */
    @Test public void anEngineThatGetsBetterIsFoundAgain() {
        Score s = new Score();
        for (int i = 0; i < 20; i++) s.result(ONLINE, WORDS);
        for (int i = 0; i < 20; i++) s.result(PHONE, NOTHING);
        int lost = 0;
        while (!s.phoneNext()) { s.result(ONLINE, NOTHING); lost++; }
        assertTrue("sentences lost: " + lost, lost <= 10);
    }

    @Test public void whatWasLearnedIsKept() {
        Score s = new Score();
        s.result(ONLINE, NOTHING);
        assertTrue(Score.read(s.keep()).phoneNext());
        assertFalse(Score.read("").phoneNext());
        assertFalse(Score.read(null).phoneNext());
        assertFalse(Score.read("x y z").phoneNext());
    }

    @Test public void whatWasHeardLatelyInOneLine() {
        assertNull(SpeechRoute.summary(""));
        assertNull("a quiet room says nothing about an engine", SpeechRoute.summary("09:30:01 online: nothing (error 6) in 5.0 s, com.google.android.tts"));
        assertEquals("online 2 of 3 heard, on the phone 0 of 1 heard", SpeechRoute.summary("09:30:01 online: 4 words in 2.1 s, com.google.android.tts\n"
                + "09:29:40 on the phone: nothing (error 7, heard a voice) in 8.0 s, com.google.android.tts\n09:29:01 online: 1 word in 1.4 s, com.google.android.tts\n"
                + "09:28:40 online: nothing (empty result, heard a voice) in 3.2 s, com.google.android.tts\n09:28:20 online: nothing (error 6) in 5.0 s, com.google.android.tts"));
        assertEquals("online 1 of 1 heard", SpeechRoute.summary("09:30:01 online: 4 words in 2.1 s, default"));
    }

    /** Google's engine reads the silence times as whole numbers and took a long for 0. */
    @Test public void theSilenceTimesAreWholeNumbers() throws Exception {
        String p = new String(Files.readAllBytes(Paths.get("src/main/java/com/growthos/jarvis/PhoneRecognizer.java")), StandardCharsets.UTF_8);
        assertTrue(p.contains("COMPLETE_SILENCE_LENGTH_MILLIS, END_SILENCE_MS)"));
        assertFalse(p.contains("(long) END_SILENCE_MS"));
        assertTrue("the spoken password never goes online", p.contains("SpeechRoute.start(s, i, delegate, s.secretListen)"));
    }
}
