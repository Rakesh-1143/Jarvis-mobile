package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.List;
import java.util.Random;
import org.json.JSONArray;
import org.junit.Test;

/** Loans, medicine, where things were kept, birthdays, choosing and times tables: from the words said to the words answered. */
public class LifeLogTest {
    private static String p(String s) { VoiceCommand v = VoiceCommand.parse(s); return v.type + "|" + v.target + "|" + v.message; }
    private static String life(String s) { VoiceCommand v = VoiceCommand.parse(s); return "moto14:life".equals(v.target) ? v.message : v.type + ":" + v.target; }

    private static long at(int day, int hour, int minute) {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(2026, Calendar.DECEMBER, day, hour, minute);
        return c.getTimeInMillis();
    }

    /** Says it, as the phone would, and gives the answer. */
    private static String owe(JSONArray a, String said) throws Exception {
        String m = life(said);
        assertTrue(said + " -> " + m, m.startsWith("owed|"));
        return MoneyOwed.apply(a, m.substring(5), 1000);
    }

    private static String med(JSONArray a, String said, long now) throws Exception {
        String m = life(said);
        assertTrue(said + " -> " + m, m.startsWith("med|"));
        return MedLog.apply(a, m.substring(4), now);
    }

    @Test public void aLoanIsAddedUpPaidBackAndSettled() throws Exception {
        JSONArray a = new JSONArray();
        assertEquals("Noted, Boss. Ravi owes you 500 rupees.", owe(a, "I lent Ravi 500 rupees"));
        assertEquals("Noted, Boss. Ravi owes you 2,000 rupees. That's the total with your earlier notes.", owe(a, "ravi borrowed 1,500 from me"));
        assertEquals("Noted, Boss. You owe Priya 200 rupees.", owe(a, "I owe Priya 200"));
        assertEquals("Boss, Ravi owes you 2,000 rupees.", owe(a, "who owes me money"));
        assertEquals("Boss, you owe Priya 200 rupees.", owe(a, "who do I owe"));
        assertEquals("Noted, Boss. Ravi owes you 1,500 rupees.", owe(a, "ravi paid me back 500"));
        assertEquals("Boss, Ravi owes you 1,500 rupees.", owe(a, "how much does Ravi owe me"));
        assertEquals("Noted, Boss. You and Ravi are settled.", owe(a, "ravi paid me back"));
        assertEquals("Boss, nobody owes you money in my notes.", owe(a, "who owes me money"));
        assertEquals("Boss, Amit didn't owe you anything in my notes, so I changed nothing.", owe(a, "amit paid me back 100"));
        assertEquals("Deleted the last loan note, Boss. Ravi owes you 1,500 rupees.", owe(a, "delete the last loan"));
        assertEquals("Done Boss. You and Ravi are settled.", owe(a, "clear ravi's loan"));
        assertEquals("Noted, Boss. You and Priya are settled.", owe(a, "i paid priya back"));
    }

    @Test public void aRelativeIsSaidBackAsYoursAndTwoPeopleAreTotalled() throws Exception {
        JSONArray a = new JSONArray();
        assertEquals("Noted, Boss. Your brother owes you 2,000 rupees.", owe(a, "my brother owes me 2 thousand"));
        owe(a, "i lent five hundred to ravi");
        assertEquals("Boss, Your brother owes you 2,000 rupees. Ravi owes you 500 rupees. That's 2,500 rupees in all.".replace("Boss, Your", "Boss, your"), owe(a, "who owes me money"));
    }

    @Test public void loansInHindiAndTelugu() {
        for (String s : new String[]{"ravi ko 500 udhaar diya", "maine ravi ko 500 rupaye udhaar diye", "ravi ki 500 appu ichanu", "रवि को 500 उधार दिया", "రవికి 500 అప్పు ఇచ్చాను"})
            assertEquals(s, "owed|lent|ravi|500.0", life(s));
        assertEquals("owed|borrowed|ravi|500.0", life("ravi se 500 udhaar liya"));
        for (String s : new String[]{"ravi ne 500 wapas kiye", "ravi 500 tirigi ichadu", "रवि ने 500 वापस किए"}) assertEquals(s, "owed|theypaid|ravi|500.0", life(s));
        assertEquals("owed|theyowe||", life("naaku evaru appu unnaru"));
        assertEquals("owed|one|ravi|", life("ravi ka udhaar kitna hai"));
    }

