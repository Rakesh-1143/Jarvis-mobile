package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.time.LocalDate;
import java.time.LocalDateTime;
import org.junit.Test;

/** "Tonight at 12" and "raat 12 baje" were noon, "friday night at 12" the night before Friday. */
public class MidnightTest {
    private static String read(String t) { VoiceCommand v = VoiceCommand.parse(t); return v.type + " " + v.target + "|" + v.message + (v.type == VoiceCommand.Type.SEND_LATER ? "|" + v.when : ""); }

    private static void all(String expected, String... said) { for (String t : said) assertEquals(t, expected, read(t)); }

    @Test public void aMessageForTonight() {
        all("SEND_LATER ravi|happy new year|today 00:00", "send happy new year to ravi tonight at 12", "send happy new year to ravi at 12 tonight", "send happy new year to ravi at 12 at night",
                "tonight at 12 send happy new year to ravi", "ravi ki ivala ratri 12 ki happy new year pampu", "ivala ratri 12 ki ravi ki happy new year pampu", "aaj raat 12 baje ravi ko happy new year bhejna");
        assertEquals("a message's own words stay", "SEND_MESSAGE ravi|the party is at 12 tonight", read("message ravi saying the party is at 12 tonight"));
        assertEquals("noon stays noon", "SEND_LATER ravi|hi|today 12:00", read("send hi to ravi at 12 pm"));
    }

    @Test public void aMessageForANightWithAName() {
        String then = "date:" + LocalDate.now().plusDays(2) + " 00:00";
        all("SEND_LATER ravi|happy birthday|" + then, "send happy birthday to ravi tomorrow night at 12", "kal raat 12 baje ravi ko happy birthday bhejna", "repu ratri 12 ki ravi ki happy birthday pampu");
        all("SEND_LATER ravi|happy birthday|tomorrow 00:00", "send happy birthday to ravi tomorrow at midnight", "send happy birthday to ravi tomorrow at 12 am");
    }

    @Test public void remindersAndCalls() {
        all("REMINDER 00:00|wish ravi", "remind me tonight at 12 to wish ravi", "remind me at 12 tonight to wish ravi", "remind me at midnight to wish ravi", "remind me at 12 at night to wish ravi");
        all("REMINDER 00:00|call ravi", "call ravi tonight at 12", "call ravi at 12 tonight", "call ravi at midnight", "at midnight call ravi");
        all("REMINDER_PLAN in:2 00:00|wish ravi", "remind me tomorrow night at 12 to wish ravi", "remind me at 12 tomorrow night to wish ravi");
        all("REMINDER_PLAN tomorrow 00:00|wish ravi", "remind me tomorrow at midnight to wish ravi");
        all("REMINDER_PLAN daily 00:00|lock the door", "remind me every night at 12 to lock the door");
        LocalDate today = LocalDate.now();
        String night = today.getDayOfWeek() == java.time.DayOfWeek.SATURDAY ? "date:" + today.plusDays(7).toString().substring(5) : "dow:6"; // said on a Saturday it is in a week
        all("REMINDER_PLAN " + night + " 00:00|lock the gate", "remind me on friday night at 12 to lock the gate");
        String friday = today.getDayOfWeek() == java.time.DayOfWeek.FRIDAY ? "tomorrow" : "dow:5"; // said on a Friday it is the coming night
        all("REMINDER_PLAN " + friday + " 00:00|lock the gate", "remind me on friday at midnight to lock the gate");
        all("REMINDER 12:00|eat", "remind me at 12 pm to eat", "remind me at noon to eat");
    }

    @Test public void alarmsAndThePhone() {
        all("ALARM 00:00|", "set an alarm for 12 tonight", "wake me up tonight at 12", "raat 12 baje ka alarm lagao", "ivala ratri 12 ki alarm pettu");
        all("ALARM 23:55|", "set an alarm for 11 55 tonight", "wake me up at 11 55 tonight");
        all("AUTOMATION_SAVE once:at:00:00|turn off wifi", "turn off wifi tonight at 12", "turn off wifi at midnight");
        all("AUTOMATION_SAVE once:at:00:00|wifi band karo", "raat 12 baje wifi band karo", "aaj raat 12 baje wifi band karo");
        all("AUTOMATION_SAVE once:at:02:00|wifi band karo", "raat 2 baje wifi band karo");
        all("AUTOMATION_SAVE once:at:21:00|wifi band karo", "raat 9 baje wifi band karo");
        all("AUTOMATION_SAVE time:daily 00:00|turn off wifi", "every night at 12 turn off wifi", "turn off wifi every night at 12");
    }

    @Test public void theWordsForIt() {
        for (String[] s : new String[][]{{"remind me tonight at 12:30 to sleep", "remind me at 12:30 am to sleep"}, {"remind me on 5 january night at 12 to wish ravi", "remind me on 5 january at 12 am to wish ravi"},
                {"add a party tonight at 12 to my calendar", "add a party tomorrow at 12 am to my calendar"}, {"kal raat 12 baje mujhe jagana", "parso raat 12 baje mujhe jagana"},
                {"remind me on sunday night at 12 to pack", "remind me on monday at 12 am to pack"}}) assertEquals(s[0], s[1], Midnight.fix(s[0], LocalDate.of(2026, 12, 3)));
        for (String t : new String[]{"what's the weather tonight at 12", "message ravi the train is at 12 tonight", "remind me tonight at 9 to eat", "set a timer for 12 minutes", "remind me tonight at 12 minutes past 9", "remind me to buy 12 eggs tonight", "play midnight city"})
            assertEquals(t, t, Midnight.fix(t));
    }

