package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;

/** Everyday commands that failed when said to the whole app: {@link Reword12}, {@link AfterThat} and the two-step questions. */
public class EverydayCommandsTest {

    private static final String[][] SAID = {
            // did the wrong thing
            {"send message to priya good night", "SEND_MESSAGE:priya:good night"},
            {"send whatsapp message to priya good morning", "SEND_MESSAGE:priya:good morning"},
            {"send whatsapp to ravi good afternoon", "SEND_MESSAGE:ravi:good afternoon"},
            {"rahul ko sms bhejo ki kal milte hain", "SMS:rahul:kal milte hain"},
            {"ravi ki sms pampu nenu driving lo unna ani", "SMS:ravi:nenu driving lo unna"},
            {"phone ettaku", "CANCEL::"},
            {"call kattey", "CALL_CONTROL:end:"},
            {"message pettu", "SEND_MESSAGE:someone:"},
            {"last missed call ko call karo", "CALL_BACK::"},
            {"daggara lo petrol bunk", "MAP_SEARCH:petrol bunk:"},
            // calls
            {"raviki call cheyyi", "CALL:ravi:"},
            {"ravi gariki call cheyyi", "CALL:ravi:"},
            {"nannagariki call cheyyi", "CALL:nanna:"},
            {"lucky ki okasari call cheyyi", "CALL:lucky:"},
            {"akka ki phone cheyyava", "CALL:akka:"},
            {"papa ko phone milana", "CALL:papa:"},
            {"phone laga ravi ko", "CALL:ravi:"},
            {"రవికి ఫోన్ చేయి", "CALL:ravi:"},
            // messages
            {"ravi ki hi cheppu", "SEND_MESSAGE:ravi:hi"},
            {"raviki whatsapp lo hi pettu", "SEND_MESSAGE:ravi:hi"},
            {"raviki message chey 10 minutes lo vasta ani", "SEND_MESSAGE:ravi:10 minutes lo vasta"},
            {"amma ki cheppu nenu late ga vastanu", "SEND_MESSAGE:amma:nenu late ga vastanu"},
            {"ravi ni adugu ekkada unnav ani", "SEND_MESSAGE:ravi:ekkada unnav"},
            {"inform priya i am on leave today", "SEND_MESSAGE:priya:i am on leave today"},
            // money is never sent, whatever the words
            {"ravi ko 500 bhejo", "MONEY:ravi:500"},
            {"raviki 500 rupayalu pampinchu", "MONEY:ravi:500"},
            {"ravi ko paanch sau rupaye bhejo", "MONEY:ravi:"},
            // alarms
            {"mujhe subah 6 baje jagao", "ALARM:06:00:"},
            {"mujhe 6 30 pe jagao", "ALARM:06:30:"},
            {"kal mujhe 7 baje utha dena", "ALARM:07:00:"},
            {"nannu 7 gantalaku lepandi", "ALARM:07:00:"},
            {"repu udayam 5 30 ki lepu", "ALARM:05:30:"},
            {"repu 6 ki alarm pettava", "ALARM:06:00:"},
            {"7 baje ka alarm band karo", "ALARM_CONTROL:cancel:07:00:"},
            // phone and questions
            {"volume koncham taggichu", "VOLUME:down:"},
            {"screen brightness kam karo", "BRIGHTNESS:down:"},
            {"phone ki charge entha undi", "BATTERY::"},
            {"2000 mein 15 percent kitna", "CALCULATE::15 percent of 2000"},
            {"entha time ayyindi", "TIME::"},
            {"airport ki vellali", "NAVIGATE:airport:"},
            {"intiki teesukellu", "NAVIGATE:home:"},
    };

    private static String shown(VoiceCommand c) { return c.type + ":" + c.target + ":" + c.message; }

    @Test public void eachSentenceIsReadAsMeant() {
        List<String> wrong = new ArrayList<>();
        for (String[] s : SAID) {
            VoiceCommand c = VoiceCommand.parse(s[0]);
            if (!shown(c).toLowerCase().equals(s[1].toLowerCase())) wrong.add(s[0] + " => " + shown(c) + " (want " + s[1] + ")");
        }
        assertEquals(String.join("\n", wrong), 0, wrong.size());
    }

    @Test public void locationIsSharedNotTyped() {
        VoiceCommand c = VoiceCommand.parse("amma ki na location pampu");
        assertEquals(VoiceCommand.parse("send my location to amma").type, c.type);
        assertNotEquals("na location", c.message);
    }

    @Test public void aMessageWithATimeIsSentThen() {
        for (String s : new String[]{"ravi ki saayantram 6 ki message pampu gym ki vastava ani", "tomorrow at 9 am send ravi good morning", "kal subah 8 baje ravi ko good morning bhejo"})
            assertEquals(s, VoiceCommand.Type.SEND_LATER, VoiceCommand.parse(s).type);
        VoiceCommand c = VoiceCommand.parse("ravi ki saayantram 6 ki message pampu gym ki vastava ani");
        assertEquals("ravi", c.target);
        assertEquals("gym ki vastava", c.message);
        assertTrue(c.when, c.when.endsWith("18:00"));
    }

    @Test public void aDateInTheMonthIsThatDay() {
        LocalDate d = LocalDate.of(2026, 12, 23);
        assertEquals("remind me on 28 december at 10 am to pay rent", Reword12.onDate("remind me on 28th at 10 am to pay rent", d));
        assertEquals("remind me on 1 january to pay rent", Reword12.onDate("remind me to pay rent on 1st", d));
        assertEquals("remind me on 23 december to call", Reword12.onDate("remind me on the 23rd to call", d));
        assertEquals("remind me on 31 march to pay", Reword12.onDate("remind me on 31st to pay", LocalDate.of(2027, 2, 3)));
        assertNull(Reword12.onDate("remind me on 45th to pay", d));
    }

