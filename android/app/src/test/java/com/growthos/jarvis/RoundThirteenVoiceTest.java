package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;

import org.junit.Test;

/** Round 13: read new messages aloud, loan EMI, copy here and paste there, "remind me in 10 minutes to". */
public class RoundThirteenVoiceTest {
    private static String said(String s) { VoiceCommand c = VoiceCommand.parse(s); return c.type + " " + c.target + " " + c.message; }

    @Test public void readMessagesAloudOnAndOff() {
        assertEquals("INFO voice13:aloud_on ", said("read my messages aloud"));
        assertEquals("INFO voice13:aloud_on ", said("read new whatsapp messages as they come"));
        assertEquals("INFO voice13:aloud_on ", said("turn on reading messages"));
        assertEquals("INFO voice13:aloud_off ", said("stop reading messages"));
        assertEquals("INFO voice13:aloud_off ", said("don't read my messages aloud"));
        // the old one-off reads stay as they were
        assertEquals(VoiceCommand.Type.READ_NOTIFICATIONS, VoiceCommand.parse("read my last whatsapp message").type);
        assertEquals(VoiceCommand.Type.CANCEL, VoiceCommand.parse("stop").type);
    }

    @Test public void messageLines() {
        assertEquals("Message from Ravi: see you at 5", Voice13.line("Ravi", "see you at 5", 1000));
        assertNull(Voice13.line("Ravi", "see you at 5", 2000)); // the same notification posted again
        assertNull(Voice13.line("WhatsApp", "5 new messages", 3000));
        assertNull(Voice13.line("Mom", "", 4000));
        assertTrue(Voice13.messageApp("com.whatsapp"));
        assertTrue(!Voice13.messageApp("com.instagram.android"));
    }

    @Test public void loanEmi() {
        assertEquals("INFO voice13:emi 5 lakh|9|3 years", said("emi for 5 lakh at 9 percent for 3 years"));
        assertEquals("INFO voice13:emi 10 lakh|8.5|20 years", said("what is the emi on a 10 lakh loan at 8.5% for 20 years"));
        assertEquals(15900, Math.round(Voice13.emi(500000, 9, 36) / 100) * 100);
        assertEquals("1,58,000 rupees", Voice13.money(158000));
        assertTrue(Voice13.emiAnswer("5 lakh|9|3 years").startsWith("Your EMI is about 15,900 rupees a month for 3 years."));
        assertTrue(Voice13.emiAnswer("5 lakh|99|3 years").startsWith("Sorry"));
    }

    @Test public void copyHerePasteThere() {
        assertEquals(Arrays.asList("copy this", "open whatsapp", "paste it"), MultiTask.parts("copy this and paste it in whatsapp"));
        assertEquals(Arrays.asList("copy the link", "open chrome", "paste it"), MultiTask.parts("copy the link and paste in chrome"));
        assertEquals("copy this and then paste it in the search bar", Voice13.copyPaste("copy this and paste it in the search bar"));
        assertEquals("copy this", Voice13.copyPaste("copy this"));
    }

    @Test public void danglingToIsAPlainReminder() {
        assertEquals("REMINDER +600 reminder", said("remind me in 10 minutes to"));
        assertEquals("REMINDER +600 call mom", said("remind me in 10 minutes to call mom"));
    }

    @Test public void hindiAndTeluguHangUp() {
        for (String s : new String[]{"call cut karo", "call kaat do", "phone kaat do", "call band karo", "phone rakh do", "call cut cheyi",
                "call kat do", "call cut kar do", "call disconnect karo", "hey jarvis call cut karo", "ye call kaat do please"})
            assertEquals(s, "CALL_CONTROL end ", said(s));
        // calls to people stay calls
        assertEquals(VoiceCommand.Type.CALL, VoiceCommand.parse("ravi ko call karo").type);
        assertEquals("ravi", VoiceCommand.parse("ravi ko call karo").target);
        assertEquals("CALL ravi ", said("call ravi"));
        assertEquals("CALL kat ", said("call kat")); // a friend called Kat
    }

    @Test public void hindiAndTeluguCloseApp() {
        assertEquals("CLOSE_APP whatsapp ", said("whatsapp band karo"));
        assertEquals("CLOSE_APP whatsapp ", said("whatsapp ko band karo"));
        assertEquals("CLOSE_APP youtube ", said("youtube close karo"));
        assertEquals("CLOSE_APP whatsapp ", said("whatsapp close cheyi"));
        assertEquals("CLOSE_APP instagram ", said("instagram app band kar do"));
        assertEquals("CLOSE_APP whatsapp ", said("close whatsapp"));
        // switches and music still turn off, never "close an app"
        assertEquals(VoiceCommand.Type.TOGGLE, VoiceCommand.parse("wifi band karo").type);
        assertEquals(VoiceCommand.Type.TORCH, VoiceCommand.parse("torch band karo").type);
        assertEquals(VoiceCommand.Type.MEDIA, VoiceCommand.parse("gaana band karo").type);
        assertEquals(VoiceCommand.Type.ALARM_CONTROL, VoiceCommand.parse("alarm band karo").type);
        assertNull(Voice13.closeApp("sab band karo"));
    }
}
