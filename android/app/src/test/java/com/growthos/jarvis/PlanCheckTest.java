package com.growthos.jarvis;

import static org.junit.Assert.*;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Test;

/**
 * The self-check on the AI's plan: every time, length, percent, amount and name must match the words heard;
 * steps that delete need words that asked for it; an unsure AI reads the plan back or asks.
 */
public class PlanCheckTest {
    private static VoiceCommand step(String action, String target, String message) {
        VoiceCommand c = BrainCommands.fromBrain(action, target, message);
        assertNotNull(action + " " + target, c);
        return c;
    }

    private static PlanCheck.Verdict check(String heard, double confidence, VoiceCommand... steps) {
        return PlanCheck.check(Collections.singletonList(heard), Arrays.asList(steps), confidence, "", null, "");
    }

    private static void acts(String heard, VoiceCommand... steps) {
        PlanCheck.Verdict v = check(heard, 0.95, steps);
        assertTrue(heard + " -> ask " + v.ask + " / confirm " + v.confirm, v.actNow());
        assertEquals(heard + " skipped " + v.skipped, steps.length, v.run.size());
    }

    private static void asks(String heard, VoiceCommand... steps) {
        PlanCheck.Verdict v = check(heard, 0.95, steps);
        assertNotNull(heard + " should ask", v.ask);
        assertTrue(v.run.isEmpty() || v.ask != null);
    }

    // ---------- times ----------

    @Test public void alarmTimeMustMatchWhatWasSaid() {
        acts("set an alarm for 6 am", step("ALARM", "06:00", ""));
        acts("wake me up at 6:30", step("ALARM", "06:30", ""));
        acts("alarm at six thirty in the evening", step("ALARM", "18:30", ""));
        acts("subah 7 baje alarm lagao", step("ALARM", "07:00", ""));
        acts("kal subah 7 baje ka alarm laga do", step("ALARM", "07:00", ""));
        acts("repu udayam 7 ki alarm pettu", step("ALARM", "07:00", ""));
        acts("set alarm at 7", step("ALARM", "19:00", "")); // no am/pm said: either half is fine
        acts("set alarm at 19:00", step("ALARM", "19:00", ""));
        acts("set an alarm for noon", step("ALARM", "12:00", ""));
        acts("wake me up at sunrise", step("ALARM", "06:00", "")); // no clock said: nothing to check
        asks("set an alarm for 6 am", step("ALARM", "07:00", ""));        // wrong hour
        asks("set an alarm for 6 am", step("ALARM", "18:00", ""));        // wrong half of the day
        asks("subah 7 baje alarm lagao", step("ALARM", "19:00", ""));     // "subah" is morning
        asks("shaam 6 baje alarm lagao", step("ALARM", "06:00", ""));     // "shaam" is evening
        asks("set an alarm for 6:30 pm", step("ALARM", "18:00", ""));     // minutes lost
        asks("wake me at 7 in the morning", step("ALARM", "19:00", ""));
    }

    @Test public void remindersAndQuietTime() {
        acts("remind me at 6 pm to call amma", step("REMINDER", "18:00", "call amma"));
        acts("remind me in 10 minutes to drink water", step("REMINDER", "+600", "drink water"));
        acts("10 minute baad mujhe paani peene ki yaad dilana", step("REMINDER", "+600", "paani peene"));
        acts("remind me in 2 hours to leave", step("REMINDER", "+7200", "leave"));
        acts("remind me in 2 hours to leave", step("REMINDER", "21:00", "leave")); // the AI did the sum: no clock said to check
        asks("remind me in 10 minutes to drink water", step("REMINDER", "+6000", "drink water"));
        asks("remind me at 6 pm to call amma", step("REMINDER", "06:00", "call amma"));
        acts("keep the phone silent for 30 minutes", step("QUIET_FOR", "silent", "+30"));
        asks("keep the phone silent for 30 minutes", step("QUIET_FOR", "silent", "+60"));
        acts("do not disturb until 7 am", step("QUIET_FOR", "dnd", "07:00"));
        acts("put dnd on for half an hour", step("QUIET_FOR", "dnd", "+30"));
    }

    // ---------- lengths, percents, amounts ----------

