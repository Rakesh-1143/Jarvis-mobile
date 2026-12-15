package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import java.util.Arrays;
import java.util.List;
import org.junit.Test;

/** Round 11: Jarvis understands misheard command words and close names more often, and never guesses between two people. */
public class RoundElevenAccuracyTest {
    private static VoiceCommand p(String s) { return VoiceCommand.parse(s); }

    @Test public void misheardCommandWordsArePutRight() {
        assertEquals("06:00", p("said an alarm for 6").target);
        assertEquals(VoiceCommand.Type.ALARM, p("sat a alarm for 6 am").type);
        assertEquals("turn off the torch", HeardCleanup.tidy("turn of the torch"));
        assertEquals(VoiceCommand.Type.TORCH, p("turn of the torch").type);
        assertEquals("switch off the wifi", HeardCleanup.tidy("switch of the wifi"));
        assertEquals("turn the torch off", HeardCleanup.tidy("turn the torch of"));
        assertEquals(VoiceCommand.Type.CALL, p("cal amma").type);
        assertEquals("amma", p("cal amma").target);
        assertEquals(VoiceCommand.Type.REMINDER, p("remained me to call amma at 5").type);
        assertEquals(VoiceCommand.Type.VOLUME, p("volume app").type);
        assertEquals("up", p("volume app").target);
        VoiceCommand m = p("send message ravi saying hi");
        assertEquals(VoiceCommand.Type.SEND_MESSAGE, m.type);
        assertEquals("ravi", m.target);
        assertEquals("hi", m.message);
        assertEquals("ravi", p("phone karo ravi ko").target);
    }

    @Test public void ordinarySentencesAboutAlarmsKeepTheirWords() {
        assertEquals("fix the alarm", HeardCleanup.tidy("fix the alarm"));
        assertEquals("make the alarm louder", HeardCleanup.tidy("make the alarm louder"));
        assertEquals("keep timer running", HeardCleanup.tidy("keep timer running"));
        assertEquals("turn of events", HeardCleanup.tidy("turn of events"));
        assertEquals("07:00", p("make an alarm for 7").target);
        assertEquals(VoiceCommand.Type.TIMER, p("make a timer of 5 minutes").type);
        assertEquals("06:00", p("put an alarm for 6").target);
        assertEquals(VoiceCommand.Type.TIMER, p("create a timer for 3 minutes").type);
    }

    @Test public void messagesKeepTheirOwnWords() {
        assertEquals("send message to ravi saying turn of the light", HeardCleanup.tidy("send message to ravi saying turn of the light"));
        assertEquals("text amma said a lot", HeardCleanup.tidy("text amma said a lot"));
        assertEquals("what did he said about the alarm", HeardCleanup.tidy("what did he said about the alarm"));
    }

    @Test public void clockWordsForAlarms() {
        assertEquals("07:30", p("alarm for half 7").target);
        assertEquals("07:30", p("wake me up at half seven").target);
        assertEquals("06:00", p("alarm at six sharp").target);
        assertEquals("06:00", p("wake me up at sharp 6").target);
        assertEquals("06:30", p("set alarm for half past six").target); // unchanged
        assertEquals("set a timer for half an hour", HeardCleanup.tidy("set a timer for half an hour"));
        assertEquals("remind me in half an hour to stretch", HeardCleanup.tidy("remind me in half an hour to stretch"));
    }

    @Test public void spellingsOfIndianNamesSoundAlike() {
        List<String> names = Arrays.asList("Lakshmi", "Laxman", "Srinivas Rao", "Gaurav", "Ramesh Babu");
        assertEquals("Lakshmi", NameSuggest.similar("laxmi", names, 3).get(0));
        assertEquals("Srinivas Rao", NameSuggest.similar("shrinivas", names, 3).get(0));
        assertEquals("Gaurav", NameSuggest.similar("gorav", names, 3).get(0));
        assertEquals("Ramesh Babu", NameSuggest.similar("rameesh", names, 3).get(0));
        assertEquals("Ramesh Babu", NameSuggest.similar("too ramesh", names, 3).get(0));
    }

    @Test public void neverGuessesBetweenTwoPeople() {
        List<String> two = Arrays.asList("Ravi Kumar", "Ravi Teja");
        assertEquals(-1, NameSuggest.pick("ravi", two)); // was Ravi Kumar, silently
        assertEquals(1, NameSuggest.pick("teja", two));
        assertEquals(0, NameSuggest.pick("kumar", two));
        assertEquals(1, NameSuggest.pick("ravi kumar", Arrays.asList("Ravi", "Ravi Kumar"))); // was Ravi
        assertEquals(0, NameSuggest.pick("ravi", Arrays.asList("Ravi", "Ravi Kumar")));
        assertEquals(-1, NameSuggest.pick("not ravi kumar ravi teja", two));
    }

    @Test public void understandsMoreWaysOfPicking() {
        List<String> three = Arrays.asList("Ravi Kumar", "Ravindra", "Rajesh");
        assertEquals(2, NameSuggest.pick("the last one", three)); // was the first
        assertEquals(1, NameSuggest.pick("the middle one", three));
        assertEquals(0, NameSuggest.pick("pehla wala", three));
        assertEquals(1, NameSuggest.pick("doosra", three));
        assertEquals(2, NameSuggest.pick("teesra wala", three));
        assertEquals(1, NameSuggest.pick("no ravindra", three));
        assertEquals(2, NameSuggest.pick("no i mean rajesh", three));
        assertEquals(-1, NameSuggest.pick("no", three));
        assertEquals(-1, NameSuggest.pick("cancel", three));
        assertEquals(-1, NameSuggest.pick("the middle one", Arrays.asList("Ravi Kumar", "Ravi Teja")));
    }

