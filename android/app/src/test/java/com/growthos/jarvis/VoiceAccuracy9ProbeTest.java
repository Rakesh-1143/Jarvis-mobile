package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.Test;

/**
 * One message to several people named with commas ("message rahul, priya and amit I'm late"), a message whose words
 * start right after the name ("message rahul the bill is high", "tell priya the rent is 15,000"), and a part of the
 * day said alone as the answer to "When should I remind you, Boss?" ("evening", "tonight", "after lunch"), through
 * the same steps as {@link IndianPhrasingsProbeTest#route}.
 * <p>
 * Expectations are written as in {@link VoiceAccuracy4ProbeTest}.
 */
public class VoiceAccuracy9ProbeTest {

    static final String[][] SAID = {
            // several people, named with commas: one message to each (Recipients splits the names; it still asks first)
            {"message rahul, priya and amit I'm late", "SEND_MESSAGE:rahul and priya and amit"},
            {"message rahul, priya, amit i'm late", "SEND_MESSAGE:rahul and priya and amit"},
            {"tell mom, papa and didi i reached safely", "SEND_MESSAGE:mom and papa and didi"},
            {"text rahul, priya and amit the party is at 8", "SEND_MESSAGE:rahul and priya and amit"},
            {"whatsapp rohit, ravi and suresh good morning", "SEND_MESSAGE:rohit and ravi and suresh"},
            {"message rahul, priya, and amit see you soon", "SEND_MESSAGE:rahul and priya and amit"},
            {"tell papa, mummy and bhaiya dinner is ready", "SEND_MESSAGE:papa and mummy and bhaiya"},
            {"send a message to rahul, priya and amit saying i'm late", "SEND_MESSAGE:rahul and priya and amit"},
            {"message priya, amit and rohit the meeting is cancelled", "SEND_MESSAGE:priya and amit and rohit"},
            {"tell ravi, suresh and amit i will be late today", "SEND_MESSAGE:ravi and suresh and amit"},
            {"text mom, didi and bhaiya happy diwali", "SEND_MESSAGE:mom and didi and bhaiya"},
            {"whatsapp papa, mom and didi i got the job", "SEND_MESSAGE:papa and mom and didi"},
            {"message rahul, priya and amit that the match is at 6", "SEND_MESSAGE:rahul and priya and amit"},
            {"tell rahul, priya and amit to call me", "SEND_MESSAGE:rahul and priya and amit"},
            {"message priya, rahul and amit happy new year", "SEND_MESSAGE:priya and rahul and amit"},
            {"text rohit, amit, ravi i am waiting outside", "SEND_MESSAGE:rohit and amit and ravi"},
            {"jarvis message rahul, priya and amit i'm late", "SEND_MESSAGE:rahul and priya and amit"},
            {"please tell mom, papa and didi i will call tonight", "SEND_MESSAGE:mom and papa and didi"},
            {"message rahul , priya and amit good night", "SEND_MESSAGE:rahul and priya and amit"},
            {"message rahul, priya and amit, i'm late", "SEND_MESSAGE:rahul and priya and amit"},
            {"tell rahul, priya and amit the bill is 4,500", "SEND_MESSAGE:rahul and priya and amit"},
            {"text papa, mummy and didi, the train is late", "SEND_MESSAGE:papa and mummy and didi"},
            // the name is a contact and the rest reads as a sentence: split right after the name, every word kept
            {"message rahul the bill is high", "SEND_MESSAGE:rahul"},
            {"tell priya the rent is 15,000", "SEND_MESSAGE:priya"},
            {"message amit the car is ready", "SEND_MESSAGE:amit"},
            {"tell rohit the meeting is at 4", "SEND_MESSAGE:rohit"},
            {"text mom the food was great", "SEND_MESSAGE:mom"},
            {"message papa the electricity bill is 2,300", "SEND_MESSAGE:papa"},
            {"tell didi the train is late", "SEND_MESSAGE:didi"},
            {"whatsapp ravi the match starts at 7", "SEND_MESSAGE:ravi"},
            {"message suresh the office is closed tomorrow", "SEND_MESSAGE:suresh"},
            {"tell bhaiya the parcel has arrived", "SEND_MESSAGE:bhaiya"},
            {"message priya the movie was amazing", "SEND_MESSAGE:priya"},
            {"tell mummy the gas cylinder is empty", "SEND_MESSAGE:mummy"},
            {"text amit the shop is closed", "SEND_MESSAGE:amit"},
            {"message rahul my phone is dead", "SEND_MESSAGE:rahul"},
            {"tell priya your parcel is here", "SEND_MESSAGE:priya"},
            {"message rohit this is urgent", "SEND_MESSAGE:rohit"},
            {"tell papa it is raining here", "SEND_MESSAGE:papa"},
            {"message amit our flight is delayed", "SEND_MESSAGE:amit"},
            {"tell ravi the price is 45,000", "SEND_MESSAGE:ravi"},
            {"message mom dinner was good", "SEND_MESSAGE:mom"},
            {"tell suresh traffic is very bad", "SEND_MESSAGE:suresh"},
            {"message priya everything is fine", "SEND_MESSAGE:priya"},
            {"text didi the kids are asleep", "SEND_MESSAGE:didi"},
            {"message bhaiya the rent is due on friday", "SEND_MESSAGE:bhaiya"},
            {"tell amit the bill is 1,200 rupees", "SEND_MESSAGE:amit"},
            {"message ravi the cake is ready", "SEND_MESSAGE:ravi"},
            {"tell mom the doctor said rest", "SEND_MESSAGE:mom"},
            {"whatsapp rahul the rent is 15,000 this month", "SEND_MESSAGE:rahul"},
            {"tell rahul the bill is too high", "SEND_MESSAGE:rahul"},
            {"message papa the car needs service", "SEND_MESSAGE:papa"},
    };

