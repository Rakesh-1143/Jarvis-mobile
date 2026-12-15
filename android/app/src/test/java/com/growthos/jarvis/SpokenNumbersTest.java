package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

/** Phone numbers the speech engine wrote in words, or half in words, are dialled; names and sentences are not. */
public class SpokenNumbersTest {
    @Test public void digitsSaidInWords() {
        assertEquals("9848012345", SpokenNumbers.phone("nine eight four eight zero one two three four five"));
        assertEquals("9848012345", SpokenNumbers.phone("nine eight four eight oh one two three four five"));
    }

    @Test public void doubleAndTriple() {
        assertEquals("9855599900", SpokenNumbers.phone("nine eight triple five triple nine double zero"));
    }

    @Test public void mixedDigitsAndWords() {
        assertEquals("9848012345", SpokenNumbers.phone("98480 one two three four five"));
        assertEquals("+919848012345", SpokenNumbers.phone("plus nine one 98480 12345"));
        assertEquals("+919848012345", SpokenNumbers.phone("+91 98480-12345"));
    }

    @Test public void hindiDigits() {
        assertEquals("98765", SpokenNumbers.phone("nau aath saat chhe paanch"));
    }

    @Test public void emergencyShortCodes() {
        assertEquals("100", SpokenNumbers.phone("100"));
        assertEquals("112", SpokenNumbers.phone("one one two"));
    }

    @Test public void namesAndSentencesAreNotNumbers() {
        assertNull(SpokenNumbers.phone("ravi"));
        assertNull(SpokenNumbers.phone("ek nath"));
        assertNull(SpokenNumbers.phone("no one"));
        assertNull(SpokenNumbers.phone("to do"));
        assertNull(SpokenNumbers.phone("mom at nine"));
        assertNull(SpokenNumbers.phone("double"));
        assertNull(SpokenNumbers.phone(""));
        assertNull(SpokenNumbers.phone(null));
    }

    @Test public void smsNeedsALongerNumber() {
        assertNull(SpokenNumbers.phone("one two three", 5));
        assertEquals("12345", SpokenNumbers.phone("one two three four five", 5));
    }

    @Test public void readBackDigitByDigit() {
        assertEquals("9 8 4 8 0", SpokenNumbers.spaced("98480"));
        assertEquals("+9 1 9 8", SpokenNumbers.spaced("+9198"));
    }
}
