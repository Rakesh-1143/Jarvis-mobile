package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.media.AudioManager;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

/** Calls and names that went wrong: "video call pettu" looked for a contact Pettu, "phone ring avvatledu" tried to call
 *  somebody, and "call ama" did not find Amma. */
public class CallWordsTest {
    private static VoiceCommand p(String t) { return VoiceCommand.parse(t); }

    private static String fix(String t) { String[] r = FixIt.parse(t); return r == null ? null : r[2]; }

    private static List<AppMatcher.App> people(String... names) {
        List<AppMatcher.App> out = new ArrayList<>();
        for (int i = 0; i < names.length; i++) out.add(new AppMatcher.App(names[i], "90000000" + (10 + i)));
        return out;
    }

    private static String who(String said, String... saved) { AppMatcher.App a = AppMatcher.matchName(said, people(saved)); return a == null ? null : a.label; }

    @Test public void aCallWithNobodyNamedAsksWho() {
        for (String t : new String[]{"video call", "make a video call", "video call pettu", "video call cheyyi", "video call karo", "whatsapp video call pettandi"}) {
            VoiceCommand c = p(t);
            assertEquals(t, VoiceCommand.Type.WHATSAPP_CALL, c.type);
            assertEquals(t, "video", c.message);
            assertTrue(t + " → " + c.target, PeopleActions.noOneNamed(c.target));
        }
        for (String t : new String[]{"whatsapp call", "whatsapp call pettu", "voice call"}) {
            assertEquals(t, "voice", p(t).message);
            assertTrue(t, PeopleActions.noOneNamed(p(t).target));
        }
        for (String t : new String[]{"call pettu", "phone pettandi", "call milao", "phone cheyyi"}) {
            assertEquals(t, VoiceCommand.Type.CALL, p(t).type);
            assertTrue(t, PeopleActions.noOneNamed(p(t).target));
        }
        assertFalse(PeopleActions.noOneNamed("pettamma"));
        assertFalse(PeopleActions.noOneNamed("karan"));
    }

    @Test public void pettuMakesACall() {
        for (String[] t : new String[][]{{"amma ki video call pettu", "WHATSAPP_CALL", "amma"}, {"ammaki video call pettandi", "WHATSAPP_CALL", "amma"},
                {"ravi ki whatsapp call pettu", "WHATSAPP_CALL", "ravi"}, {"ravi ki call pettu", "CALL", "ravi"}, {"amma ki phone pettu", "CALL", "amma"}}) {
            assertEquals(t[0], t[1], p(t[0]).type.name());
            assertEquals(t[0], t[2], p(t[0]).target);
        }
    }

    @Test public void aPhoneThatDoesNotRingIsLookedInto() {
        for (String t : new String[]{"phone ring avvatledu", "phone ring avvatledu enduku", "naa phone ring avvadam ledu", "phone enduku ring avvatledu", "phone ring kavatledu", "ring avvatledu", "phone mogatledu",
                "phone sound ravatledu", "call vachinappudu phone ring avvatledu", "why is my phone not ringing", "why isn't my phone ringing", "my phone doesn't ring", "phone is not ringing", "my phone stopped ringing",
                "why did my phone not ring when amma called", "ringtone not working", "phone ring nahi ho raha", "phone ki ghanti nahi baj rahi", "phone kyun nahi baj raha", "mera phone ring kyun nahi ho raha hai", "call aane par phone ring nahi hota"})
            assertEquals(t, "ringing", fix(t));
        for (String t : new String[]{"calls ravatledu", "call ravatledu enduku", "calls enduku ravatledu", "i'm not getting calls", "why am i not getting calls", "calls are not coming", "nobody can call me", "mujhe calls nahi aa rahe", "call nahi aa raha hai"})
            assertEquals(t, "incoming", fix(t));
        for (String t : new String[]{"why is my phone ringing", "ring my phone", "phone ring chey", "ring amma", "phone ravi", "call ravi", "don't ring after 10", "alarm did not ring", "ringtone volume up",
                "message ravi my phone is not ringing", "call ravi and ask why his phone is not ringing", "nahi baj raha hai", "call lag nahi raha"})
            assertNull(t, fix(t));
    }

    @Test public void itSaysWhatKeepsThePhoneQuiet() {
        int normal = AudioManager.RINGER_MODE_NORMAL, silent = AudioManager.RINGER_MODE_SILENT;
        assertTrue(FixIt.quiet(true, true, silent, 0).startsWith("Airplane mode is on"));
        assertTrue(FixIt.quiet(false, true, silent, 0).startsWith("Do not disturb is on"));
        assertTrue(FixIt.quiet(false, false, silent, 0).startsWith("The phone is on silent"));
        assertTrue(FixIt.quiet(false, false, AudioManager.RINGER_MODE_VIBRATE, 0).startsWith("The phone is on vibrate"));
        assertTrue(FixIt.quiet(false, false, normal, 14).contains("only at 14%"));
        assertEquals("", FixIt.quiet(false, false, normal, 80));
        assertEquals("Boss, the phone is on silent. Say, ringer on, and calls will ring again.", FixIt.words("ringing", FixIt.quiet(false, false, silent, 0)));
        assertTrue(FixIt.words("ringing", "").startsWith("Boss, the ringer is on. Check"));
        assertTrue(FixIt.words("incoming", "").contains("recharge"));
        // What it tells the owner to say is understood.
        assertEquals(VoiceCommand.Type.RINGER, p("ringer on").type);
        for (String t : new String[]{"turn off do not disturb", "ringtone volume up"}) assertNotEquals(t, VoiceCommand.Type.UNKNOWN, p(t).type);
    }

    @Test public void aProblemIsNotAPersonToCall() {
        for (String t : new String[]{"phone is hanging", "phone on avvatledu", "call nahi lag raha", "call lag nahi raha", "phone not opening", "call kavatledu"})
            assertNotEquals(t + " → " + p(t).target, VoiceCommand.Type.CALL, p(t).type);
        assertEquals("priya", p("call rahul nahi priya").target);
        assertEquals("ravi", p("call ravi").target);
        assertEquals("isha", p("call isha").target);
    }

    @Test public void aNameHeardWithOneLetterLess() {
        assertEquals("Amma", who("ama", "Anna", "Amma", "Akka", "Ravi"));
        assertEquals("Akka", who("aka", "Anna", "Amma", "Akka"));
        assertEquals("Anna", who("ana", "Anna", "Amma", "Akka"));
        assertEquals("Amma", who("ama mobile", "Anna", "Amma"));
        assertEquals("the contact with that very name wins", "Ana", who("ana", "Anna", "Ana"));
        assertEquals("saved under another word for her", "Mom", who("ama", "Ravi", "Mom"));
        assertEquals("Abbu", who("abu", "Anu", "Abbu"));
        assertEquals("Raaj Kumar", who("raj", "Ravi", "Raaj Kumar"));
        assertTrue(AppMatcher.sameNameChoices("ama", people("Anna", "Amma", "Akka")).isEmpty());
        // Three letters are too few to guess with: another name is never picked.
        assertNull(who("anu", "Abu", "Anil"));
        assertNull(who("sai", "Sia", "Sairam"));
        assertNull(who("him", "Hema", "Rahim"));
    }
}
