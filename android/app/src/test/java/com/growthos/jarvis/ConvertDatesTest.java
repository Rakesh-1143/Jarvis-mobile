package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.util.Calendar;
import org.junit.Test;

public class ConvertDatesTest {
    private static String said(String text) {
        VoiceCommand c = VoiceCommand.parse(text);
        return c.type + " [" + c.target + "] [" + c.message + "]";
    }
    private static String convert(String text) {
        VoiceCommand c = VoiceCommand.parse(text);
        return c.type == VoiceCommand.Type.CONVERT ? Convert.answer(c.target.split("\\|")) : c.type.name();
    }
    private static long at(int year, int month, int day) {
        Calendar c = Calendar.getInstance(); c.clear(); c.set(year, month, day, 10, 0, 0); return c.getTimeInMillis();
    }

    @Test public void convertsUnits() {
        assertEquals("10 kilometres is 6.21 miles.", convert("convert 10 km to miles"));
        assertEquals("5 feet is 152.4 centimetres.", convert("5 feet in cm"));
        assertEquals("2 pounds is 907.2 grams.", convert("how many grams in 2 pounds"));
        assertEquals("100 degrees Fahrenheit is 37.78 degrees Celsius.", convert("what is 100 fahrenheit in celsius"));
        assertEquals("37 degrees Celsius is 98.6 degrees Fahrenheit.", convert("37 degrees celsius to fahrenheit"));
        assertEquals("60 kilometres per hour is 37.28 miles per hour.", convert("60 kmph in mph"));
        assertEquals("2 gigabytes is 2,000 megabytes.", convert("convert 2 gb to mb"));
        assertEquals("1 mile is 5,280 feet.", convert("how many feet in a mile"));
        assertEquals("10 kilometres is 6.21 miles.", convert("convert ten kilometres to miles"));
        assertEquals("1 litre is 1,000 millilitres.", convert("1 litre in ml"));
        // Different kinds, or not a conversion: left alone.
        assertNull(Convert.parse("convert 10 km to kg"));
        assertEquals(VoiceCommand.Type.CALCULATE, VoiceCommand.parse("what is 10 times 5").type);
        assertEquals(VoiceCommand.Type.SEARCH, VoiceCommand.parse("search pizza in maps").type);
    }

    @Test public void understandsDateQuestions() {
        assertEquals("DAYS_UNTIL [12-25] [Christmas]", said("how many days until christmas"));
        assertEquals("DAYS_UNTIL [08-15] [Independence Day]", said("how many days left for independence day"));
        assertEquals("DAYS_UNTIL [03-12] [12 March]", said("days until 12th march"));
        assertEquals("DAYS_UNTIL [12-25] [Christmas]", said("when is christmas"));
        assertEquals("DAYS_UNTIL [] [my birthday]", said("how many days until my birthday"));
        assertEquals("DAYS_UNTIL [12-25] [Christmas]", said("christmas ki inka enni rojulu"));
        assertEquals("DAY_OF [01-26] [Republic Day]", said("what day is republic day"));
        assertEquals("DAY_OF [08-15] [15 August]", said("what day is 15 august this year"));
        // Recall and alarms are unchanged
        assertEquals(VoiceCommand.Type.RECALL, VoiceCommand.parse("when is amma's birthday").type);
        assertEquals(VoiceCommand.Type.NEXT_ALARM, VoiceCommand.parse("when is my next alarm").type);
    }

    @Test public void dateMaths() {
        long now = at(2026, Calendar.DECEMBER, 1); // Tuesday
        assertEquals(24, Dates.daysUntil("12-25", now));
        assertEquals("Boss, Christmas is in 24 days, on Friday, 25 December.", Dates.untilSentence("12-25", "Christmas", now));
        assertEquals("Boss, New Year's Day is in 31 days, on Friday, 1 January.", Dates.untilSentence("01-01", "New Year's Day", now));
        assertEquals("Boss, 1 December is today!", Dates.untilSentence("12-01", "1 December", now));
        assertEquals("Boss, 2 December is tomorrow, Wednesday, 2 December.", Dates.untilSentence("12-02", "2 December", now));
        assertEquals("Republic Day 2027 is a Tuesday.", Dates.dayOf("01-26", "Republic Day", now));
        assertEquals("03-12", Dates.find("Amma's birthday is on 12 March"));
        assertEquals("03-12", Dates.find("my anniversary is march 12th"));
        assertNull(Dates.parse("31 february"));
        // 29 February waits for the next leap year (2028).
        Calendar c = Calendar.getInstance(); c.setTimeInMillis(Dates.next("02-29", now));
        assertEquals(2028, c.get(Calendar.YEAR));
    }
}
