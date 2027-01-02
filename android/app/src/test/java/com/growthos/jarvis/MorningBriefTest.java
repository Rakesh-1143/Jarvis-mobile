package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.time.LocalDateTime;
import java.util.Arrays;
import org.json.JSONObject;
import org.junit.Test;

/** "Tell me my plan when I wake up": how it is asked for and stopped, when it is due, and what the day needs. */
public class MorningBriefTest {
    private static String p(String t) { VoiceCommand c = VoiceCommand.parse(t); return c.type + " " + c.target; }

    @Test public void whenIWakeUp() {
        for (String t : new String[]{"tell me my plan when i wake up", "When I wake up, tell me my plan.", "hey jarvis when i wake up tell me everything i need for the day", "when i wake up tell me my plan and what i need for the day",
                "as soon as i wake up tell me my plan for the day", "when i wake up in the morning tell me my schedule", "can you tell me my plan every morning", "every morning tell me my plan for today", "brief me every morning", "give me my briefing when i get up",
                "tell me what i need for the day every morning", "when i wake up you should tell me all the things i need", "every morning when i wake up tell me my plan", "turn on the morning brief", "turn on my morning briefing", "morning brief on", "i want a morning brief",
                "when i wake tell me my plan", "after waking up tell me my plan", "tell me my plan first thing in the morning", "when i wake up jarvis should automatically tell me my plan", "when i wake up tell me my plan and the weather", "tell me my plan when i unlock my phone",
                "tell me my plan every day", "start briefing me every morning", "subah mera plan batao", "mera plan roz subah batao", "subah uthte hi aaj kya karna hai", "poddunne naa plan cheppu", "roju plan cheppu", "nenu levagane ivala em cheyali", "subah uthte hi mera plan batao", "har subah mera plan batao", "nenu levagane naa plan cheppu", "roju poddunne naa plan cheppu", "నేను లేవగానే నా ప్లాన్ చెప్పు", "सुबह उठते ही मेरा प्लान बताओ"})
            assertEquals(t, "DAILY_BRIEFING wake", p(t));
    }

    @Test public void atATime() {
        assertEquals("DAILY_BRIEFING 07:00", p("brief me every morning at 7"));
        assertEquals("DAILY_BRIEFING 07:00", p("tell me my plan every morning at 7"));
        assertEquals("DAILY_BRIEFING 06:30", p("every morning at 6:30 tell me my plan"));
        assertEquals("DAILY_BRIEFING 06:30", p("every day at 6 30 am tell me my plan for the day"));
        assertEquals("DAILY_BRIEFING 07:00", p("at 7 every morning tell me my plan"));
        assertEquals("DAILY_BRIEFING 21:00", p("tell me my plan every day at 9 pm"));
    }

    @Test public void stopped() {
        for (String t : new String[]{"stop the morning brief", "turn off the morning brief", "turn the morning briefing off", "stop my daily briefing", "stop telling me my plan in the morning", "don't tell me my plan when i wake up", "do not brief me every morning", "no more morning briefs", "morning brief off", "i do not want the morning brief", "stop telling me my plan for the day every morning", "close the morning brief", "subah ka briefing band karo", "roju naa plan cheppaku", "stop my daily plan"})
            assertEquals(t, "DAILY_BRIEFING off", p(t));
    }

    @Test public void somethingElse() {
        assertEquals("BRIEFING ", p("good morning"));
        assertEquals("BRIEFING ", p("start the morning brief"));
        assertEquals("BRIEFING ", p("morning brief"));
        assertEquals("BRIEFING today", p("what's my plan for today"));
        assertEquals("BRIEFING tomorrow", p("tell me my plan tomorrow morning"));
        assertEquals("REMINDER_PLAN daily 08:00", p("remind me to check my plan every morning"));
        assertEquals("AUTOMATION_SAVE unlock_morning", p("when i unlock my phone in the morning, give me my briefing"));
        assertEquals("AUTOMATION_SAVE time:daily 21:00", p("every day at 9 pm tell me my plan for tomorrow"));
        for (String t : new String[]{"when i wake up turn on the lights", "wake me up at 7 every day", "every morning tell me a joke", "what do i have to do today", "stop", "don't tell me the plan", "read the news every morning", "how do i plan my day every morning", "why do i wake up tired every day", "turn on the lights every morning at 6", "cancel my morning plan", "i want a daily plan", "what is my plan every day", "what's my plan in the morning", "tell me what i should do every day", "give me everything i need daily", "explain the plan daily", "plan my day every morning", "stop the briefing"})
            assertFalse(t, p(t).startsWith("DAILY_BRIEFING"));
        assertNull(MorningBrief.command("tell me my plan"));
        assertNull(MorningBrief.command("tell ravi my plan every morning"));
    }

