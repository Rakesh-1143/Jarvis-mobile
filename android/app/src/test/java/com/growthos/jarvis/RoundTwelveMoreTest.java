package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.time.LocalDate;
import org.junit.Test;

/** Round 12: world time and conversions in Hindi/Telugu, tip, split a bill, age, days since, days left (MoreAnswers). */
public class RoundTwelveMoreTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 13);

    private static String parsed(String said) {
        VoiceCommand c = VoiceCommand.parse(said);
        return c.type + "|" + c.target;
    }

    @Test public void worldTimeInHindiAndTelugu() {
        String[][] cases = {
                {"london mein kitne baje hain", "WORLD_TIME|london"}, {"london me kya time hua hai", "WORLD_TIME|london"},
                {"dubai mein abhi kya time hai", "WORLD_TIME|dubai"}, {"london ka time kya hai", "WORLD_TIME|london"},
                {"london lo time entha", "WORLD_TIME|london"}, {"dubai lo ippudu time entha", "WORLD_TIME|dubai"},
                {"new york lo time entha", "WORLD_TIME|new york"}, {"singapore mein kitne baje hain", "WORLD_TIME|singapore"},
                {"time in london kya hai", "WORLD_TIME|london"}, {"what's the time in london", "WORLD_TIME|london"}};
        for (String[] c : cases) assertEquals(c[0], c[1], parsed(c[0]));
        // Not a place, or the local time: unchanged.
        assertEquals("TIME", VoiceCommand.parse("kitne baje hain").type.name());
        assertNull(MoreAnswers.parse("ravi ko kitne baje call karna hai"));
        assertNull(MoreAnswers.parse("abhi kitne baje hain"));
    }

    @Test public void conversionsInHindiAndTelugu() {
        assertEquals("CONVERT|5|mile|km", parsed("5 miles kitne km"));
        assertEquals("CONVERT|10|kg|lb", parsed("10 kg mein kitne pound hote hain"));
        assertEquals("CONVERT|5|mile|km", parsed("5 miles ante enni km"));
        assertEquals("CONVERT|100|f|c", parsed("100 fahrenheit ko celsius mein badlo"));
        assertEquals("CONVERT|1|l|cup", parsed("1 litre in cups"));
        assertNull(MoreAnswers.parse("5 apples kitne rupees"));
    }

    @Test public void tip() {
        assertEquals("INFO|more:tip:20:800", parsed("20% tip on 800"));
        assertEquals("INFO|more:tip:20:800", parsed("20 percent tip on 800"));
        assertEquals("INFO|more:tip:15:1200", parsed("what's a 15% tip on 1200"));
        assertEquals("INFO|more:tip:10:650", parsed("tip on 650 at 10 percent"));
        assertEquals("INFO|more:tip::800", parsed("how much should i tip on 800"));
        assertEquals("INFO|more:tip:20:800", parsed("800 pe 20 percent tip kitna hoga"));
        assertEquals("INFO|more:tip:10:500", parsed("500 ki 10 percent tip entha"));
        assertEquals("A 20 percent tip on 800 is 160, Boss. That makes 960 in all.", MoreAnswers.answer("more:tip:20:800", TODAY));
        assertEquals("A 15 percent tip on 1,234 is 185.1, Boss. That makes 1,419.1 in all.", MoreAnswers.answer("more:tip:15:1234", TODAY));
        assertEquals("On 800, a 10 percent tip is 80, 15 percent is 120 and 20 percent is 160, Boss.", MoreAnswers.answer("more:tip::800", TODAY));
        // "15 percent of 2400" stays plain maths.
        assertEquals("CALCULATE", VoiceCommand.parse("what is 15 percent of 2400").type.name());
    }

    @Test public void splitTheBill() {
        String[] said = {"split 1500 between 4 people", "split 1500 among 4", "divide 1500 between 4 people", "split the bill of 1500 between 4 people",
                "1500 split 4 ways", "split 1500 4 ways", "1500 ko 4 logon mein baanto", "1500 4 logon mein kitna aayega", "1500 ni 4 mandiki panchu", "1500 4 mandiki entha"};
        for (String s : said) assertEquals(s, "INFO|more:split:1500:4", parsed(s));
        assertEquals("1,500 split 4 ways is 375 each, Boss.", MoreAnswers.answer("more:split:1500:4", TODAY));
        assertEquals("1,000 split 3 ways is 333.33 each, Boss.", MoreAnswers.answer("more:split:1000:3", TODAY));
        assertNull(MoreAnswers.parse("split 1500 between 1 people"));
        assertNull(MoreAnswers.parse("split screen"));
        assertEquals("PHONE_ACTION", VoiceCommand.parse("split screen").type.name());
        assertEquals("CALCULATE", VoiceCommand.parse("1500 divided by 4").type.name());
    }

    @Test public void ageFromBirth() {
        assertEquals("INFO|more:age:1995", parsed("how old am i if i was born in 1995"));
        assertEquals("INFO|more:age:1995", parsed("if i was born in 1995 how old am i"));
        assertEquals("INFO|more:age:1995", parsed("how old is someone born in 1995"));
        assertEquals("INFO|more:age:1995-08-15", parsed("how old would i be if i was born on 15 august 1995"));
        assertEquals("INFO|more:age:1995", parsed("1995 mein paida hua to meri umar kitni hai"));
        assertEquals("INFO|more:age:1995", parsed("meri umar kitni hai agar main 1995 mein paida hua tha"));
        assertEquals("INFO|more:age:1995", parsed("1995 lo puttanu naa vayasu entha"));
        assertEquals("INFO|more:age:1995", parsed("naa vayasu entha nenu 1995 lo puttanu"));
        assertEquals("Born in 1995, you turn 31 this year, Boss. So 31 if your birthday has passed, 30 if not.", MoreAnswers.answer("more:age:1995", TODAY));
        assertEquals("Born on 15 August 1995, you're 31 years old, Boss. Your next birthday is in 245 days.", MoreAnswers.answer("more:age:1995-08-15", TODAY));
        assertEquals("Born on 13 December 2000, you're 26 today. Happy birthday, Boss!", MoreAnswers.answer("more:age:2000-12-13", TODAY));
        assertTrue(MoreAnswers.answer("more:age:2030", TODAY).contains("hasn't come"));
        assertEquals("UNKNOWN", VoiceCommand.parse("how old are you").type.name());
    }

    @Test public void daysSince() {
        assertEquals("INFO|more:since:01-01", parsed("how many days since 1 january"));
        assertEquals("INFO|more:since:01-01", parsed("how many days since january 1"));
        assertEquals("INFO|more:since:08-15", parsed("how many days ago was 15 august"));
        assertEquals("INFO|more:since:2020-01-01", parsed("how many days has it been since 1 january 2020"));
        assertEquals("INFO|more:since:01-01", parsed("1 january se kitne din hue"));
        assertEquals("INFO|more:since:08-15", parsed("15 august nundi enni rojulu ayyindi"));
        assertEquals("It's been 346 days since 1 January, Boss. That's 49 weeks and 3 days.", MoreAnswers.answer("more:since:01-01", TODAY));
        assertEquals("It's been 353 days since 25 December 2025, Boss. That's 50 weeks and 3 days.", MoreAnswers.answer("more:since:12-25", TODAY));
        assertEquals("That's today, Boss.", MoreAnswers.answer("more:since:12-13", TODAY));
        assertNull(MoreAnswers.parse("how long since my last call"));
        assertEquals("DAYS_UNTIL", VoiceCommand.parse("days until christmas").type.name());
    }

    @Test public void calendarAnswers() {
        assertEquals("INFO|more:yearleft", parsed("how many days are left in this year"));
        assertEquals("INFO|more:yearleft", parsed("is saal khatam hone mein kitne din bache hain"));
        assertEquals("INFO|more:yearleft", parsed("ee samvatsaram inka enni rojulu unnayi"));
        assertEquals("INFO|more:monthleft", parsed("how many days left in this month"));
        assertEquals("INFO|more:dayofyear", parsed("what day of the year is it"));
        assertEquals("INFO|more:week", parsed("what week number is it"));
        assertEquals("18 days are left in 2026 after today, Boss.", MoreAnswers.answer("more:yearleft", TODAY));
        assertEquals("Today is the last day of 2026, Boss.", MoreAnswers.answer("more:yearleft", LocalDate.of(2026, 12, 31)));
        assertEquals("18 days are left in December after today, Boss.", MoreAnswers.answer("more:monthleft", TODAY));
        assertEquals("Today is day 347 of 2026, Boss. 18 to go.", MoreAnswers.answer("more:dayofyear", TODAY));
        assertEquals("It's week 50 of the year, Boss.", MoreAnswers.answer("more:week", TODAY));
    }

    @Test public void wiredIntoEverydayAndJobs() throws Exception {
        String root = "src/main/java/com/growthos/jarvis/";
        java.nio.file.Path base = java.nio.file.Paths.get(root).toFile().exists() ? java.nio.file.Paths.get(root) : java.nio.file.Paths.get("android/app/" + root);
        assertTrue(new String(java.nio.file.Files.readAllBytes(base.resolve("Everyday.java"))).contains("MoreAnswers.parse(t)"));
        assertTrue(new String(java.nio.file.Files.readAllBytes(base.resolve("EverydayJobs.java"))).contains("MoreAnswers.answer("));
        assertEquals("Sorry Boss, I couldn't work that out.", MoreAnswers.answer("more:split:abc:4", TODAY));
    }
}
