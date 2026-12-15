package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import java.nio.file.Files;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.LocalDateTime;
import org.junit.Test;

/** Round 12 extras (Extra12): date on a weekday, time until a clock time, day of a dated year, leap years. */
public class RoundTwelveExtraTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 13, 11, 15, 30); // a Sunday morning

    private static void heard(String said, String target, String payload) {
        VoiceCommand c = VoiceCommand.parse(said);
        assertEquals(said, VoiceCommand.Type.INFO, c.type);
        assertEquals(said, "extra12:" + target, c.target);
        assertEquals(said, payload, c.message);
    }

    private static String say(String said) {
        VoiceCommand c = VoiceCommand.parse(said);
        assertEquals(said, VoiceCommand.Type.INFO, c.type);
        assertTrue(said, c.target.startsWith("extra12:"));
        return Extra12.answer(c.target, c.message, NOW);
    }

    @Test public void dateOnAWeekday() {
        heard("what's the date on sunday", "dateon", "SUNDAY|this");
        heard("what date is next friday", "dateon", "FRIDAY|next");
        heard("what is next friday's date", "dateon", "FRIDAY|next");
        heard("agle somvar ko kya date hai", "dateon", "MONDAY|next");
        heard("ravivar ko kya date hai", "dateon", "SUNDAY|this");
        heard("vachhe aadivaaram date entha", "dateon", "SUNDAY|next");
        heard("vache sukravaram date enti", "dateon", "FRIDAY|next");
        assertEquals("Today is Sunday, 13 December, Boss.", say("what's the date on sunday"));
        assertEquals("Next Sunday is 20 December, Boss.", say("vachhe aadivaaram date entha"));
        assertEquals("Next Friday is 18 December, Boss.", say("what date is next friday"));
        assertEquals("Monday is tomorrow, 14 December, Boss.", say("agle somvar ko kya date hai"));
        assertEquals("Next Friday is 1 January 2027, Boss.", Extra12.dateOn("FRIDAY|next", LocalDate.of(2026, 12, 26)));
    }

    @Test public void timeUntilAClockTime() {
        heard("how many hours until 6 pm", "until", "6:00|p");
        heard("how long until 6 pm", "until", "6:00|p");
        heard("how many hours until six pm", "until", "6:00|p");
        heard("how many minutes until 5:30", "until", "5:30|");
        heard("6 baje mein kitna time hai", "until", "6:00|");
        heard("shaam 6 baje tak kitna time hai", "until", "6:00|p");
        heard("6 ki inka entha time undi", "until", "6:00|");
        heard("saayantram 6 ki inka entha time undi", "until", "6:00|p");
        assertEquals("6 PM is 6 hours 45 minutes away, Boss.", say("how many hours until 6 pm"));
        assertEquals("6 PM is 6 hours 45 minutes away, Boss.", say("6 ki inka entha time undi")); // the next 6 o'clock
        assertEquals("6 AM tomorrow is 18 hours 45 minutes away, Boss.", say("how long until 6 am"));
        assertEquals("Noon is 45 minutes away, Boss.", say("how long until noon"));
        assertEquals("Midnight is 12 hours 45 minutes away, Boss.", say("how long until midnight"));
        assertEquals("It's 11:15 AM right now, Boss.", Extra12.until("11:15|", NOW));
        assertEquals("6:30 PM is 7 hours 15 minutes away, Boss.", Extra12.until("18:30|", NOW));
    }

    @Test public void dayOfADateWithItsYear() {
        heard("what day was 15 august 1947", "dayof", "1947-08-15");
        heard("which day was 15 august 1947", "dayof", "1947-08-15");
        heard("15 august 1947 ko kaunsa din tha", "dayof", "1947-08-15");
        heard("what day was it on 26 january 1950", "dayof", "1950-01-26");
        heard("what day was twenty fifth december nineteen forty seven", "dayof", "1947-12-25");
        assertEquals("15 August 1947 was a Friday, Boss.", say("what day was 15 august 1947"));
        assertEquals("26 January 1950 was a Thursday, Boss.", say("what day was it on 26 january 1950"));
        assertEquals("25 December 2030 will be a Wednesday, Boss.", say("what day is it on 25 december 2030"));
        assertEquals("There's no 29 February in 2027, it isn't a leap year, Boss.", say("29 february 2027 ko kaunsa din tha"));
        // Without a year the older DAY_OF answer stays.
        assertEquals(VoiceCommand.Type.DAY_OF, VoiceCommand.parse("what day is 15 august").type);
    }

    @Test public void leapYears() {
        heard("is it a leap year", "leap", "0");
        heard("is this year a leap year", "leap", "0");
        heard("is 2028 a leap year", "leap", "2028");
        heard("is twenty twenty eight a leap year", "leap", "2028");
        heard("was 2000 a leap year", "leap", "2000");
        heard("kya 2028 leap year hai", "leap", "2028");
        heard("kya yeh leap year hai", "leap", "0");
        heard("2028 leap year aa", "leap", "2028");
        heard("when is the next leap year", "leap", "next");
        assertEquals("No, 2026 isn't a leap year. The next one is 2028, Boss.", say("is it a leap year"));
        assertEquals("Yes, 2028 will be a leap year, with 29 days in February, Boss.", say("is 2028 a leap year"));
        assertEquals("Yes, 2000 was a leap year, with 29 days in February, Boss.", say("was 2000 a leap year"));
        assertEquals("No, 1900 wasn't a leap year, century years need to divide by 400, Boss.", Extra12.leap("1900", 2026));
        assertEquals("The next leap year is 2028, Boss.", say("when is the next leap year"));
        assertEquals("2004", Extra12.years("two thousand and four"));
        assertEquals("1947", Extra12.years("nineteen forty seven"));
    }

    @Test public void othersStayAsTheyWere() {
        assertEquals(VoiceCommand.Type.DAYS_UNTIL, VoiceCommand.parse("how long until christmas").type);
        assertEquals("daily12:alarm_in", VoiceCommand.parse("how long until my alarm").target);
        assertNotEquals("extra12:until", VoiceCommand.parse("how long to 5 minutes").target);
        assertNotEquals("extra12:until", VoiceCommand.parse("how much time is left on the timer").target);
        assertEquals(VoiceCommand.Type.DAY_OF, VoiceCommand.parse("what day is 26 january").type);
    }

    @Test public void hookedInOneLineEach() throws Exception {
        String dir = "src/main/java/com/growthos/jarvis/";
        String root = Files.exists(Paths.get(dir)) ? dir : Files.exists(Paths.get("app/" + dir)) ? "app/" + dir : "android/app/" + dir;
        assertTrue(new String(Files.readAllBytes(Paths.get(root + "Everyday.java"))).contains("Extra12.parse(t)"));
        assertTrue(new String(Files.readAllBytes(Paths.get(root + "EverydayJobs.java"))).contains("Extra12.answer("));
    }
}