    /** {what was said first, the answer to "When should I remind you, Boss?", the reminder set (type:target)}. */
    static final String[][] ANSWERS = {
            {"remind me to buy milk", "evening", "REMINDER:18:00"},
            {"remind me to buy milk", "tonight", "REMINDER:21:00"},
            {"remind me to buy milk", "after lunch", "REMINDER:14:00"},
            {"remind me to buy milk", "morning", "REMINDER:08:00"},
            {"remind me to call mom", "in the evening", "REMINDER:18:00"},
            {"remind me to call mom", "in the morning", "REMINDER:08:00"},
            {"remind me to pay the bill", "night", "REMINDER:21:00"},
            {"remind me to pay the bill", "afternoon", "REMINDER:15:00"},
            {"remind me to pay the bill", "in the afternoon", "REMINDER:15:00"},
            {"set a reminder to water the plants", "evening please", "REMINDER:18:00"},
            {"set a reminder to water the plants", "Tonight.", "REMINDER:21:00"},
            {"don't let me forget to buy eggs", "after lunch boss", "REMINDER:14:00"},
            {"remind me about the meeting", "this evening", "REMINDER:18:00"},
            {"remind me about the meeting", "at night", "REMINDER:21:00"},
            {"mujhe yaad dilana ki doodh lana hai", "shaam ko", "REMINDER:18:00"},
            {"mujhe yaad dilana ki doodh lana hai", "raat ko", "REMINDER:21:00"},
            {"doodh lana hai yaad dila dena", "subah", "REMINDER:08:00"},
            {"doodh lana hai yaad dila dena", "lunch ke baad", "REMINDER:14:00"},
            {"yaad dilana ki dawai leni hai", "aaj raat", "REMINDER:21:00"},
            {"yaad dilana ki dawai leni hai", "shaam", "REMINDER:18:00"},
            {"remind me to take my medicine", "tomorrow evening", "REMINDER_PLAN:tomorrow 18:00"},
            {"remind me to take my medicine", "tomorrow morning", "REMINDER_PLAN:tomorrow 08:00"},
            {"remind me to take my medicine", "tomorrow night", "REMINDER_PLAN:tomorrow 21:00"},
            {"remind me to call papa", "kal shaam", "REMINDER_PLAN:tomorrow 18:00"},
            {"remind me to call papa", "kal subah", "REMINDER_PLAN:tomorrow 08:00"},
            {"remind me to book the tickets", "after lunch please", "REMINDER:14:00"},
    };

