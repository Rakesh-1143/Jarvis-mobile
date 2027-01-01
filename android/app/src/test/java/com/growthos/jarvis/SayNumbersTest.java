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
}
