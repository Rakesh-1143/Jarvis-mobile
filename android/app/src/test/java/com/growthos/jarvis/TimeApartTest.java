package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import org.junit.Test;

/** Two clocks at once: time differences, a time there or here, day or night there. */
public class TimeApartTest {
    private static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");
    /** Thursday 31 December 2026, 8:15 in the morning in India. */
    private static final Instant NOW = Instant.parse("2026-12-31T02:45:00Z"), SUMMER = Instant.parse("2026-07-01T02:45:00Z");

    private static String p(String t) { VoiceCommand c = VoiceCommand.parse(t); return TimeApart.JOB.equals(c.target) ? c.message : c.type + "|" + c.target; }
    private static void reads(String... pairs) { for (int i = 0; i < pairs.length; i += 2) assertEquals(pairs[i], pairs[i + 1], p(pairs[i])); }
    private static void says(String... pairs) { for (int i = 0; i < pairs.length; i += 2) assertEquals(pairs[i], pairs[i + 1], TimeApart.answer(p(pairs[i]), NOW, INDIA)); }

    @Test public void howFarApart() {
        reads("what's the time difference between india and london", "gap|india|london", "time difference between new york and hyderabad", "gap|new york|hyderabad", "how many hours is london behind india", "gap|london|india",
                "how far behind is london", "gap|london|", "is london 5 hours behind india", "gap|london|india", "india aur dubai ka time difference kya hai", "gap|india|dubai", "india ki london ki time difference entha", "gap|india|london");
        says("what's the time difference between india and london", "London is 5 hours 30 minutes behind India, Boss. It's 2:45 AM there now.",
                "what is the time difference with dubai", "Dubai is 1 hour 30 minutes behind you, Boss. It's 6:45 AM there now.",
                "how many hours ahead is tokyo", "Tokyo is 3 hours 30 minutes ahead of you, Boss. It's 11:45 AM there now.",
                "time difference between india and america", "New York is 10 hours 30 minutes behind India, Boss. It's 9:45 PM there now.",
                "time difference between london and tokyo", "London is 9 hours behind Tokyo, Boss. It's 2:45 AM there now.",
                "time difference between hyderabad and delhi", "Boss, Hyderabad and Delhi have the same time.");
        assertEquals("London is 4 hours 30 minutes behind India, Boss. It's 3:45 AM there now.", TimeApart.answer("gap|london|india", SUMMER, INDIA)); // the clocks there are changed in summer
    }

    @Test public void aTimeThereOrHere() {
        reads("what time will it be in london at 5 pm", "at|17:00||london", "when it's 5 pm here what time is it in new york", "at|17:00||new york", "if it's 9 am in new york what time is it here", "at|09:00|new york|",
                "if it is 6 in the evening in london what time is it in india", "at|18:00|london|india", "convert 5 pm london time to indian time", "at|17:00|london|india", "5 pm est in ist", "at|17:00|est|ist",
                "what time is 8 pm india in singapore", "at|20:00|india|singapore", "what time is 7 pm in dubai in india", "at|19:00|dubai|india", "what is 5 pm london time", "at|17:00|london|", "what time is 5 pm in london", "at|17:00||london",
                "india mein shaam 5 baje to london mein kitne baje", "at|17:00|india|london", "london lo udayam 9 ayithe india lo time entha", "at|09:00|london|india", "what time will it be in dubai at noon", "at|12:00||dubai");
        says("what time will it be in london at 5 pm", "When it's 5:00 PM here, it's 11:30 AM in London, Boss.",
                "5 pm est in ist", "When it's 5:00 PM in New York, it's 3:30 AM the next day in India, Boss.",
                "when it's 6 am here what time is it in new york", "When it's 6:00 AM here, it's 7:30 PM the day before in New York, Boss.",
                "what time will it be in dubai at 5", "When it's 5:00 PM here, it's 3:30 PM in Dubai, Boss.", // the next 5 o'clock
                "what time will it be in dubai at 9", "When it's 9:00 AM here, it's 7:30 AM in Dubai, Boss.");
    }

