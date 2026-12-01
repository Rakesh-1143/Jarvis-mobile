package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import java.util.Arrays;
import java.util.List;
import org.junit.Test;

public class ReadinessTest {
    @Test public void understandsSetupQuestions() {
        for (String q : new String[]{"what do you still need", "what's missing", "are you fully set up", "set up everything", "check the setup",
                "make my phone fully automatic", "fully automate my phone", "is my phone fully automated now or not", "inka emi kavali"})
            assertEquals(q, VoiceCommand.Type.READINESS, VoiceCommand.parse(q).type);
        assertEquals(VoiceCommand.Type.HELP, VoiceCommand.parse("what can you do").type);
    }

    @Test public void saysWhatIsLeft() {
        List<Readiness.Item> some = Arrays.asList(new Readiness.Item("mic", "Microphone", "so I can hear you", true),
                new Readiness.Item("control", "Jarvis control", "so I can flip switches", false),
                new Readiness.Item("write", "Modify system settings", "for brightness", false));
        assertEquals("Boss, 1 of 3 are ready. 2 things left. Next: Jarvis control, so I can flip switches.", Readiness.speak(some));
        assertEquals("control", Readiness.next(some).key);
        List<Readiness.Item> one = Arrays.asList(new Readiness.Item("mic", "Microphone", "x", true), new Readiness.Item("write", "Modify system settings", "for brightness", false));
        assertEquals("Boss, 1 of 2 are ready. One thing left: Modify system settings, for brightness.", Readiness.speak(one));
        List<Readiness.Item> all = Arrays.asList(new Readiness.Item("mic", "Microphone", "x", true));
        assertEquals("Boss, everything is set up. I'm fully automatic.", Readiness.speak(all));
    }
}