    @Test public void timerLengthMustMatch() {
        acts("set a timer for 5 minutes", step("TIMER", "300", ""));
        acts("set a timer for five minutes", step("TIMER", "300", ""));
        acts("timer for 1 hour 30 minutes", step("TIMER", "5400", ""));
        acts("set a timer for half an hour", step("TIMER", "1800", ""));
        acts("aadha ghanta ka timer lagao", step("TIMER", "1800", ""));
        acts("timer for 90 seconds", step("TIMER", "90", ""));
        asks("set a timer for 5 minutes", step("TIMER", "3000", ""));
        asks("set a timer for 15 minutes", step("TIMER", "300", ""));     // "fifteen" heard as "fifty"/"five": ask
        asks("set a timer", step("TIMER", "300", ""));                    // no length said: never invent one
    }

    @Test public void percentsMustMatch() {
        acts("set the volume to 50 percent", step("VOLUME_SET", "50", ""));
        acts("volume fifty percent", step("VOLUME_SET", "50", ""));
        acts("volume half", step("VOLUME_SET", "50", ""));
        acts("set brightness to full", step("BRIGHTNESS", "set:100", ""));
        acts("brightness 30", step("BRIGHTNESS", "set:30", ""));
        acts("tell me when the battery is 80 percent", step("BATTERY_ALERT", "up:80", ""));
        asks("set the volume to 15 percent", step("VOLUME_SET", "50", ""));
        asks("set the volume", step("VOLUME_SET", "70", ""));
        asks("brightness 30", step("BRIGHTNESS", "set:80", ""));
        acts("brightness up", step("BRIGHTNESS", "up", ""));             // no number to check
    }

    @Test public void expenseAmountMustMatch() {
        acts("I spent 250 rupees on lunch", step("EXPENSE_ADD", "250", "lunch"));
        acts("i spent two thousand rupees on shoes", step("EXPENSE_ADD", "2000", "shoes"));
        acts("paid 2k for petrol", step("EXPENSE_ADD", "2000", "petrol"));
        acts("paid rs 1,500 for the bill", step("EXPENSE_ADD", "1500", "bill"));
        acts("spent 1.5 lakh on the bike", step("EXPENSE_ADD", "150000", "bike"));
        asks("I spent 250 rupees on lunch", step("EXPENSE_ADD", "2500", "lunch"));
        asks("I spent money on lunch", step("EXPENSE_ADD", "100", "lunch"));
    }

    // ---------- people ----------

    @Test public void peopleMustBeNamedInTheWords() {
        acts("call ravi", step("CALL", "Ravi", ""));
        acts("call ravi kumar", step("CALL", "Ravi Kumar", ""));
        acts("call raavi", step("CALL", "Ravi", ""));                    // sound-alike: fine (Jarvis still asks "Call Ravi?")
        acts("send hi to amma on whatsapp", step("SEND_MESSAGE", "Amma", "hi"));
        acts("call mom", step("CALL", "Amma", ""));                      // family word kept by the AI
        acts("call 98765 43210", step("CALL", "9876543210", ""));
        acts("ravi ko call karo", step("CALL", "ravi", ""));
        PlanCheck.Verdict v = check("call suresh", 0.95, step("CALL", "Ramesh", ""));
        assertNotNull("an invented name is read back first", v.confirm);
        assertTrue(v.confirm, v.confirm.contains("Ramesh"));
        assertEquals(1, v.run.size());
        v = check("call 98765 43210", 0.95, step("CALL", "9876500000", ""));
        assertNotNull("wrong digits are read back first", v.confirm);
    }

    @Test public void himAndHerAndRememberedFacts() {
        PlanCheck.Verdict v = PlanCheck.check(Collections.singletonList("call him"), Collections.singletonList(step("CALL", "Ravi", "")), 0.9, "", "Ravi", "");
        assertTrue(v.actNow());
        v = PlanCheck.check(Collections.singletonList("usko call karo"), Collections.singletonList(step("CALL", "Ravi", "")), 0.9, "", "Ravi", "");
        assertTrue(v.actNow());
        v = PlanCheck.check(Collections.singletonList("call him"), Collections.singletonList(step("CALL", "Suresh", "")), 0.9, "", "Ravi", "");
        assertNotNull("him is Ravi, not Suresh", v.confirm);
        v = PlanCheck.check(Collections.singletonList("call my wife"), Collections.singletonList(step("CALL", "Priya", "")), 0.9, "", null, "My wife is Priya.");
        assertTrue(v.actNow());
        v = PlanCheck.check(Collections.singletonList("call my wife"), Collections.singletonList(step("CALL", "Priya", "")), 0.9, "", null, "");
        assertNotNull("nothing says the wife is Priya", v.confirm);
    }

    @Test public void contactNumberMustBeSaid() {
        acts("save ravi's number 98765 43210", step("CONTACT_ADD", "Ravi", "98765 43210"));
        asks("save ravi's number 98765 43210", step("CONTACT_ADD", "Ravi", "98765 43211"));
    }

