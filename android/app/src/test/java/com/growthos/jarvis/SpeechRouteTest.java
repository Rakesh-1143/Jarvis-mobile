package com.growthos.jarvis;

import static org.junit.Assert.*;
import com.growthos.jarvis.SpeechRoute.For;
import com.growthos.jarvis.SpeechRoute.Online;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import org.junit.Test;

/** Which of the phone's two speech engines hears the next command, after what each of them did before. */
public class SpeechRouteTest {
    private static final boolean PHONE = true, ONLINE = false, WORDS = true, NOTHING = false;

    /** One command after another. The time only matters while the online engine rests. */
    private final Online online = new Online();
    private long now = 1_000_000;

    private boolean onPhone(For next) { return online.rests(next, now); }

    /** A listen with the engine that is picked for it; true when it was the one on the phone. */
    private boolean listen(For what, boolean onlineHears, boolean phoneHears) {
        boolean phone = onPhone(what);
        now += 4000;
        online.result(phone, phone ? phoneHears : onlineHears, what, now);
        return phone;
    }

    @Test public void theOnlineEngineIsAskedFirst() { for (For w : For.values()) assertFalse(w.name(), onPhone(w)); }

    /** ali's moto g31, 26 December 2026: after one empty online listen every later command went to the engine on the phone. */
    @Test public void afterAMissTheNextCommandIsOnlineAgain() {
        for (int misses = 1; misses <= 2; misses++) {
            for (int i = 0; i < 2; i++) online.result(ONLINE, WORDS, For.COMMAND, now);
            for (int i = 0; i < misses; i++) online.result(ONLINE, NOTHING, For.COMMAND, now);
            assertTrue("only the same command, said again, is heard by the one on the phone", onPhone(For.AGAIN));
            online.result(PHONE, WORDS, For.AGAIN, now);
            for (For w : For.values()) assertFalse(misses + " missed, then " + w, onPhone(w));
        }
    }

    @Test public void theSameCommandSaidAgainIsHeardOnThePhoneOnce() {
        assertFalse(listen(For.COMMAND, NOTHING, NOTHING));
        assertTrue(listen(For.AGAIN, NOTHING, NOTHING));
        assertFalse("the third try", listen(For.AGAIN, WORDS, NOTHING));
        assertFalse(listen(For.COMMAND, WORDS, NOTHING));
    }

    /** A television or people talking come back empty; that says nothing about the engine. */
    @Test public void openListensWithoutHeyJarvisDoNotCount() {
        for (int i = 0; i < 20; i++) assertFalse(listen(For.FOLLOW_UP, NOTHING, NOTHING));
        assertFalse(onPhone(For.COMMAND));
        for (int i = 0; i < 20; i++) online.result(ONLINE, NOTHING, For.PAGE, now);
        assertFalse(onPhone(For.COMMAND));
        assertTrue("the microphone on the page, tapped again", onPhone(For.PAGE));
    }

    /** An online engine that hears nothing for a while: the one on the phone for a few minutes, then a new chance. */
    @Test public void severalMissesInARowMakeWayForAFewMinutes() {
        for (int i = 0; i < Online.MISSES; i++) { assertFalse("miss " + i, onPhone(For.COMMAND)); online.result(ONLINE, NOTHING, For.COMMAND, now); }
        long from = now;
        while (onPhone(For.COMMAND)) { online.result(PHONE, WORDS, For.COMMAND, now); now += 10_000; }
        assertTrue("for " + (now - from) / 1000 + " s", now - from >= 60_000 && now - from <= 5 * 60_000);
        assertFalse(listen(For.COMMAND, WORDS, NOTHING));
        assertFalse("one more miss is not several", listen(For.COMMAND, NOTHING, NOTHING));
        assertFalse(onPhone(For.COMMAND));
    }

    /** Some weeks earlier on the same phone the online engine came back empty and the one on the phone had the words. */
    @Test public void aDeafOnlineEngineCostsAFewCommandsOnly() {
        int lost = 0;
        for (int i = 0; i < 40; i++) if (!listen(For.COMMAND, NOTHING, WORDS)) { lost++; assertTrue("said again, it is heard", listen(For.AGAIN, NOTHING, WORDS)); }
        assertTrue("said twice: " + lost + " of 40", lost <= Online.MISSES + 1);
    }

    @Test public void whenNeitherHearsBothAreTried() {
        int phone = 0;
        for (int i = 0; i < 40; i++) if (listen(For.COMMAND, NOTHING, NOTHING)) phone++;
        assertTrue("on the phone " + phone + " of 40", phone >= 15 && phone <= 22);
    }

    /** What the last build saved about the engines is not read any more, and nothing new is saved. */
    @Test public void nothingIsRememberedAfterARestart() throws Exception {
        String r = new String(Files.readAllBytes(Paths.get("src/main/java/com/growthos/jarvis/SpeechRoute.java")), StandardCharsets.UTF_8);
        assertFalse(r.contains("speech_engines"));
        assertEquals(1, r.split("putString\\(", -1).length - 1);
    }

    @Test public void whatWasHeardLatelyInOneLine() {
        assertNull(SpeechRoute.summary(""));
        assertNull("a quiet room says nothing about an engine", SpeechRoute.summary("09:30:01 online: nothing (error 6) in 5.0 s, com.google.android.tts"));
        assertEquals("online 2 of 3 heard, on the phone 0 of 1 heard", SpeechRoute.summary("09:30:01 online: 4 words in 2.1 s, com.google.android.tts\n"
                + "09:29:40 on the phone: nothing (error 7, heard a voice) in 8.0 s, com.google.android.tts\n09:29:01 online: 1 word (87% sure) in 1.4 s, com.google.android.tts\n"
                + "09:28:40 online: nothing (empty result, heard a voice) in 3.2 s, com.google.android.tts\n09:28:20 online: nothing (error 6) in 5.0 s, com.google.android.tts"));
        assertEquals("online 1 of 1 heard", SpeechRoute.summary("09:30:01 online: 4 words in 2.1 s, default"));
        assertEquals("live 2 heard", SpeechRoute.summary("09:31:01 live: 4 words, heard live: connected in 0.4 s, done 0.8 s after the last sound\n09:30:40 live: 1 word, heard live: connected in 0.4 s, done 0.8 s after the last sound"));
        assertEquals("live 1 heard, online 1 of 1 heard", SpeechRoute.summary("09:31:01 live: 4 words, heard live\n09:30:01 online: 4 words in 2.1 s, default"));
    }

    /** Google's engine reads the silence times as whole numbers and took a long for 0. */
    @Test public void theSilenceTimesAreWholeNumbers() throws Exception {
        String p = new String(Files.readAllBytes(Paths.get("src/main/java/com/growthos/jarvis/PhoneRecognizer.java")), StandardCharsets.UTF_8);
        assertTrue(p.contains("COMPLETE_SILENCE_LENGTH_MILLIS, END_SILENCE_MS)"));
        assertFalse(p.contains("(long) END_SILENCE_MS"));
        assertTrue("the spoken password never goes online", p.contains("SpeechRoute.start(s, i, delegate, s.secretListen ? SpeechRoute.For.SECRET :"));
    }
}