    @Test public void otherMoneyWordsKeepTheirMeaning() {
        assertEquals("MONEY", String.valueOf(VoiceCommand.parse("send 500 rupees to ravi").type));
        assertEquals("MONEY", String.valueOf(VoiceCommand.parse("pay ravi 500").type));
        assertEquals("EXPENSE_ADD|500|lunch", p("i paid 500 for lunch"));
        assertEquals("SEND_MESSAGE|ravi|i owe him 500", p("tell ravi i owe him 500"));
        assertEquals("REMINDER_PLAN", String.valueOf(VoiceCommand.parse("remind me to pay ravi 500 tomorrow").type));
        for (String s : new String[]{"i gave ravi 500", "i owe you 500", "someone owes me 500", "ravi gave me back my book", "he paid me back"}) assertNull(s, MoneyOwed.parse(s));
    }

    @Test public void theLoanFileStaysShortWithoutLosingAnOpenLoan() throws Exception {
        JSONArray a = new JSONArray();
        MoneyOwed.apply(a, "lent|amma|50", 1);
        for (int i = 0; i < 600; i++) { MoneyOwed.apply(a, "lent|p" + i + "|10", 2); MoneyOwed.apply(a, "theypaid|p" + i + "|", 3); }
        MoneyOwed.trim(a);
        assertTrue(a.length() <= MoneyOwed.MAX);
        assertEquals(Double.valueOf(50), MoneyOwed.balances(a).get("amma"));
        assertEquals(1, MoneyOwed.balances(a).size());
    }

    @Test public void medicineIsNotedAndASecondDoseIsPointedOut() throws Exception {
        JSONArray a = new JSONArray();
        assertEquals("Boss, you haven't told me about your BP tablet today, so I can't be sure.", med(a, "did i take my bp tablet today", at(22, 8, 0)));
        assertEquals("Noted, Boss. Your BP tablet at 9:05 AM.", med(a, "I took my BP tablet", at(22, 9, 5)));
        assertEquals("Yes Boss, you told me you took your BP tablet at 9:05 AM today.", med(a, "have i taken my medicine", at(22, 20, 0)));
        assertEquals("Noted, Boss. Your BP tablet at 10:00 AM. You also told me about your BP tablet at 9:05 AM today.", med(a, "i just took my bp tablet", at(22, 10, 0)));
        assertEquals("Boss, you haven't told me about your vitamin d tablet today, so I can't be sure. You did tell me about your BP tablet at 10:00 AM.", med(a, "did i take my vitamin d tablet", at(22, 11, 0)));
        assertEquals("Boss, you haven't told me about your BP tablet today, so I can't be sure. The last time you told me was 10:00 AM yesterday.", med(a, "did i take my bp tablet", at(23, 7, 0)));
        assertEquals("Deleted the note for your BP tablet at 10:00 AM yesterday, Boss.", med(a, "delete the last medicine", at(23, 7, 0)));
        assertEquals(1, a.length());
    }

    @Test public void medicineInHindiAndTeluguAndAQuestionIsNeverLoggedAsTaken() {
        for (String s : new String[]{"dawai kha li", "maine dawai kha li", "मैंने दवाई खा ली"}) assertEquals(s, "med|took|dawai", life(s));
        for (String s : new String[]{"tablet vesukunnanu", "నేను టాబ్లెట్ వేసుకున్నాను"}) assertEquals(s, "med|took|tablet", life(s));
        for (String s : new String[]{"kya maine dawai khayi", "maine dawai kha li kya", "क्या मैंने दवाई खाई"}) assertEquals(s, "med|ask|dawai", life(s));
        assertEquals("med|ask|tablet", life("nenu tablet vesukunnana"));
        for (String s : new String[]{"i took all my pills", "i took 20 tablets", "i didn't take my medicine", "i took my wife's tablet", "i took my two tablets"}) assertNull(s, MedLog.parse(s));
        assertEquals("REMINDER|09:00|take my medicine", p("remind me to take my medicine at 9"));
        assertEquals("EXPENSE_ADD|500|medicine", p("i spent 500 on medicine"));
    }

    @Test public void whereAThingWasKeptIsRememberedAndFound() {
        assertEquals("REMEMBER||i kept my passport in the top drawer", p("I kept my passport in the top drawer"));
        List<String> facts = Arrays.asList("I kept my passport in the top drawer", "I kept my charger in blue bag"); // as Memory saves them
        for (String q : new String[]{"where is my passport", "mera passport kahan hai", "where did i keep my passport"}) {
            VoiceCommand v = VoiceCommand.parse(q);
            assertEquals(q, VoiceCommand.Type.RECALL, v.type);
            assertEquals(q, facts.get(0), Memory.recall(facts, v.target));
        }
        assertEquals("REMEMBER||I kept my passport in drawer", p("maine passport drawer mein rakha hai"));
        assertEquals("REMEMBER||I kept my passport in drawer", p("nenu passport drawer lo pettanu"));
        assertEquals("RECALL|parked|", p("maine gaadi kahan park ki"));
        assertEquals("FIND_PHONE", String.valueOf(VoiceCommand.parse("mera phone kahan hai").type));
        for (String s : new String[]{"i put my phone on the charger", "i left the office at the usual time", "mera order kahan hai", "i put my money in the bank"}) assertNull(s, KeptAt.parse(s));
        assertTrue(Memory.secret("I kept my atm pin in the drawer"));
    }

