package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import org.junit.Test;

/** Round 12: "Hey Jarvis" is recognised in more of the ways speech engines write it, without waking on ordinary talk. */
public class RoundTwelveWakeTest {

    @Test public void wakeWordAndCommandInOneBreath() {
        assertEquals("call amma", WakePhrase.command("hey jarvis call amma"));
        assertEquals("call amma", WakePhrase.command("Hey Jarvis call amma"));
        assertEquals("call amma", WakePhrase.command("ok jarvis call amma"));
        assertEquals("call amma", WakePhrase.command("hi jarvis call amma"));
        assertEquals("call amma", WakePhrase.command("hello jarvis call amma"));
        assertEquals("call amma", WakePhrase.command("hey jarvi call amma"));
        assertEquals("call amma", WakePhrase.command("hey jarviz call amma"));
        assertEquals("call amma", WakePhrase.command("a jarvis call amma"));
        assertEquals("call amma", WakePhrase.command("hey jervis call amma"));
        assertEquals("call amma", WakePhrase.command("hey hervis call amma")); // how fast listening often writes a quick "Jarvis"
        assertTrue(WakePhrase.soundsLike("open the camera hervis and take"));
    }

    @Test public void possessiveMishearingIsStripped() {
        assertEquals("open camera", WakePhrase.command("hey jarvis's open camera"));
        assertEquals("open camera", WakePhrase.command("Jarvis's open camera"));
        assertEquals("open camera", WakePhrase.command("hey jarvis’s open camera"));
        assertEquals("", WakePhrase.command("hey jarvis's"));
        // Inside a sentence it is still just a name.
        assertNull(WakePhrase.command("what is jarvis's battery level"));
    }

    @Test public void recognizerPunctuationBetweenGreetingAndName() {
        assertEquals("open camera.", WakePhrase.command("Hey. Jarvis, open camera."));
        assertEquals("open camera", WakePhrase.command("Hey! Jarvis open camera"));
        assertEquals("open camera", WakePhrase.command("hey-jarvis open camera"));
        assertEquals("", WakePhrase.command("Hey. Jarvis."));
        assertEquals("", WakePhrase.command("Hey Jarvis…"));
        assertEquals("open camera", WakePhrase.command("hiya jarvis open camera"));
        assertEquals("open camera", WakePhrase.command("okey jarvis open camera"));
        assertEquals("open camera", WakePhrase.command("heyjarvis open camera"));
        assertEquals("open camera", WakePhrase.command("HEY JARVIS OPEN CAMERA").toLowerCase(java.util.Locale.ROOT));
    }

    @Test public void hindiAndTeluguScript() {
        assertEquals("अम्मा को कॉल करो",
                WakePhrase.command("हे जार्विस अम्मा को कॉल करो"));
        assertEquals("", WakePhrase.command("हे जार्विस।"));
        assertEquals("", WakePhrase.command("जार्विस"));
        assertEquals("open camera", WakePhrase.command("హే జార్విస్ open camera"));
        assertEquals("", WakePhrase.command("జార్విస్"));
        assertTrue(WakePhrase.soundsLike("हे जार्विस"));
        assertEquals("open camera", WakePhrase.command("हेलो जर्विस open camera"));
        assertEquals("open camera", WakePhrase.command("ఓకే జార్విస్ open camera"));
        // "in the film a robot named Jarvis" in Hindi: the name mid-sentence without a greeting is not a wake.
        assertNull(WakePhrase.command("फिल्म में जार्विस नाम का रोबोट है"));
        // A longer word that only starts like the name is not it.
        assertNull(WakePhrase.command("जार्विसों का घर"));
    }

    @Test public void riskyMishearingsNeedAGreeting() {
        assertTrue(WakePhrase.soundsLike("hey service open camera"));
        assertEquals("open camera", WakePhrase.afterSoftWake("hey service open camera"));
        assertEquals("open camera", WakePhrase.afterSoftWake("hey travis open camera"));
        assertEquals("open camera", WakePhrase.afterSoftWake("okay so hey travis open camera"));
        assertEquals("open camera", WakePhrase.afterSoftWake("open camera hey travis"));
        assertEquals("", WakePhrase.afterSoftWake("hey service"));
        // Never stripped from a sentence after a sure wake, and never a wake on its own.
        assertNull(WakePhrase.command("hey service open camera"));
        assertFalse(WakePhrase.contains("hey service open camera"));
    }