    @Test public void remindersInTelugu() {
        assertEquals("REMINDER_PLAN:tomorrow 09:00:meeting", shown(VoiceCommand.parse("naku repu 9 ki meeting gurthu cheyyi")));
        assertEquals("REMINDER_PLAN:daily 21:00:tablet", shown(VoiceCommand.parse("rojoo raatri 9 ki tablet gurthu cheyyi")));
    }

    @Test public void wordsForMeOrNobodyAreNoContact() {
        for (String s : new String[]{"naku cheppu weather", "naku hi cheppu", "naaku oka joke cheppu", "mujhe cheppu time", "sab ko happy diwali bhejo", "andariki happy new year message pettu"})
            assertNotEquals(s, VoiceCommand.Type.SEND_MESSAGE, VoiceCommand.parse(s).type);
    }

    @Test public void twoAlarmsInOneSentence() {
        assertEquals(Arrays.asList("set an alarm for 6 am", "set an alarm for 7 am"), MultiTask.parts("alarm at 6 am and 7 am"));
        assertEquals(Arrays.asList("set an alarm for 6 am", "set an alarm for 6 30 am"), MultiTask.parts("set alarm for 6 and 6 30 am"));
        assertEquals(Arrays.asList("set an alarm for 6 am", "set an alarm for 7 am"), MultiTask.parts("subah 6 aur 7 baje ka alarm lagao"));
    }

    @Test public void aReminderAnsweredInTwoParts() {
        assertEquals("remind me to buy milk", AskMissing.complete(AskMissing.Kind.REMINDER, "remind me", "buy milk"));
        assertEquals(AskMissing.Kind.REMINDER_WHEN, AskMissing.bare("remind me to buy milk"));
        assertEquals("remind me tomorrow at 9", AskMissing.complete(AskMissing.Kind.REMINDER, "naku gurthu cheyyi", "repu 9 ki"));
        assertEquals("remind me at 6 pm", AskMissing.complete(AskMissing.Kind.REMINDER, "remind me", "at 6 pm"));
        assertEquals(AskMissing.Kind.REMINDER_WHEN, AskMissing.bare("nanna ki call cheyyali gurthu cheyyi"));
        assertEquals(AskMissing.Kind.ALARM, AskMissing.bare("wake me up tomorrow"));
    }

    // ---------- right after something was done ----------

    private static VoiceCommand after(String first, String then, String spoken) {
        return AfterThat.next(VoiceCommand.parse(first), first, then, VoiceCommand.parse(then), spoken);
    }

    private static void check(String first, String then, String want) {
        VoiceCommand c = after(first, then, "");
        assertEquals(first + " / " + then, want, c == null ? null : shown(c));
    }

    @Test public void shortWordsMeanTheLastThing() {
        check("torch on", "band karo", "TORCH:off:");
        check("torch on", "aarpey", "TORCH:off:");
        check("turn on wifi", "off cheyyi", "TOGGLE:wifi:off");
        check("volume up", "aur badhao", "VOLUME:up:");
        check("brightness down", "aur kam", "BRIGHTNESS:down:");
        check("open youtube", "close", "CLOSE_APP:youtube:");
        check("set an alarm for 6 am", "adi teesey", "ALARM_CONTROL:cancel:06:00:");
        check("set an alarm for 6 am", "cancel that alarm", "ALARM_CONTROL:cancel:06:00:");
        check("set timer for 5 minutes", "cancel", "ALARM_CONTROL:timer:");
        check("play naatu naatu", "stop", "MEDIA:pause:");
        check("what time is it in dubai", "what about london", "WORLD_TIME:london:");
        check("what's the weather", "aur kal", shown(VoiceCommand.parse("weather tomorrow")));
        check("add milk to shopping list", "bread kuda", "LIST_ADD:shopping:bread");
        // nothing to change: read as before
        check("volume up", "stop", null);
        check("set an alarm for 6 am", "stop", null);
        check("open youtube", "stop", null);
    }

    @Test public void theSameMessageGoesToTheOtherPerson() {
        for (String s : new String[]{"send the same to priya", "also to priya", "priya ko bhi bhejo", "priya ki kuda pampu"})
            check("message ravi saying i am late", s, "SEND_MESSAGE:priya:i am late");
        check("message ravi saying i am late", "priya ko bhi call karo", "CALL:priya:");
    }

    @Test public void talkIsNoPlaceAndNoShopping() {
        for (String s : new String[]{"also call ravi", "and thanks", "me too"}) check("add milk to shopping list", s, null);
        check("what's the weather", "what about you", null);
    }

    @Test public void sumsGoOnFromTheAnswer() {
        assertEquals("50 times 2", after("what is 20 plus 30", "times 2", "Boss, that's 50.").message);
        assertEquals("1200000 divided by 4", after("1 lakh into 12", "divide that by 4", "Boss, that's 1,200,000.").message);
        assertNull(after("what is 20 plus 30", "times 2", "Boss, I couldn't work that out."));
    }

    @Test public void anotherNameAtTheCallQuestion() {
        assertEquals("rahul", AfterThat.otherCall(Arrays.asList("no call rahul"), "Ravi").target);
        assertEquals("priya", AfterThat.otherCall(Arrays.asList("nahi priya ko call karo"), "Ravi").target);
        for (String no : new String[]{"no", "no don't call", "mat karo", "call ravi", "", "nahi yaar", "no don't call him"})
            assertNull(no, AfterThat.otherCall(Arrays.asList(no), "Ravi"));
        assertFalse(VoiceCommand.isYes("no call rahul"));
    }
}