    @Test public void indianEnglishWaysOfSettingAlarms() {
        assertEquals("06:00", p("put an alarm for 6").target);
        assertEquals("06:00", p("keep alarm at 6").target);
        assertEquals(VoiceCommand.Type.ALARM, p("alarm keep at 6 am").type);
        assertEquals(VoiceCommand.Type.ALARM, p("wake me up by 6 tomorrow").type);
        assertEquals("300", p("set a timer of 5 minutes").target);
        assertEquals("600", p("keep a timer for 10 minutes").target);
        assertEquals("put alarm on snooze", HeardCleanup.tidy("put alarm on snooze"));
    }

    @Test public void datesSaidInWords() {
        assertEquals("12-25", Dates.parse("twenty fifth december")[0]);
        assertEquals("08-15", Dates.parse("fifteenth of august")[0]);
        assertEquals("12-31", Dates.parse("the thirty first of december")[0]);
        assertEquals("12-25", Dates.parse("december twenty fifth")[0]);
        assertEquals("12-24", Dates.parse("christmas eve")[0]);
        assertEquals("03-21", Dates.find("amma's birthday is on the twenty first of march"));
        assertEquals(VoiceCommand.Type.DAYS_UNTIL, p("how many days until twenty fifth december").type);
    }

    @Test public void phoneNumbersReadOutInPairs() {
        assertEquals("9848012345", SpokenNumbers.phone("ninety eight four eight zero one two three four five"));
        assertEquals("9848012345", SpokenNumbers.phone("nine eight four eight zero twelve three four five"));
        assertEquals("+919848012345", SpokenNumbers.phone("plus nine one ninety eight four eight zero one two three four five"));
        assertEquals("100", SpokenNumbers.phone("one hundred"));
        assertEquals(null, SpokenNumbers.phone("twenty"));
        assertEquals(null, SpokenNumbers.phone("ravi"));
    }

    @Test public void moreEverydayWordings() {
        assertEquals("amma", p("ring up amma").target);
        assertEquals(VoiceCommand.Type.CALL, p("ring up amma").type);
        VoiceCommand m = p("shoot a message to ravi saying hi");
        assertEquals(VoiceCommand.Type.SEND_MESSAGE, m.type);
        assertEquals("hi", m.message);
        assertEquals("ravi", p("msg ravi saying hi").target);
        assertEquals("06:15", p("alarm for 6:15 tmrw").target);
        assertEquals("06:30", p("wake me up at 0630").target);
        assertEquals("remind me to pay 1500 for rent", HeardCleanup.tidy("remind me to pay 1500 for rent"));
        assertEquals("text ravi saying see you tmrw", HeardCleanup.tidy("text ravi saying see you tmrw"));
        assertEquals(VoiceCommand.Type.DATE, p("date today").type);
        assertEquals(VoiceCommand.Type.DATE, p("today's date").type);
    }
    @Test public void noFollowedByARefusedNameIsNotAPick() {
        List<String> two = Arrays.asList("Ravi Kumar", "Ravi Teja");
        assertEquals(-1, NameSuggest.pick("no not ravi kumar", two));
        assertEquals(-1, NameSuggest.pick("no don't call ravi kumar", two));
        assertEquals(-1, NameSuggest.pick("nahi ravi kumar ko mat karo", two));
        assertEquals(-1, NameSuggest.pick("no wait ravi kumar", two));
        assertEquals(1, NameSuggest.pick("no ravi teja", two));
        assertEquals(1, NameSuggest.pick("no I mean ravi teja", two));
    }
    @Test public void numberWordNamesAreNotShortCodes() {
        assertEquals(null, SpokenNumbers.phone("seven eleven"));
        assertEquals(null, SpokenNumbers.phone("twenty four seven"));
        assertEquals("100", SpokenNumbers.phone("one hundred"));
        assertEquals("9848012345", SpokenNumbers.phone("ninety eight four eight zero one two three four five"));
    }
    @Test public void buzzIsNotACall() {
        assertEquals("buzz my phone", HearMisheard.fix("buzz my phone"));
        assertEquals("call amma", HearMisheard.fix("ring up amma"));
    }
    @Test public void sendTextMessageNameSaying() {
        assertEquals("send text message to ravi saying hi", HearMisheard.fix("send text message ravi saying hi"));
        VoiceCommand m = p("send text message ravi saying hi");
        assertEquals(VoiceCommand.Type.SMS, m.type); // a "text message" is an SMS
        assertEquals("ravi", m.target);
        assertEquals("hi", m.message);
    }
    @Test public void ordinalWordsCountOnlyNextToAMonth() {
        assertEquals(null, Dates.find("the meeting is in march second week"));
        assertEquals(null, Dates.find("i may see you the first may i come"));
        assertEquals("12-25", Dates.find("her birthday is on twenty fifth december"));
        assertEquals("08-15", Dates.find("we leave on fifteenth august"));
        assertEquals("12-31", Dates.find("party on thirty first of december"));
        assertEquals("03-02", Dates.find("meeting on march the second"));
        assertEquals("05-01", Dates.find("holiday on first may"));
    }
}