    @Test public void dayOrNightThere() {
        reads("is it day or night in new york", "part|new york|", "is it morning in london", "part|london|morning", "what day is it in tokyo", "day|tokyo", "what's the date in new york", "day|new york", "which time zone is london in", "zone|london", "what is my time zone", "zone|");
        says("is it day or night in new york", "Boss, it's night in New York: 9:45 PM on Wednesday.", "is it night in new york", "Yes Boss, it's 9:45 PM in New York, Wednesday.", "is it morning in tokyo", "Yes Boss, it's 11:45 AM in Tokyo, Thursday.",
                "is it night in dubai", "No Boss, it's 6:45 AM in Dubai, Thursday morning.", "what day is it in new york", "Boss, it's Wednesday, 30 December in New York, and 9:45 PM there.",
                "what time zone is india in", "Boss, India is on India Standard Time, 5 hours 30 minutes ahead of UTC.", "what is my time zone", "Boss, your phone is on India Standard Time, 5 hours 30 minutes ahead of UTC.");
    }

    @Test public void moreWaysToAskTheTimeThere() {
        reads("london time entha", "WORLD_TIME|london", "america time kya hai", "WORLD_TIME|america", "what is utc time", "WORLD_TIME|utc", "what time is it in london", "WORLD_TIME|london", "time in chicago and london", "WORLD_TIME|chicago and london");
        assertEquals("In Chicago it's 8:45 PM, and in London it's 2:45 AM.", WorldClock.say("chicago and london", NOW, INDIA));
        assertEquals("In New York it's 9:45 PM, and in Los Angeles 6:45 PM, Wednesday.", WorldClock.say("america", NOW, INDIA));
        assertEquals("In Sydney it's 1:45 PM, and in Perth 10:45 AM, Thursday.", WorldClock.say("australia", NOW, INDIA));
    }

    private static String then(String first, String t) {
        VoiceCommand last = VoiceCommand.parse(first);
        java.util.List<VoiceCommand> n = ThenThat.next(last, first, t, VoiceCommand.parse(t), "");
        return n == null ? "-" : TimeApart.JOB.equals(n.get(0).target) ? n.get(0).message : n.get(0).type + " " + n.get(0).target;
    }

    @Test public void thenAnotherPlaceOrHour() {
        assertEquals("gap|dubai|india", then("what's the time difference between india and london", "and dubai"));
        assertEquals("gap|new york|", then("how far behind is london", "what about new york"));
        assertEquals("at|17:00||tokyo", then("what time will it be in london at 5 pm", "and in tokyo"));
        assertEquals("at|18:00||london", then("what time will it be in london at 5 pm", "and at 6 pm"));
        assertEquals("at|09:00|new york|", then("if it's 9 am in london what time is it here", "and new york"));
        assertEquals("part|tokyo|night", then("is it night in new york", "tokyo lo"));
        assertEquals("-", then("what's the time difference between india and london", "thanks"));
        assertEquals("-", then("what's the time difference between india and london", "call amma"));
    }

    @Test public void otherSentencesStay() {
        for (String t : new String[]{"remind me at 5 pm london time", "meeting at 5 pm est", "what's the difference between india and pakistan", "how many hours from india to london", "is india ahead of australia in the rankings", "how much time from india to london",
                "wake time", "which day is christmas", "what time is it", "good night", "i'm going to london at 5 pm", "book a flight to dubai at 5 pm", "message ravi that it's 5 pm in london", "is the bank open now", "set an alarm for 5 pm", "what time is the match in london"})
            assertNull(t, TimeApart.parse(t, VoiceCommand.Type.UNKNOWN));
        assertNull(WorldClock.zone("wake"));
        assertEquals(0, new ArrayList<>(MultiTask.parts("what's the time difference between india and london")).size());
    }
}