    // ---------- deleting and switching off ----------

    @Test public void deletingNeedsWordsThatAskForIt() {
        acts("clear all my notes", step("CLEAR_NOTES", "", ""));
        acts("forget everything", step("FORGET", "everything", ""));
        acts("delete my shopping list", step("LIST_CLEAR", "shopping", ""));
        acts("cancel the 6 am alarm", step("ALARM_CONTROL", "cancel:06:00", ""));
        acts("close all apps", step("PHONE_ACTION", "close_all", ""));
        acts("notes anni delete cheyyi", step("CLEAR_NOTES", "", ""));
        acts("sab notes hatao", step("CLEAR_NOTES", "", ""));
        PlanCheck.Verdict v = check("read my notes", 0.95, step("CLEAR_NOTES", "", ""));
        assertTrue(v.run.isEmpty());
        assertEquals(1, v.skipped.size());
        v = check("what alarms do i have", 0.95, step("ALARM_CONTROL", "all", ""));
        assertTrue(v.run.isEmpty());
        v = check("forget my car number", 0.95, step("FORGET", "everything", ""));
        assertNotNull("forget everything needs 'everything'", v.ask);
        v = check("turn on the torch and lock", 0.95, step("TORCH", "on", ""), step("LOCK", "", ""));
        assertEquals(2, v.run.size());
        v = check("turn on the torch", 0.95, step("TORCH", "on", ""), step("STOP_LISTENING", "", ""));
        assertEquals("the torch still turns on", 1, v.run.size());
        assertEquals(VoiceCommand.Type.TORCH, v.run.get(0).type);
        assertFalse(v.skippedNote().isEmpty());
    }

    @Test public void secretsAreNeverRemembered() {
        PlanCheck.Verdict v = check("remember my atm pin is 4321", 0.95, step("REMEMBER", "", "my atm pin is 4321"));
        assertTrue(v.run.isEmpty());
        acts("remember my car is parked on level 2", step("REMEMBER", "", "my car is parked on level 2"));
    }

    // ---------- confidence ----------

    @Test public void unsureAiReadsThePlanBack() {
        PlanCheck.Verdict v = check("set an alarm for 6 am", 0.3, step("ALARM", "06:00", ""));
        assertNotNull(v.confirm);
        assertTrue(v.confirm, v.confirm.contains("set an alarm for 6 AM"));
        assertEquals(1, v.run.size());
        // Its own question wins over a read-back.
        v = PlanCheck.check(Collections.singletonList("call ravi"), Collections.singletonList(step("CALL", "Ravi", "")), 0.3, "Which Ravi, Ravi Kumar or Ravi Teja?", null, "");
        assertEquals("Which Ravi, Ravi Kumar or Ravi Teja?", v.ask);
        assertTrue(v.run.isEmpty());
        // Fairly sure is enough for normal steps, not for deleting.
        assertTrue(check("set an alarm for 6 am", 0.6, step("ALARM", "06:00", "")).actNow());
        assertNotNull(check("clear all my notes", 0.6, step("CLEAR_NOTES", "", "")).confirm);
        // Reading things never needs a yes.
        assertTrue(check("what's the time", 0.2, step("TIME", "", "")).actNow());
        assertTrue(check("open youtube", 0.3, step("OPEN_APP", "YouTube", "")).actNow());
    }

    @Test public void multiStepPlansCheckEveryStep() {
        PlanCheck.Verdict v = check("set an alarm for 6 am and turn on the torch and set a timer for 5 minutes", 0.9,
                step("ALARM", "06:00", ""), step("TORCH", "on", ""), step("TIMER", "300", ""));
        assertTrue(v.actNow());
        assertEquals(3, v.run.size());
        v = check("set an alarm for 6 am and set a timer for 5 minutes", 0.9, step("ALARM", "06:00", ""), step("TIMER", "500", ""));
        assertNotNull("one wrong step asks before anything runs", v.ask);
    }

    @Test public void afterOneQuestionThePlanIsReadBackInstead() {
        List<VoiceCommand> steps = Arrays.asList(step("TORCH", "on", ""), step("ALARM", "07:00", ""));
        PlanCheck.Verdict v = PlanCheck.check(Collections.singletonList("turn on the torch and set alarm at 6 am (Boss, what time exactly? 7)"), steps, 0.9, "", null, "");
        assertNotNull(v.ask);
        v.readBackInsteadOfAsking(steps);
        assertNull(v.ask);
        assertEquals(2, v.run.size());
        assertEquals(VoiceCommand.Type.TORCH, v.run.get(0).type);
        assertEquals("Boss, just to be sure: should I turn the torch on, then set an alarm for 7 AM?", v.confirm);
    }