    @Test public void ordinarySentencesDoNotWake() {
        String[] talk = {"the service was slow today", "call customer service", "service is down", "play the service song",
                "Travis Scott new song", "I love Travis Scott", "they told travis to call mom", "message Ravi Jarvis is ready",
                "play a jarvis song", "what is jarvis's battery level", "okay call amma", "hey call amma", "hi how are you",
                "hello mom", "a service request", "he said service", "jarvisville is a town", "open youtube"};
        for (String s : talk) {
            assertNull(s, WakePhrase.command(s));
            assertFalse(s, WakePhrase.contains(s));
        }
        for (String s : new String[]{"the service was slow today", "call customer service", "service is down", "hello mom",
                "hi how are you", "okay call amma"}) {
            assertFalse(s, WakePhrase.soundsLike(s));
            assertNull(s, WakePhrase.afterSoftWake(s));
        }
    }

    @Test public void aRisingScoreIsCheckedAgainSoTheWordsPeakIsNotMissed() {
        long t = 100_000;
        WakeGate g = new WakeGate(0.6f, true);
        assertEquals(WakeGate.Verdict.CHECK, g.judge(0.26f, 0f, false, t, true)); // "hey jar..." - not confirmed
        assertEquals(WakeGate.Verdict.NONE, g.judge(0.3f, 0f, false, t + 80, true)); // too small a rise, too soon
        assertEquals(WakeGate.Verdict.NONE, g.judge(0.4f, 0f, false, t + 160, true)); // risen, but too soon
        assertEquals(WakeGate.Verdict.CHECK, g.judge(0.4f, 0f, false, t + 240, true)); // "hey jarvis" - checked again
        assertEquals(WakeGate.Verdict.NONE, g.judge(0.45f, 0f, false, t + 560, true)); // needs a further rise
        assertEquals(WakeGate.Verdict.CHECK, g.judge(0.52f, 0f, false, t + 560, true));
        // A flat soft score (TV, chatter) is still checked at most every 1.5 s.
        WakeGate flat = new WakeGate(0.5f, true);
        assertEquals(WakeGate.Verdict.CHECK, flat.judge(0.3f, 0f, false, t, true));
        for (long d = 80; d <= 1500; d += 80) assertEquals(WakeGate.Verdict.NONE, flat.judge(0.3f + (d % 160 == 0 ? 0.05f : 0f), 0f, false, t + d, true));
        // Never while Jarvis's own voice may be in the mic, and never in the cool-down after a wake.
        WakeGate echo = new WakeGate(0.5f, true);
        assertEquals(WakeGate.Verdict.CHECK, echo.judge(0.26f, 0f, false, t, true));
        assertEquals(WakeGate.Verdict.NONE, echo.judge(0.45f, 0f, true, t + 300, true));
        echo.confirmed(t + 300);
        assertEquals(WakeGate.Verdict.NONE, echo.judge(0.45f, 0f, false, t + 600, true));
    }

    @Test public void aMisheardNameRightAtTheStartIsReadAsTheWakePhrase() {
        assertEquals("open camera", WakePhrase.command(WakePhrase.misheardNameAtStart("hey travis open camera")));
        assertEquals("stop", WakePhrase.command(WakePhrase.misheardNameAtStart("ok service stop")));
        assertEquals("call amma", WakePhrase.command(WakePhrase.misheardNameAtStart("hey service call amma")));
        assertEquals("", WakePhrase.command(WakePhrase.misheardNameAtStart("hey travis")));
        assertEquals(VoiceCommand.Type.CALL, VoiceCommand.parse(WakePhrase.command(WakePhrase.misheardNameAtStart("hey service call amma"))).type);
        // Anywhere else, or without a greeting, nothing changes.
        for (String s : new String[]{"Travis Scott new song", "call customer service", "service is down", "the service was slow",
                "message Ravi hey travis how are you", "travis open camera", "hey traviss", "hey services", "", "open camera"}) {
            assertEquals(s, WakePhrase.misheardNameAtStart(s));
        }
        assertNull(WakePhrase.misheardNameAtStart(null));
    }

    @Test public void fastListeningKeepsWaitingAfterAMisheardWakeAlone() throws Exception {
        java.nio.file.Path p = Paths.get("android/app/src/main/java/com/growthos/jarvis/FastEars.java");
        if (!Files.exists(p)) p = Paths.get("src/main/java/com/growthos/jarvis/FastEars.java");
        String ears = new String(Files.readAllBytes(p), StandardCharsets.UTF_8);
        assertTrue(ears.contains("\"\".equals(WakePhrase.afterSoftWake(text))"));
        assertTrue(ears.contains("text = WakePhrase.misheardNameAtStart(clean(r.getResult(s).getText()));"));
    }
}
