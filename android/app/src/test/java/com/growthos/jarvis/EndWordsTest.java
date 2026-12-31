package com.growthos.jarvis;

import static org.junit.Assert.*;

import org.junit.Test;

/** "Torch ni on chey", "టార్చ్ని ఆన్ చెయ్యి", "whatsapp lo ravi ki hi ani message pampu". */
public class EndWordsTest {
    private static String p(String said) { VoiceCommand c = VoiceCommand.parse(said); return c.type + "|" + c.target + "|" + c.message; }

    @Test public void theObjectWord() {
        assertEquals("TORCH|on|", p("torch ni on chey"));
        assertEquals("TOGGLE|wifi|off", p("wifi ni off cheyi"));
        assertEquals("BRIGHTNESS|down|", p("brightness ni tagginchu"));
        assertEquals("VOLUME|max|", p("volume ni full chey"));
        assertEquals("OPEN_APP|camera|", p("camera ni open chey"));
        assertEquals("OPEN_APP|instagram|", p("instagram ni open cheyyi"));
        assertEquals("OPEN_CHAT|amma|location", p("na location ni ammaki pampu"));
        assertEquals("SEND_MESSAGE|ravi|phone ni teesukura", p("ravi ki phone ni teesukura ani cheppu"));
        assertNull(EndWords.withoutObject("wifi off chey"));
    }

    @Test public void thatMessage() {
        for (String t : new String[]{"whatsapp lo ravi ki hi ani message pampu", "ravi ki hi ani message pampu", "ravi ki hi message pampu", "whatsapp pe ravi ko hi ka message bhejo"}) assertEquals(t, "SEND_MESSAGE|ravi|hi", p(t));
        assertEquals("SEND_MESSAGE|amma|nenu vastunna", p("amma ki whatsapp lo nenu vastunna ani message pettu"));
        assertEquals("SEND_MESSAGE|ravi|i got your message", p("tell ravi i got your message"));
        assertEquals("SEND_MESSAGE|ravi|హాయ్", p("వాట్సాప్లో రవికి హాయ్ అని మెసేజ్ పంపు"));
    }

    @Test public void endingsWrittenOntoEnglishWords() {
        assertEquals("TORCH|on|", p("టార్చ్ని ఆన్ చెయ్యి"));
        assertEquals("TOGGLE|bluetooth|on", p("బ్లూటూత్\u200cని ఆన్ చెయ్యి"));
        assertEquals("TOGGLE|dark mode|on", p("డార్క్ మోడ్ని ఆన్ చెయ్యి"));
        assertEquals("NAVIGATE|office|", p("ఆఫీస్కి వెళ్ళడానికి దారి చూపించు"));
        assertEquals("LIST_ADD|shopping|gudlu", p("షాపింగ్ లిస్ట్కి గుడ్లు యాడ్ చెయ్యి"));
        assertEquals("SEARCH|youtube|పాత పాటలు", p("యూట్యూబ్లో పాత పాటలు పెట్టు"));
        assertEquals("the message keeps the owner's own words", "SEND_MESSAGE|ravi|మీటింగ్కి వస్తున్నా", p("మీటింగ్కి వస్తున్నా అని రవికి చెప్పు"));
        assertEquals("torch ni on cheyyi", TeluguScript.latin("టార్చ్ని ఆన్ చెయ్యి"));
        assertEquals("a name keeps its ending", "raviki", TeluguScript.latin("రవికి"));
    }

    @Test public void englishWordsInBothScripts() {
        assertEquals("comment link channel refresh gym laptop", TeluguScript.latin("కామెంట్ లింక్ ఛానల్ రిఫ్రెష్ జిమ్ ల్యాప్టాప్"));
        assertEquals("comment link channel refresh gym laptop", HindiScript.latin("कमेंट लिंक चैनल रिफ्रेश जिम लैपटॉप"));
    }
}