    @Test public void yesInEveryLanguage() {
        for (String y : new String[]{"yes", "haan", "haan ji", "theek hai", "avunu", "sare", "okay"}) assertTrue(y, VoiceCommand.isYes(y));
        for (String n : new String[]{"no", "nahi", "wait", "hmm", "maybe"}) assertFalse(n, VoiceCommand.isYes(n));
    }

    @Test public void fifteenOrFiftyIsAskedWhenTheGuessesDisagree() {
        List<String> g = Arrays.asList("set a timer for fifteen minutes", "set a timer for fifty minutes");
        assertArrayEquals(new int[]{15, 50}, PlanCheck.soundAlike(g));
        assertEquals("Boss, did you say 15 or 50?", PlanCheck.doubtQuestion(PlanCheck.soundAlike(g)));
        assertEquals("set a timer for fifteen minutes", PlanCheck.pickGuess(g, new int[]{15, 50}, Arrays.asList("fifteen")));
        assertEquals("set a timer for fifty minutes", PlanCheck.pickGuess(g, new int[]{15, 50}, Arrays.asList("50")));
        assertEquals("set a timer for fifteen minutes", PlanCheck.pickGuess(g, new int[]{15, 50}, Arrays.asList("1 5")));
        assertEquals("set a timer for fifty minutes", PlanCheck.pickGuess(g, new int[]{15, 50}, Arrays.asList("the second one")));
        assertNull(PlanCheck.pickGuess(g, new int[]{15, 50}, Arrays.asList("hmm")));
        // The AI's plan is asked about too, even when its number matches one of the guesses.
        PlanCheck.Verdict v = PlanCheck.check(g, Collections.singletonList(step("TIMER", "900", "")), 0.95, "", null, "");
        assertEquals("Boss, did you say 15 or 50?", v.ask);
        assertArrayEquals(new int[]{13, 30}, PlanCheck.soundAlike(Arrays.asList("volume 30", "volume 13")));
        // Agreeing guesses, one guess, or numbers that don't sound alike: no question.
        assertNull(PlanCheck.soundAlike(Arrays.asList("timer for 15 minutes", "timer for fifteen minutes")));
        assertNull(PlanCheck.soundAlike(Collections.singletonList("timer for 15 minutes")));
        assertNull(PlanCheck.soundAlike(Arrays.asList("timer for 20 minutes", "timer for 25 minutes")));
        assertNull(PlanCheck.soundAlike(null));
        assertTrue(PlanCheck.check(Arrays.asList("call 15 people", "call 50 people"), Collections.singletonList(step("TORCH", "on", "")), 0.95, "", null, "").actNow());
        assertTrue(PlanCheck.usesNumber(VoiceCommand.Type.TIMER));
        assertFalse(PlanCheck.usesNumber(VoiceCommand.Type.TORCH));
    }

    // ---------- speaking ----------

    @Test public void describes() {
        assertEquals("set an alarm for 7:30 PM", PlanCheck.describe(step("ALARM", "19:30", "")));
        assertEquals("start a timer for 1 hour 30 minutes", PlanCheck.describe(step("TIMER", "5400", "")));
        assertEquals("remind you in 10 minutes to drink water", PlanCheck.describe(step("REMINDER", "+600", "drink water")));
        assertEquals("call Ravi", PlanCheck.describe(step("CALL", "Ravi", "")));
        assertEquals("12 AM", PlanCheck.spokenTime("00:00"));
        assertEquals("12 PM", PlanCheck.spokenTime("12:00"));
        List<VoiceCommand> two = Arrays.asList(step("ALARM", "06:00", ""), step("TORCH", "on", ""));
        assertEquals("Boss, just to be sure: should I set an alarm for 6 AM, then turn the torch on?", PlanCheck.readBack(two));
    }

    @Test public void timeFitsDirectly() {
        String h = PlanCheck.heardText(Collections.singletonList("call 2 people and set alarm at 8"));
        assertTrue(PlanCheck.timeFits(h, "08:00"));
        assertFalse(PlanCheck.timeFits(h, "02:00"));
        assertTrue(PlanCheck.timeFits(PlanCheck.heardText(Collections.singletonList("alarm at midnight")), "00:00"));
        assertTrue(PlanCheck.timeFits(PlanCheck.heardText(Collections.singletonList("raat 12 baje alarm")), "00:00"));
    }
}