    static List<String> wrong() {
        List<String> wrong = new ArrayList<>();
        for (String[] s : SAID) {
            if (VoiceAccuracy4ProbeTest.fits(s[0], s[1])) continue;
            wrong.add(s[0] + "  =>  " + IndianPhrasingsProbeTest.shown(IndianPhrasingsProbeTest.route(s[0])) + "   (want " + s[1] + ")");
        }
        for (String[] a : ANSWERS) {
            String got = reminder(a[0], a[1]);
            if (!a[2].equals(got)) wrong.add(a[0] + " / " + a[1] + "  =>  " + got + "   (want " + a[2] + ")");
        }
        return wrong;
    }

    /** As Conversation.askMissing: the question is asked only for a reminder without its time; the answer finishes it. */
    private static String reminder(String said, String answer) {
        if (AskMissing.bare(said) != AskMissing.Kind.REMINDER_WHEN) return "NOT ASKED";
        if (ListenRecovery.endsFollowUp(answer)) return "ENDED";
        String whole = AskMissing.complete(AskMissing.Kind.REMINDER_WHEN, said, answer);
        if (whole == null) return "NOTHING SET";
        VoiceCommand c = VoiceCommand.parse(whole);
        String what = AskMissing.what(said.toLowerCase(java.util.Locale.ROOT))[1];
        if (!c.message.trim().equals(what)) return c.type + ":" + c.target + " with other words \"" + c.message + "\"";
        return c.type + ":" + c.target;
    }

    @Test
    public void everyPhrasingLandsOnTheRightCommand() {
        assertTrue("at least 60 phrasings", SAID.length + ANSWERS.length >= 60);
        List<String> wrong = wrong();
        assertEquals(wrong.size() + " of " + (SAID.length + ANSWERS.length) + " wrong:\n" + String.join("\n", wrong), 0, wrong.size());
    }

    /** Every name is its own recipient, the message words stay exactly as said, and sending still asks first. */
    @Test
    public void severalNamesEachGetTheExactWords() {
        String[][] cases = {
                {"message rahul, priya and amit I'm late", "rahul|priya|amit", "i'm late"},
                {"message rahul, priya, amit i'm late", "rahul|priya|amit", "i'm late"},
                {"tell rahul, priya and amit the bill is 4,500", "rahul|priya|amit", "the bill is 4,500"},
                {"tell rahul, priya and amit to call me", "rahul|priya|amit", "please call me"},
                {"send a message to rahul, priya and amit saying i'm late", "rahul|priya|amit", "i'm late"},
                {"text papa, mummy and didi, the train is late", "papa|mummy|didi", "the train is late"},
        };
        for (String[] c : cases) {
            List<VoiceCommand> got = IndianPhrasingsProbeTest.route(c[0]);
            assertEquals(c[0], 1, got.size());
            assertEquals(c[0], VoiceCommand.Type.SEND_MESSAGE, got.get(0).type);
            assertEquals(c[0], Arrays.asList(c[1].split("\\|")), Recipients.split(got.get(0).target));
            assertEquals(c[0], c[2], got.get(0).message);
        }
        // Two names with a comma could be a name and the start of the words ("tell mom, dad is here"): not read as a list.
        assertTrue(Recipients.split(VoiceCommand.parse("tell mom, dad is here").target).size() < 2);
        // A message still asks first.
        assertTrue(AgentRules.sensitive("send a message to rahul"));
    }

