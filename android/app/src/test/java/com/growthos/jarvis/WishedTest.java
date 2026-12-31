package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** "Happy new year jarvis" is answered with the same wish; one for somebody else is a message. */
public class WishedTest {
    @Test public void aWishForJarvis() {
        for (String[] s : new String[][]{{"happy new year", "Happy New Year"}, {"happy new year jarvis", "Happy New Year"}, {"hey jarvis happy new year", "Happy New Year"}, {"wish you a very happy new year", "Happy New Year"},
                {"happy new year 2027", "Happy New Year"}, {"naya saal mubarak ho", "Happy New Year"}, {"naye saal ki shubhkamnaye", "Happy New Year"}, {"nuthana samvatsara shubhakankshalu", "Happy New Year"},
                {"merry christmas boss", "Merry Christmas"}, {"happy diwali", "Happy Diwali"}, {"happy makar sankranti", "Happy Makar Sankranti"}, {"ugadi shubhakankshalu", "Happy Ugadi"}, {"diwali ki shubhkamnaye", "Happy Diwali"}, {"eid mubarak", "Eid Mubarak"}})
            assertEquals(s[0], s[1], Wished.back(s[0]));
        VoiceCommand v = VoiceCommand.parse("happy new year jarvis");
        assertEquals("INFO daily12:wish:Happy New Year", v.type + " " + v.target);
    }

    @Test public void notForJarvis() {
        for (String t : new String[]{"send happy new year to ravi", "play happy new year song", "happy new year to ravi", "is it diwali", "how many days until diwali", "happy", "new year"}) assertNull(t, Wished.back(t));
        assertEquals("SEND_MESSAGE ravi", VoiceCommand.parse("send happy new year to ravi").type + " " + VoiceCommand.parse("send happy new year to ravi").target);
    }

    /** People wish each other in a conversation that Jarvis only overhears. */
    @Test public void overheard() {
        assertTrue(Daily12.overheard(VoiceCommand.parse("happy new year"), "happy new year"));
        assertFalse(Daily12.overheard(VoiceCommand.parse("happy new year jarvis"), "happy new year jarvis"));
    }
}
