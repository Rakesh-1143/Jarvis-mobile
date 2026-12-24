package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import java.util.Arrays;
import org.junit.Test;

/** Words meant for somebody else are never acted on, even when they are a command themselves. */
public class FramedTest {
    private static void words(String said, String who, String words) {
        VoiceCommand c = VoiceCommand.parse(said);
        assertEquals(said, VoiceCommand.Type.SEND_MESSAGE, c.type);
        assertEquals(said, who, c.target);
        assertEquals(said, words, c.message);
    }

    /** As Conversation hears it, with Ravi, Amma and Priya in the contacts. */
    private static String known(String said) {
        return Framed.saying(said, VoiceCommand.parse(said), n -> Arrays.asList("ravi", "amma", "priya").contains(n));
    }

    @Test public void wordsForSomebodyStayWords() {
        words("message ravi saying amma ko call karo", "ravi", "amma ko call karo");
        words("message ravi saying battery entha undi", "ravi", "battery entha undi");
        words("ravi ko bolo youtube musey", "ravi", "youtube musey");
        words("ravi ko batao battery kitni hai", "ravi", "battery kitni hai");
        words("ravi ko bolo gas band karna yaad dila 10 minute me", "ravi", "gas band karna yaad dila 10 minute me");
        words("ravi ki torch off chey ani cheppu", "ravi", "torch off chey");
        words("raviki ammaki call cheyyi ani cheppu", "ravi", "amma ki call cheyyi");
        words("janaki amma ki call cheyyi ani cheppu", "janaki amma", "call cheyyi");
    }

    @Test public void aContactAfterTellOrMessage() {
        words(known("tell ravi rocky ko call karo"), "ravi", "rocky ko call karo");
        words(known("message ravi amma ki call chey"), "ravi", "amma ki call chey");
        words(known("message ravi youtube band karo"), "ravi", "youtube band karo");
        words(known("tell amma that nanna ko call karo"), "amma", "nanna ko call karo");
        for (String same : new String[]{"tell me the time", "message band karo", "battery entha undi", "ravi ko call karo", "message ravi and turn on the torch", "tell rocky amma ko call karo"})
            assertEquals(same, known(same));
    }

    @Test public void aReminderKeepsItsWords() {
        VoiceCommand c = VoiceCommand.parse("remind me at 5 pm to amma ko call karo");
        assertEquals(VoiceCommand.Type.REMINDER, c.type);
        assertEquals("amma ko call karo", c.message);
        assertEquals("17:00", c.target);
    }

    @Test public void commandsAroundThemStillRun() {
        assertEquals(VoiceCommand.Type.BATTERY, VoiceCommand.parse("mujhe batao battery kitni hai").type);
        assertEquals(VoiceCommand.Type.CALL, VoiceCommand.parse("ravi ko call karo").type);
        assertEquals(VoiceCommand.Type.CLOSE_APP, VoiceCommand.parse("youtube musey").type);
        assertEquals(VoiceCommand.Type.TIME, VoiceCommand.parse("tell the time").type);
        VoiceCommand c = VoiceCommand.parse("whatsapp ravi video call");
        assertEquals(VoiceCommand.Type.WHATSAPP_CALL, c.type);
        assertEquals("ravi", c.target);
    }
}
