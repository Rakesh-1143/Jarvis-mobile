package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import java.util.List;
import org.junit.Test;

public class SpeechTextTest {
    @Test public void shortTextStaysWhole() {
        assertEquals(List.of("Opening WhatsApp. Done."), SpeechText.parts(" Opening WhatsApp. Done. "));
    }

    @Test public void emptyGivesNothing() {
        assertEquals(0, SpeechText.parts("  ").size());
        assertEquals(0, SpeechText.parts(null).size());
    }

    @Test public void longTextSplitsBySentence() {
        String a = "The weather in Hyderabad is sunny with a high of thirty two degrees today.";
        String b = "Tomorrow it may rain in the evening, so carry an umbrella with you.";
        String c = "Ok.";
        List<String> p = SpeechText.parts(a + " " + b + " " + c);
        assertEquals(2, p.size());
        assertEquals(a, p.get(0));
        assertEquals(b + " " + c, p.get(1));
        assertEquals(a + " " + b + " " + c, String.join(" ", p));
    }

    @Test public void joinsTinySentences() {
        String t = "Yes. No. Maybe. " + "This sentence is long enough to stand on its own as a part of speech here.";
        List<String> p = SpeechText.parts(t);
        assertEquals(t, String.join(" ", p));
        for (String s : p) if (s.length() < 40) throw new AssertionError("too short: " + s);
    }

    @Test public void cleanLowersAndTrims() {
        assertEquals("open whatsapp", FastEars.clean("  OPEN   WHATSAPP "));
        assertEquals("", FastEars.clean(null));
    }
}