    @Test public void birthdaysAreSavedListedAndSaidInTheBriefing() {
        assertEquals("REMEMBER||ravi's birthday is 5th march", p("Ravi's birthday is on 5th March"));
        assertEquals("REMEMBER||my wife's birthday is 24 december", p("my wife's birthday is 24 december"));
        assertEquals("REMEMBER||priya's birthday is 7 june", p("priya ka birthday 7 june ko hai"));
        assertEquals("REMEMBER||my birthday is 5 march", p("my birthday is 5 march")); // as before
        assertEquals("REMINDER_PLAN", String.valueOf(VoiceCommand.parse("remind me ravi's birthday on 5 march").type));
        assertEquals("SEND_MESSAGE|ravi|happy birthday", p("wish ravi happy birthday"));
        for (String s : new String[]{"ravi's birthday is awesome", "ravi's birthday is tomorrow", "ravi's birthday is on 31 february"}) assertNull(s, Birthdays.parse(s));

        LocalDate today = LocalDate.of(2026, 12, 23);
        List<String> facts = new ArrayList<>(Arrays.asList("My keys are in the drawer", "Ravi's birthday is on 5 March", "My wife's birthday is on 24 December", "Amma's birthday is 23 december", "My birthday is 1 january"));
        assertEquals("Boss, Amma's birthday is today. Your wife's birthday is tomorrow, Thursday, 24 December. Your birthday is in 9 days, on Friday, 1 January.".replace("Your wife", "your wife"), Birthdays.answer(facts, "next", today));
        assertEquals("Boss, your wife's birthday is tomorrow, Thursday, 24 December.", Birthdays.answer(facts, "tomorrow", today));
        assertEquals("Today is Amma's birthday. Tomorrow is your wife's birthday. ", Birthdays.briefing(facts, today));
        assertEquals("", Birthdays.briefing(facts, LocalDate.of(2026, 7, 1)));
        assertEquals("Boss, no birthdays today that I know of. The next is Amma's birthday, in 175 days, on Wednesday, 23 December.", Birthdays.answer(facts, "today", LocalDate.of(2026, 7, 1)));
        facts.add("Ravi's birthday is on 6 March"); // corrected later: the newest counts
        assertEquals(LocalDate.of(2027, 3, 6), Birthdays.upcoming(facts, today).get("ravi"));
        assertEquals(LocalDate.of(2027, 2, 28), Birthdays.upcoming(Arrays.asList("Sam's birthday is on 29 February"), today).get("sam"));
        assertTrue(Birthdays.answer(new ArrayList<>(), "next", today).contains("don't know any birthdays yet"));
        assertEquals("bday|next", life("whose birthday is next"));
        assertEquals("bday|today", life("aaj kiska birthday hai"));
        assertEquals("bday|this week", life("any birthdays this week"));
    }

    @Test public void choosingAndTables() {
        assertEquals("pick|tea;coffee", life("tea or coffee, you choose"));
        assertEquals("pick|pizza;burger", life("should i have pizza or burger"));
        assertEquals("pick|ravi;priya;amit", life("pick someone from ravi priya and amit"));
        assertEquals("pick|ravi;priya;amit", life("pick a name from Ravi, Priya and Amit"));
        assertEquals("pick|table:7", life("7 times table"));
        assertEquals("pick|table:17", life("17 ka table"));
        assertEquals("The 7 times table, Boss: 7, 14, 21, 28, 35, 42, 49, 56, 63 and 70.", Chooser.answer("table:7", new Random(1)));
        for (int i = 0; i < 20; i++) assertTrue(Chooser.answer("tea;coffee", new Random(i)).matches("I pick (?:tea|coffee), Boss\\."));
        for (String s : new String[]{"should i have paracetamol or ibuprofen", "tea or coffee", "book a table for 4", "should i buy reliance shares or gold", "select all and delete", "pick up the call and mute it", "choose a number between 1 and 10", "choose between 1 and 10"}) assertNull(s, Chooser.parse(s));
    }

    @Test public void oneSentenceIsNotCutAtItsAnd() {
        for (String s : new String[]{"choose between tea and coffee", "pick someone from ravi, priya and amit", "i kept my passport and visa in the top drawer"})
            assertTrue(s + " " + MultiTask.parts(s), MultiTask.parts(s).isEmpty());
        assertEquals(2, MultiTask.parts("i took my bp tablet and turn off wifi").size());
        assertFalse(NewFeatures.WORDS.isEmpty());
    }
}
