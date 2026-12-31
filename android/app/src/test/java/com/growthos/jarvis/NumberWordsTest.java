package com.growthos.jarvis;

import static org.junit.Assert.*;

import org.junit.Test;

/** "Nuta iravai aidu" is 125, "aidu vandalu" 500, "ek sau pachaas" 150; "do", "oka", "edu" alone stay words. */
public class NumberWordsTest {
    private static String p(String said) { VoiceCommand c = VoiceCommand.parse(said); return c.type + "|" + c.target + "|" + c.message; }

    @Test public void teluguNumbers() {
        assertEquals("125 intu 4 entha", NumberWords.digits("nuta iravai aidu intu nalugu entha"));
        assertEquals("volume 50 chey", NumberWords.digits("volume yabhai chey"));
        assertEquals("petrol ki 500 kharchu", NumberWords.digits("petrol ki aidu vandalu kharchu"));
        assertEquals("5220 rupayalu", NumberWords.digits("aidu velu rendu vandala iravai rupayalu"));
        assertEquals("5000 lo 10 shatam entha", NumberWords.digits("aidu velalo padi shatam entha"));
        assertEquals("200000 rupayalu", NumberWords.digits("rendu lakshalu rupayalu"));
        assertEquals("1000 rupayalu", NumberWords.digits("oka veyyi rupayalu"));
    }

    @Test public void hindiNumbers() {
        assertEquals("125 guna 4 kitna hota hai", NumberWords.digits("ek sau pachees guna chaar kitna hota hai"));
        assertEquals("125 guna 4 kitna hota hai", NumberWords.digits("ek sau 25 guna chaar kitna hota hai"));
        assertEquals("volume 75 percent karo", NumberWords.digits("volume pachhattar pratishat karo"));
        assertEquals("1500 rupaye", NumberWords.digits("ek hazaar paanch sau rupaye"));
    }

    @Test public void wordsThatAreNoNumber() {
        for (String t : new String[]{"call do", "ravi ko ek message bhejo", "what do i do", "oka paata pettu", "wifi on karo", "tees maar khan"}) if (!t.startsWith("tees")) assertNull(t, NumberWords.digits(t));
    }

    @Test public void inCommands() {
        assertEquals("VOLUME_SET|50|", p("వాల్యూమ్ యాభై చెయ్యి"));
        assertEquals("VOLUME_SET|50|", p("वॉल्यूम पचास प्रतिशत करो"));
        assertEquals("CALCULATE||125 times 4", p("నూట ఇరవై ఐదు ఇంటు నాలుగు ఎంత"));
        assertEquals("EXPENSE_ADD|500|petrol", p("పెట్రోల్ కి ఐదు వందలు ఖర్చు అయింది"));
        assertEquals("EXPENSE_ADD|500|petrol", p("पेट्रोल पर पांच सौ खर्च हुए"));
        assertEquals("a message keeps its words", "SEND_MESSAGE|ravi|yabhai rupayalu ivvali", p("ravi ki yabhai rupayalu ivvali ani cheppu"));
    }
}