    /** Said on a Saturday, "friday night at 12" is in a week: it was set for the coming night, as "saturday at midnight" is. */
    @Test public void theNightThatIsOver() {
        LocalDate saturday = LocalDate.of(2027, 1, 2);
        for (String t : new String[]{"remind me on friday night at 12 to lock the gate", "remind me friday night at 12 to lock the gate", "remind me at 12 on friday night to lock the gate", "remind me for friday night 12 o'clock to lock the gate",
                "remind me this friday night at 12:00 to lock the gate"}) assertEquals(t, "remind me on 9 january at 12" + (t.contains(":") ? ":00" : "") + " am to lock the gate", Midnight.fix(t, saturday));
        assertEquals("add a party on 1 february at 12 am to my calendar", Midnight.fix("add a party on sunday night at 12 to my calendar", LocalDate.of(2027, 1, 25)));
        for (String[] s : new String[][]{{"remind me every friday night at 12 to lock the gate", "remind me every saturday at 12 am to lock the gate"}, {"set an alarm for friday night at 12", "set an alarm for saturday at 12 am"},
                {"remind me on friday night at 12:30 to lock the gate", "remind me on saturday at 12:30 am to lock the gate"}, {"remind me on saturday night at 12 to lock the gate", "remind me on sunday at 12 am to lock the gate"}}) assertEquals(s[0], s[1], Midnight.fix(s[0], saturday));
        assertEquals("on the Friday itself it is the coming night", "remind me on saturday at 12 am to lock the gate", Midnight.fix("remind me on friday night at 12 to lock the gate", saturday.minusDays(1)));
    }

    @Test public void theDayAfter() {
        assertEquals("saturday", Midnight.after("friday"));
        assertEquals("monday", Midnight.after("sunday"));
        assertEquals("day after tomorrow", Midnight.after("tomorrow"));
        assertNull(Midnight.after("today"));
        assertNull(Midnight.after(null));
    }

    /** "At midnight on 31 December" is New Year; any other date starts at its midnight, and today's has passed. */
    @Test public void aDateStartsAtItsMidnight() {
        LocalDate last = LocalDate.of(2026, 12, 31), third = LocalDate.of(2026, 12, 3);
        assertEquals(LocalDate.of(2027, 1, 1), Midnight.start(last, third));
        assertEquals(LocalDate.of(2027, 1, 5), Midnight.start(LocalDate.of(2027, 1, 5), third));
        assertEquals(LocalDate.of(2026, 12, 4), Midnight.start(third, third));
        assertEquals("date:01-01", Midnight.start("date:12-31", 0, third));
        assertEquals("date:12-04", Midnight.start("date:12-03", 0, third));
        assertEquals("date:12-04", Midnight.start("date:", 3, third));
        assertEquals("tomorrow", Midnight.start("dow:4", 0, third)); // 3 December 2026 is a Thursday
        assertEquals("dow:5", Midnight.start("dow:5", 0, third));
        assertEquals("remind me on 1 january at 12 am to call ravi", Reword12.onDate("remind me on 31st at 12 am to call ravi", last));
        assertEquals("remind me on 5 january at 12 am to call ravi", Reword12.onDate("remind me on 5th at 12 am to call ravi", last));
    }

    @Test public void theNightOfALaterDay() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 24, 9, 30); // a Thursday
        for (String[] s : new String[][]{{"friday ko raat 12 baje ravi ko happy birthday bhejna", "date:2026-12-26 00:00"}, {"friday ko raat 9 baje ravi ko happy birthday bhejna", "date:2026-12-25 21:00"},
                {"ravi ko 31 ko raat 12 baje happy new year bhejna", "date:2027-01-01 00:00"}, {"ravi ki 31 ratri 12 ki happy new year pampu", "date:2027-01-01 00:00"}, {"5 january ko raat 12 baje ravi ko happy birthday bhejna", "date:2027-01-05 00:00"}}) {
            VoiceCommand v = LaterDay.read(s[0], new VoiceCommand(VoiceCommand.Type.UNKNOWN, s[0]), now);
            assertEquals(s[0], "SEND_LATER ravi " + s[1], v == null ? "none" : v.type + " " + v.target + " " + v.when);
        }
        VoiceCommand v = SendWhen.read("send happy birthday to priya on friday night at 12", new VoiceCommand(VoiceCommand.Type.UNKNOWN, ""), now, VoiceCommand::parse);
        assertEquals("date:2026-12-26 00:00", v.when);
    }

    /** The time first, and a name that only the contacts can end. */
    @Test public void theTimeBeforeAMessage() {
        assertEquals("today 00:00 message ravi happy new year", first("at midnight message ravi happy new year"));
        assertEquals("today 00:00 message ravi happy new year", first("tonight at 12 message ravi happy new year"));
        assertEquals("today 17:00 text ravi kumar i am late", first("at 5 pm text ravi kumar i am late"));
        assertNull(first("message ravi happy new year at midnight"));
        assertNull(first("at 5 pm play music"));
        assertNull(first("at 5 pm"));
    }

    private static String first(String t) { ScheduledMessages.Found f = ScheduledMessages.messageFirst(t); return f == null ? null : f.spec + " " + f.rest; }
}