    /** "message rahul the bill is high": the name ends where the contact's name ends; every word of the message is kept. */
    @Test
    public void theWordsStartRightAfterTheContactsName() {
        String[][] words = {
                {"message rahul the bill is high", "the bill is high"},
                {"tell priya the rent is 15,000", "the rent is 15,000"},
                {"message papa the electricity bill is 2,300", "the electricity bill is 2,300"},
                {"tell ravi the price is 45,000", "the price is 45,000"},
                {"message rahul my phone is dead", "my phone is dead"},
                {"tell papa it is raining here", "it is raining here"},
                {"tell amit the bill is 1,200 rupees", "the bill is 1,200 rupees"},
        };
        for (String[] w : words) {
            List<VoiceCommand> got = IndianPhrasingsProbeTest.route(w[0]);
            assertEquals(w[0], 1, got.size());
            assertEquals(w[0], VoiceCommand.Type.SEND_MESSAGE, got.get(0).type);
            assertEquals(w[0], w[1], got.get(0).message);
            // Without the contacts too (no contacts permission, or the name saved longer): the sentence says where the name ends.
            VoiceCommand alone = VoiceCommand.parse(w[0]);
            assertEquals(w[0], VoiceCommand.Type.SEND_MESSAGE, alone.type);
            assertEquals(w[0], w[1], alone.message);
        }
        // "was" is no "as" ("dinner was good" is never split into "dinner w" and "good").
        assertEquals("dinner was good", IndianPhrasingsProbeTest.route("message mom dinner was good").get(0).message);
        // Not a person: "tell me the time", "message the bill is high".
        assertTrue(VoiceCommand.parse("tell me the time").type != VoiceCommand.Type.SEND_MESSAGE);
        assertTrue(VoiceCommand.parse("message the bill is high").type != VoiceCommand.Type.SEND_MESSAGE);
    }

    /** A part of the day alone becomes a clock time Jarvis says back ("I'll remind you at 6 PM to buy milk"). */
    @Test
    public void aPartOfTheDayAloneGetsASensibleTimeSaidBack() {
        assertEquals("remind me at 6 pm to buy milk", AskMissing.complete(AskMissing.Kind.REMINDER_WHEN, "remind me to buy milk", "evening"));
        assertEquals("remind me at 9 pm to buy milk", AskMissing.complete(AskMissing.Kind.REMINDER_WHEN, "remind me to buy milk", "tonight"));
        assertEquals("remind me at 2 pm to buy milk", AskMissing.complete(AskMissing.Kind.REMINDER_WHEN, "remind me to buy milk", "after lunch"));
        assertEquals("remind me at 8 am to buy milk", AskMissing.complete(AskMissing.Kind.REMINDER_WHEN, "remind me to buy milk", "morning"));
        // The time said back is the chosen one.
        java.util.Calendar c = java.util.Calendar.getInstance();
        c.set(2026, 11, 21, 10, 0, 0);
        long now = c.getTimeInMillis();
        c.set(java.util.Calendar.HOUR_OF_DAY, 18);
        assertEquals("tonight at 6 PM", Reminders.sayToday("18:00", "default", c.getTimeInMillis(), now));
        // A no, or another command, still sets nothing.
        assertNull(AskMissing.complete(AskMissing.Kind.REMINDER_WHEN, "remind me to buy milk", "no"));
        assertNull(AskMissing.complete(AskMissing.Kind.REMINDER_WHEN, "remind me to buy milk", "call mom in the evening"));
    }

    @Test
    public void noneRepeatsAnEarlierProbe() {
        java.util.Set<String> earlier = new java.util.HashSet<>();
        for (String[][] list : Arrays.asList(IndianPhrasingsProbeTest.SAID, VoiceAccuracy4ProbeTest.SAID, VoiceAccuracy5ProbeTest.SAID,
                VoiceAccuracy6ProbeTest.SAID, VoiceAccuracy7ProbeTest.SAID, VoiceAccuracy8ProbeTest.SAID))
            for (String[] s : list) earlier.add(s[0]);
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (String[] s : SAID) {
            assertTrue("already in an earlier probe: " + s[0], !earlier.contains(s[0]));
            assertTrue("said twice: " + s[0], seen.add(s[0]));
        }
        java.util.Set<String> pairs = new java.util.HashSet<>();
        for (String[] a : ANSWERS) assertTrue("asked twice: " + a[0] + " / " + a[1], pairs.add(a[0] + "|" + a[1]));
    }
}