    @Test public void theAiKnowsItToo() {
        assertEquals("tell you your plan when you wake up", PlanCheck.describe(new VoiceCommand(VoiceCommand.Type.DAILY_BRIEFING, "wake")));
        assertEquals("brief you every day at 7 AM", PlanCheck.describe(new VoiceCommand(VoiceCommand.Type.DAILY_BRIEFING, "07:00")));
    }

    @Test public void dueOnceEachMorning() {
        LocalDateTime seven = LocalDateTime.of(2027, 1, 2, 7, 0);
        assertTrue(MorningBrief.due(true, seven, "2027-01-01", null));
        assertTrue(MorningBrief.due(true, seven, "", seven.plusDays(1)));
        assertFalse("told today", MorningBrief.due(true, seven, "2027-01-02", null));
        assertFalse("switched off", MorningBrief.due(false, seven, "", null));
        assertFalse("still night", MorningBrief.due(true, seven.withHour(4), "", null));
        assertTrue(MorningBrief.due(true, seven.withHour(5), "", null));
        assertTrue(MorningBrief.due(true, seven.withHour(11).withMinute(59), "", null));
        assertFalse("noon", MorningBrief.due(true, seven.withHour(12), "", null));
        assertFalse("the alarm still rings at 7:30", MorningBrief.due(true, seven, "", seven.plusMinutes(30)));
        assertTrue("an alarm later in the day", MorningBrief.due(true, seven, "", seven.plusHours(3)));
    }

    @Test public void aBriefingOnTheLockedPhoneWaitsTwoHours() {
        long hour = 3600_000L, now = 100 * hour;
        assertFalse(MorningBrief.held(0, now));
        assertTrue(MorningBrief.held(now - hour, now));
        assertFalse(MorningBrief.held(now - 3 * hour, now));
        assertFalse("the clock was set back", MorningBrief.held(now + hour, now));
    }

    @Test public void anAutomationOfTheMorningTakesItsPlace() throws Exception {
        for (String t : new String[]{"unlock", "unlock_morning", "time:daily 07:00", "time:daily 11:30", "time:weekly:1 07:00"}) assertTrue(t, MorningBrief.morning(new JSONObject().put("trigger", t), 1));
        for (String t : new String[]{"charger_on", "time:daily 21:00", "time:daily 12:00", "time:weekly:2 07:00", "once:5"}) assertFalse(t, MorningBrief.morning(new JSONObject().put("trigger", t), 1));
        assertTrue(MorningBrief.morning(new JSONObject().put("trigger", "time:weekly:2 07:00"), 0));
    }

    private static JSONObject sky(double feels, int code, double high, int rain) throws Exception {
        return new JSONObject("{\"current\":{\"apparent_temperature\":" + feels + ",\"weather_code\":" + code + "},\"daily\":{\"temperature_2m_max\":[" + high + ",20],\"precipitation_probability_max\":[" + rain + ",90]}}");
    }

    @Test public void whatTheDayNeeds() throws Exception {
        assertEquals("", MorningBrief.needs(sky(24, 0, 31, 10)));
        assertEquals(" Take an umbrella.", MorningBrief.needs(sky(24, 0, 31, 60)));
        assertEquals(" Take an umbrella.", MorningBrief.needs(sky(24, 61, 31, 20)));
        assertEquals(" Carry some water, it will be hot.", MorningBrief.needs(sky(30, 0, 41, 0)));
        assertEquals(" Take an umbrella. Wear something warm, it's cold outside.", MorningBrief.needs(sky(9, 3, 18, 80)));
        assertEquals("", MorningBrief.needs(new JSONObject()));
        assertEquals("", MorningBrief.needs(new JSONObject("{\"daily\":{\"temperature_2m_max\":[null],\"precipitation_probability_max\":[null]}}")));
        assertEquals("Charge your phone before you go out. ", MorningBrief.charge(18, false, 7));
        assertEquals("", MorningBrief.charge(18, true, 7));
        assertEquals("", MorningBrief.charge(80, false, 7));
        assertEquals("", MorningBrief.charge(18, false, 19));
        assertEquals("", MorningBrief.charge(-1, false, 7));
    }

    @Test public void whoWrote() {
        DayPlan.Day d = new DayPlan.Day();
        d.unread = MorningBrief.writers(Arrays.asList(new String[]{"WhatsApp", "Amma", "3", "chat"}, new String[]{"WhatsApp", "Family group", "1", "chat"}, new String[]{"WhatsApp", "Amma", "1", "chat"},
                new String[]{"Messages", "VM-HDFCBK", "1", "chat"}, new String[]{"Messages", "+91 57575", "1", "chat"}, new String[]{"News", "Rain in the city", "1", ""}));
        assertEquals("Nothing is planned today: no events, reminders or tasks. There are new messages from Amma and Family group.", DayPlan.words(d));
        d.unread = MorningBrief.writers(Arrays.asList(new String[][]{{"WhatsApp", "Amma", "3", "chat"}}));
        d.todo.add("rent");
        assertEquals("Nothing on your calendar today. On your to-do list: rent. There is a new message from Amma.", DayPlan.words(d));
    }
}
