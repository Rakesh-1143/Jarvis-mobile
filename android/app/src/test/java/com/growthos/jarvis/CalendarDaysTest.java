package com.growthos.jarvis;

import static org.junit.Assert.*;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.TimeZone;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

/** "What's on my calendar on Friday", "any meetings this week", "am I free tomorrow at 5", in English, Hindi and Telugu. */
public class CalendarDaysTest {
    private static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");
    /** A Wednesday. */
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 30);

    private static String p(String said) { VoiceCommand c = CalendarDays.parse(Reword12.plain(said), TODAY); return c == null ? null : c.target + (c.message.isEmpty() ? "" : " " + c.message); }

    private static NextEvent.Ev ev(String title, String day, String from, String to) {
        LocalDate d = LocalDate.parse(day);
        return new NextEvent.Ev(title, d.atTime(LocalTime.parse(from)).atZone(INDIA).toInstant().toEpochMilli(), d.atTime(LocalTime.parse(to)).atZone(INDIA).toInstant().toEpochMilli(), false);
    }

    /** As the phone keeps them: midnight to midnight in London. */
    private static NextEvent.Ev allDay(String title, String day, int days) {
        LocalDate d = LocalDate.parse(day);
        return new NextEvent.Ev(title, d.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(), d.plusDays(days).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(), true);
    }

    @Test public void theDayAfterTomorrowIsNotTomorrow() {
        assertEquals("days", CalendarDays.parse("what's on my calendar day after tomorrow", TODAY).target);
        assertEquals("tomorrow", CalendarDays.parse("what's on my calendar tomorrow", TODAY).target);
    }

    @Test public void aDay() {
        for (String t : new String[]{"what's on my calendar tomorrow", "am i free tomorrow", "kal kya plan hai", "repu meetings unnaya", "tomorrow's schedule", "what do i have tomorrow", "రేపు నాకు మీటింగ్ ఉందా"}) assertEquals(t, "tomorrow", p(t));
        for (String t : new String[]{"what do i have today", "aaj ki meetings kya hain", "what's the plan for today"}) assertEquals(t, "today", p(t));
        for (String t : new String[]{"what's on my calendar on saturday", "do i have any meetings on saturday", "my schedule for saturday", "saturday's schedule", "shaniwar ko kya plan hai", "am i free on saturday", "shaniwar ko meeting hai kya", "main shanivar ko free hoon kya", "shanivaram meetings unnaya",
                "शनिवार को मीटिंग है क्या", "do i have anything on saturday", "what am i doing on saturday"}) assertEquals(t, "days 2027-01-02|1||", p(t));
        assertEquals("days 2027-01-15|1||", p("is there anything on my calendar on 15 january"));
    }

    @Test public void moreDays() {
        for (String t : new String[]{"any meetings this week", "what's on my calendar this week", "this week's meetings", "is hafte ki meetings", "ee varam calendar lo emundi", "calendar lo ee varam emundi", "ఈ వారం క్యాలెండర్లో ఏముంది", "इस हफ्ते की मीटिंग बताओ"}) assertEquals(t, "days 2026-12-30|5|this week|", p(t));
        for (String t : new String[]{"what's my schedule for next week", "agle hafte ka schedule batao", "vache varam schedule enti"}) assertEquals(t, "days 2027-01-04|7|next week|", p(t));
        assertEquals("days 2027-01-02|2|this weekend|", p("what are my plans for the weekend"));
        assertEquals("days 2027-01-01|31|next month|", p("are there any events next month"));
    }

    @Test public void anHour() {
        assertEquals("days 2026-12-31|1||17:00", p("am i free tomorrow at 5"));
        assertEquals("days 2026-12-31|1||17:00", p("kya main kal 5 baje free hoon"));
        assertEquals("days 2026-12-31|1||17:00", p("nenu repu 5 ki free na"));
        assertEquals("days 2026-12-30|1||09:30", p("am i free at 9:30"));
        assertEquals("days 2027-01-01|1||21:00", p("am i free on friday night at 9"));
        assertEquals("days 2026-12-31|1||18:00", p("do i have anything at 6 pm tomorrow"));
    }

    @Test public void otherSentences() {
        for (String t : new String[]{"i am busy tomorrow", "tell ravi i am free at 5", "free wifi near me", "india match schedule this week", "movies this weekend", "events in hyderabad this weekend", "book a meeting on friday at 5", "remind me about the meeting on friday at 5",
                "plan a trip to goa next week", "i have an exam on friday", "do i have milk", "free games this week", "what classes are there on python", "cancel my meeting on friday", "kal 5 baje meeting hai yaad dilana"}) assertNull(t, p(t));
    }

    @Test public void allDayEventsStayOnTheirDay() {
        List<NextEvent.Ev> all = Arrays.asList(allDay("Holiday", "2026-12-30", 1), allDay("Goa trip", "2026-12-31", 3), ev("Standup", "2026-12-31", "10:00", "10:30"), ev("Party", "2026-12-31", "22:00", "23:59"), ev("Late", "2027-01-01", "00:00", "01:00"));
        assertEquals("Boss, you have 1 event today. Holiday all day.", words(all, TODAY, 1, "today"));
        assertEquals("Boss, you have 3 events tomorrow. Goa trip all day. Standup at 10:00 AM. Party at 10:00 PM.", words(all, TODAY.plusDays(1), 1, "tomorrow"));
        assertEquals("a trip counts on each of its days", "Boss, you have 1 event on Saturday. Goa trip all day.", words(all, LocalDate.of(2027, 1, 2), 1, "on Saturday"));
        assertEquals("Boss, your calendar is free on Sunday.", words(all, LocalDate.of(2027, 1, 3), 1, "on Sunday"));
    }

    private static String words(List<NextEvent.Ev> all, LocalDate from, int days, String label) { return CalendarDays.words(CalendarDays.on(all, from, days, INDIA), from, days, label, TODAY, INDIA); }

    @Test public void theWeekIsReadDayByDay() {
        List<NextEvent.Ev> all = Arrays.asList(ev("Dentist", "2027-01-01", "16:00", "16:30"), ev("Standup", "2026-12-30", "10:00", "10:30"), ev("Lunch with Priya", "2027-01-01", "13:00", "14:00"), ev("Next week", "2027-01-05", "13:00", "14:00"));
        assertEquals("Boss, you have 3 events this week. Today: Standup at 10:00 AM. Friday: Lunch with Priya at 1:00 PM. Dentist at 4:00 PM.", words(all, TODAY, 5, "this week"));
        assertEquals("Boss, your calendar is free next week.", words(Collections.emptyList(), LocalDate.of(2027, 1, 4), 7, "next week"));
        assertEquals("on Friday, 15 January", CalendarDays.label(LocalDate.of(2027, 1, 15), "", TODAY));
    }

    @Test public void freeAtThatHour() {
        LocalDate day = TODAY.plusDays(1);
        List<NextEvent.Ev> all = Arrays.asList(ev("Team meeting", "2026-12-31", "16:30", "17:30"), allDay("New Year's Eve", "2026-12-31", 1));
        assertEquals("No Boss, tomorrow you have Team meeting from 4:30 PM to 5:30 PM.", CalendarDays.at(all, day, LocalTime.of(17, 0), TODAY, INDIA));
        assertEquals("Yes Boss, nothing on your calendar tomorrow at 6:00 PM. But New Year's Eve is there all day.", CalendarDays.at(all, day, LocalTime.of(18, 0), TODAY, INDIA));
        assertEquals("Yes Boss, nothing on your calendar today at 5:00 PM.", CalendarDays.at(Collections.emptyList(), TODAY, LocalTime.of(17, 0), TODAY, INDIA));
    }

    @Test public void theRemindersOfThatDay() throws Exception {
        TimeZone tz = TimeZone.getTimeZone(INDIA);
        long now = TODAY.atTime(12, 0).atZone(INDIA).toInstant().toEpochMilli();
        JSONArray a = new JSONArray().put(one("pay rent", TODAY.plusDays(1).atTime(9, 0), "none")).put(one("gym", TODAY.plusDays(1).atTime(6, 0), "daily")).put(one("call Ravi", TODAY.atTime(17, 0), "none")).put(one("bank", LocalDate.of(2027, 1, 4).atTime(11, 0), "none"));
        assertEquals("[call Ravi at 5:00 PM]", CalendarDays.reminders(a, TODAY, 1, tz, now).toString());
        assertEquals("[gym at 6:00 AM, pay rent at 9:00 AM]", CalendarDays.reminders(a, TODAY.plusDays(1), 1, tz, now).toString());
        assertEquals("a daily one rings on later days too", "[gym at 6:00 AM]", CalendarDays.reminders(a, LocalDate.of(2027, 1, 2), 1, tz, now).toString());
        assertEquals("[gym Monday at 6:00 AM, bank Monday at 11:00 AM]", CalendarDays.reminders(a, LocalDate.of(2027, 1, 4), 7, tz, now).toString());
    }

    private static JSONObject one(String text, java.time.LocalDateTime at, String repeat) throws Exception {
        return new JSONObject().put("text", text).put("at", at.atZone(INDIA).toInstant().toEpochMilli()).put("repeat", repeat).put("clock", String.format("%02d:%02d", at.getHour(), at.getMinute()));
    }
}
