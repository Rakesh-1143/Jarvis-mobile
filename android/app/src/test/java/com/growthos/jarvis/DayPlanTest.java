package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.Collections;
import org.json.JSONObject;
import org.junit.Test;

/** "What's my plan for today": how it is asked, and how the day is said. */
public class DayPlanTest {
    private static String p(String t) { VoiceCommand c = VoiceCommand.parse(t); return c.type + " " + c.target; }

    @Test public void asked() {
        for (String t : new String[]{"what's my plan for today", "what is my plan", "tell me my plan", "what's the plan", "what are your plans for today", "hey jarvis what's my plan today", "can you tell me my plan for today",
                "what do i have today", "what do i have to do today", "what should i do today", "plan my day", "tell me everything i need to know today", "tell me all the things i need today", "do i have anything important today",
                "what's planned for today", "give me a summary of my day", "what's pending", "what tasks do i have", "what is my plan for the evening", "aaj ka plan kya hai", "aaj mera kya plan hai", "aaj kya karna hai", "ivala naa plan enti", "ivala em cheyali", "naa plan enti"})
            assertEquals(t, "BRIEFING today", p(t));
        for (String t : new String[]{"what's my plan for tomorrow", "my plan for tomorrow", "what should i do tomorrow", "kal ka plan kya hai", "repu naa plan enti"}) assertEquals(t, "BRIEFING tomorrow", p(t));
    }

    @Test public void notAskedFor() {
        assertEquals("CALENDAR today", p("what's on my calendar today"));
        assertEquals("CALENDAR today", p("any meetings today"));
        assertEquals("CALENDAR days", p("what's the plan for this week"));
        assertEquals("BRIEFING ", p("good morning"));
        assertEquals("LIST_READ shopping", p("what do i need to buy today"));
        for (String t : new String[]{"diet plan for today", "what is my jio plan", "what are the plans of airtel", "plan a trip to goa", "best plan for weight loss", "what is today", "what is happening today", "remind me about the plan"})
            org.junit.Assert.assertFalse(t, p(t).startsWith("BRIEFING"));
    }

    private static DayPlan.Day day() { return new DayPlan.Day(); }

    @Test public void theWholeDay() {
        DayPlan.Day d = day();
        d.special = "Tomorrow is Priya's birthday.";
        d.events.addAll(Arrays.asList("Standup at 10:00 AM", "Dentist at 4:00 PM"));
        d.reminders.add("take medicine at 9:00 PM");
        d.messages.add("Rahul goes out at 6:00 PM");
        d.todo.addAll(Arrays.asList("milk", "rent"));
        d.alarm = "6:30 AM tomorrow";
        d.missed.add("Amma");
        assertEquals("Tomorrow is Priya's birthday. You have Standup at 10:00 AM and Dentist at 4:00 PM. Reminder: take medicine at 9:00 PM. Your message to Rahul goes out at 6:00 PM. "
                + "On your to-do list: milk and rent. Your next alarm is at 6:30 AM tomorrow. You missed a call from Amma.", DayPlan.words(d));
    }

    @Test public void whatThereIsNoneOfIsLeftOut() {
        assertEquals("Nothing is planned today: no events, reminders or tasks.", DayPlan.words(day()));
        DayPlan.Day d = day();
        d.tomorrow = true;
        d.todo.add("rent");
        assertEquals("Nothing on your calendar tomorrow. On your to-do list: rent.", DayPlan.words(d));
        d.events = null;
        assertEquals("On your to-do list: rent. I can't see your calendar until you allow it in Jarvis setup.", DayPlan.words(d));
        d = day();
        d.over = 2;
        assertEquals("Everything on your calendar for today is over.", DayPlan.words(d));
        d.events.add("Dinner at 8:00 PM");
        assertEquals("You still have Dinner at 8:00 PM.", DayPlan.words(d));
    }

    @Test public void longListsAreCut() {
        assertEquals("a", DayPlan.list(Collections.singletonList("a")));
        assertEquals("a, b, c, d and e", DayPlan.list(Arrays.asList("a", "b", "c", "d", "e")));
        assertEquals("a, b, c, d and 3 more", DayPlan.list(Arrays.asList("a", "b", "c", "d", "e", "f", "g")));
    }

    @Test public void whatIsOverAndWhatIsOn() throws Exception {
        ZoneId zone = ZoneId.of("Asia/Kolkata");
        LocalDate day = LocalDate.of(2027, 1, 1);
        long noon = day.atTime(12, 0).atZone(zone).toInstant().toEpochMilli(), hour = 3600_000L;
        DayPlan.Day d = day();
        DayPlan.events(d, Arrays.asList(new NextEvent.Ev("Standup", noon - 3 * hour, noon - 2 * hour, false), new NextEvent.Ev("Review", noon - hour / 2, noon + hour, false), new NextEvent.Ev("Dentist", noon + 4 * hour, noon + 5 * hour, false)), noon, zone);
        assertEquals("You still have Review at 11:30 AM, on now and Dentist at 4:00 PM.", DayPlan.words(d));
        assertEquals(Collections.singletonList("Priya goes out at 6:00 PM"), DayPlan.messages(Arrays.asList(new JSONObject().put("to", "Priya").put("at", noon + 6 * hour),
                new JSONObject().put("to", "Ravi").put("at", noon + 24 * hour), new JSONObject().put("to", "Amma").put("at", noon - hour)), day, noon, zone));
    }

    @Test public void theAiNamesTheDay() {
        assertEquals("today", BrainCommands.briefing("today").target);
        assertEquals("", BrainCommands.briefing("").target);
    }

    /** Ways to ask that went to the calendar alone, or to the AI. */
    @Test public void moreWaysToAskForThePlan() {
        for (String t : new String[]{"today plan", "what is my today plan", "what is the today's plan", "what's the plan for me today", "good morning what's my plan today", "what's my plan for the day today", "what do i have planned for today", "any plans for today", "do i have any plans today",
                "what does my day look like", "what's my day like today", "brief me for the day", "what are the things to do today", "mujhe aaj ka plan batao", "aaj ke liye kya plan hai", "naaku ivala plan cheppu", "ivala naa plan chepu", "ivala naaku em panulu unnayi", "today naa plan enti"}) {
            VoiceCommand c = VoiceCommand.parse(t);
            assertEquals(t, "BRIEFING today", c.type + " " + c.target);
        }
        for (String t : new String[]{"tomorrow plan", "what does tomorrow look like", "repu em cheyali nenu", "tomorrow naa plan enti", "kal kya plan hai"}) assertEquals(t, DayPlan.TOMORROW, VoiceCommand.parse(t).target);
        for (String t : new String[]{"what is my jio plan", "best mobile plan", "what is the best plan for jio", "send ravi what's the plan for today", "what's on my calendar today", "plan a trip to goa", "ivala match undi", "any meetings today"}) assertNull(t, DayPlan.command(t));
    }
}
