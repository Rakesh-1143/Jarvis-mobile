package com.growthos.jarvis;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import org.junit.Test;

public class RoundNineInterruptTest {
    private static final String REPLY = "The weather in Hyderabad is sunny with a high of 31 degrees.";

    @Test public void bareStopWordsStopSpeech() {
        for (String w : new String[] {"stop", "Stop.", "jarvis stop", "stop jarvis", "hey jarvis stop", "bas", "bus", "chup",
                "ruko", "enough", "shut up", "be quiet", "aapu", "chup karo", "bas bas", "stop it", "that's enough"}) {
            assertTrue(w, InterruptEars.isStop(w, REPLY));
        }
    }

    @Test public void longerSpeechIsNotAStop() {
        for (String w : new String[] {"", "stop the alarm", "please play the bus song", "don't stop", "it is enough money", "jarvis", "hey jarvis"}) {
            assertFalse(w, InterruptEars.isStop(w, REPLY));
        }
        assertFalse(InterruptEars.isStop(null, REPLY));
    }

    @Test public void ownVoiceSayingStopIsIgnored() {
        assertFalse(InterruptEars.isStop("stop", "I will stop the timer now."));
        assertFalse(InterruptEars.isStop("enough", "That should be enough for today."));
        assertFalse(InterruptEars.isStop("bus", "Your bus leaves at 6."));
        assertTrue(InterruptEars.isStop("stop", null));
    }

    @Test public void wiredIntoAudioLoopOnlyWhileSpeaking() throws Exception {
        String root = "src/main/java/com/growthos/jarvis/";
        java.nio.file.Path base = Files.exists(Paths.get(root)) ? Paths.get(root) : Paths.get("android/app/" + root);
        String svc = new String(Files.readAllBytes(base.resolve("WakeWordService.java")), StandardCharsets.UTF_8);
        assertTrue(svc.contains("stopEars.heard(this, chunk, asr == null && fastOn && bargeOn && mode == Mode.RESPONDING && speakingId != null, lastSpoken)"));
        assertTrue(svc.contains("stopEars.close();"));
        assertTrue(svc.split("\n").length <= 974);
        String sp = new String(Files.readAllBytes(base.resolve("Speech.java")), StandardCharsets.UTF_8);
        assertTrue(sp.contains("void stopWord()"));
        String ears = new String(Files.readAllBytes(base.resolve("InterruptEars.java")), StandardCharsets.UTF_8);
        assertTrue("never loads the big model just for this", ears.contains("!FastEars.loaded()"));
    }
}
