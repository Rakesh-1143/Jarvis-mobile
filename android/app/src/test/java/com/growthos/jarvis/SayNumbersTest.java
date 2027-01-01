package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** Numbers written out the way people in India say them, for the voice engine. */
public class SayNumbersTest {
    private static void say(String... pairs) { for (int i = 0; i < pairs.length; i += 2) assertEquals(pairs[i], pairs[i + 1], SayNumbers.words(pairs[i])); }

    @Test public void money() {
        say("You spent ₹250 on food.", "You spent two hundred and fifty rupees on food.",
                "₹1,25,000", "one lakh twenty five thousand rupees",
                "Rs. 99.50", "ninety nine rupees fifty paisa",
                "It costs ₹2.5 lakh.", "It costs two point five lakh rupees.",
                "₹1", "one rupee");
    }

    @Test public void timesAndDates() {
        say("Your alarm is at 7:30 AM.", "Your alarm is at seven thirty AM.",
                "at 6 pm", "at six PM",
                "on 15 August 1947", "on fifteenth August nineteen forty seven",
                "in 2027", "in twenty twenty seven");
    }

    @Test public void phoneNumbersAndCodes() {
        say("Call 9876543210", "Call nine eight seven six five, four three two one zero",
                "Your OTP is 4821.", "Your OTP is four eight two one.");
    }

    @Test public void otherNumbers() {
        say("The battery is at 45%.", "The battery is at forty five percent.",
                "It is 31 degrees.", "It is thirty one degrees.",
                "12 + 30 = 42", "twelve plus thirty equals forty two",
                "5 km", "five kilometres",
                "the 3rd one", "the third one",
                "no numbers here", "no numbers here");
    }

    private static void hindi(String... pairs) { for (int i = 0; i < pairs.length; i += 2) assertEquals(pairs[i], pairs[i + 1], SayNumbers.hindi(pairs[i])); }

    @Test public void inHindi() {
        hindi("आपकी बैटरी 45% है।", "आपकी बैटरी पैंतालीस प्रतिशत है।",
                "₹250 खर्च हुए।", "दो सौ पचास रुपये खर्च हुए।",
                "₹1,25,000", "एक लाख पच्चीस हज़ार रुपये",
                "₹2.5 लाख", "दो दशमलव पाँच लाख रुपये",
                "अलार्म 7:30 बजे का है।", "अलार्म साढ़े सात बजे का है।",
                "1:30 बजे", "डेढ़ बजे",
                "9:45 बजे", "नौ पैंतालीस बजे",
                "अलार्म 7:05 बजे का है।", "अलार्म सात बजकर पाँच मिनट का है।",
                "8:00 बजे", "आठ बजे",
                "15 अगस्त 1947", "पंद्रह अगस्त उन्नीस सौ सैंतालीस",
                "2027 में", "दो हज़ार सत्ताईस में",
                "४५ मिनट", "पैंतालीस मिनट",
                "ओटीपी 4821 है", "ओटीपी चार आठ दो एक है",
                "कोई संख्या नहीं", "कोई संख्या नहीं");
        java.util.Set<String> all = new java.util.HashSet<>();
        for (long n = 0; n < 100; n++) all.add(SayNumbers.hindi(n));
        assertEquals("a name of its own for each", 100, all.size());
    }
}
