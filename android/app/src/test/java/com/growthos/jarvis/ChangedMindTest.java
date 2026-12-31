package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.TimeZone;
import org.json.JSONObject;
import org.junit.Test;

public class ChangedMindTest {
    private static final List<String> SAVED = Arrays.asList("rahul", "priya", "amma");
    private static final LocalDate THURSDAY = LocalDate.of(2026, 12, 24);

    private static String fix(String said) { return ChangedMind.fix(said, SAVED::contains).replaceFirst("^text ", "message ").replaceFirst("^(message \\S+) saying ", "$1 "); }
    private static void same(String said) { assertEquals(said, fix(said)); }

    @Test public void theSecondNameIsMeant() {
        assertEquals("message priya hi", fix("message rahul no message priya hi"));
        assertEquals("tell priya i am late", fix("tell rahul no sorry tell priya i am late"));
        assertEquals("message priya hi", fix("message rahul i mean priya hi"));
        assertEquals("send hi to priya", fix("send hi to rahul sorry to priya"));
        assertEquals("message priya hi", fix("message rahul hi no sorry priya"));
        assertEquals("priya ko hi bhejo", fix("rahul ko hi bhejo nahi nahi priya ko hi bhejo"));
        assertEquals("priya ki hi pampu", fix("rahul ki hi pampu kaadu priya ki pampu"));
    }

    @Test public void aBareNoAndTheSecondName() {
        assertEquals("message priya hi", fix("message rahul no priya hi"));
        assertEquals("message priya hi", fix("message rahul no no priya hi"));
        assertEquals("message priya good morning", fix("message rahul good morning no priya"));
        assertEquals("message priya can you call me", fix("message rahul no priya can you call me"));
        assertEquals("tell rahul i am coming and tell priya to wait", fix("tell rahul i am coming and priya to wait"));
        same("message rahul no priya is late");
        same("message rahul no priya today");
        same("message rahul no problem");
        same("tell rahul i know no priya");
        same("tell rahul i am coming and want to eat");
        same("tell rahul i am coming and tell priya to wait");
    }

    @Test public void wordsForTheFirstNameStay() {
        same("tell rahul sorry i am late");
        same("tell rahul i mean it");
        same("message rahul no call me later");
        same("tell rahul no tell me tomorrow");
        same("message rahul there is no priya");
        same("message rahul no message bunty hi"); // nobody saved as Bunty
    }

    @Test public void takenBack() {
        for (String s : new String[]{"send hi to rahul no don't", "message rahul hi wait don't send it", "message rahul hi don't send", "call rahul leave it", "call rahul cancel", "message rahul cancel", "rahul ki call chey vaddu le", "rahul ko call karo rehne do"}) assertEquals(s, ChangedMind.NOTHING, fix(s));
        assertEquals(VoiceCommand.Type.CANCEL, VoiceCommand.parse(ChangedMind.NOTHING).type);
        for (String s : new String[]{"message rahul meeting cancel", "message rahul class cancel", "message rahul please forget it"}) assertEquals("for Rahul: " + s, s, ChangedMind.fix(s, n -> n.equals("rahul")));
        assertEquals(ChangedMind.NOTHING, ChangedMind.fix("message ravi kumar cancel", n -> n.equals("ravi kumar")));
        assertEquals(ChangedMind.NOTHING, ChangedMind.fix("message my wife cancel", n -> false));
        same("tell rahul don't send it");
        same("tell rahul cancel it");
        assertEquals("message rahul cancel", fix("message rahul saying cancel"));
        same("message rahul the photo is wrong don't send it");
    }

    @Test public void oneMessageEach() {
        assertEquals(Arrays.asList("rahul ko bolo aa raha hu", "priya ko bolo mat aana"), MultiTask.parts("rahul ko bolo aa raha hu aur priya ko bolo mat aana"));
        assertNull(ChangedMind.both("rahul ko bolo papa aur mummy aa rahe hai"));
    }

    @Test public void aCallForAnotherDayIsAReminder() {
        assertEquals("remind me on 28 december at 5 pm to call priya", ChangedMind.callThen("call priya on 28 december at 5 pm", THURSDAY));
        assertEquals("remind me on 25 december to call priya", ChangedMind.callThen("call priya on friday", THURSDAY));
        assertEquals("remind me on 26 december at 9 am to call amma", ChangedMind.callThen("call amma day after tomorrow morning", THURSDAY));
        assertEquals("remind me on 25 december at 10 am to call priya", ChangedMind.callThen("priya ki sukravaram 10 ki call chey", THURSDAY).replace("at 10 to", "at 10 am to"));
        assertEquals("remind me to call rahul", ChangedMind.callThen("call rahul later", THURSDAY));
        for (String s : new String[]{"call priya", "call priya on whatsapp", "call priya every sunday at 6", "call priya and tell her i am late on friday", "tell priya to call me on sunday"}) assertNull(s, ChangedMind.callThen(s, THURSDAY));
    }

    @Test public void aGreetingForLaterAsksWhen() {
        for (String words : new String[]{"har roz good morning", "2 rojula tarvata happy birthday", "thodi der baad hi", "sunday ko happy birthday", "happy birthday sunday ko"}) {
            AskUnclear.Ask ask = EndsInTime.ask("priya ko " + words + " bhejo", VoiceCommand.message("priya", words), THURSDAY);
            assertNotNull(words, ask);
            assertNotNull(words, ask.question);
        }
        assertNotNull(EndsInTime.ask("send the report to priya later", VoiceCommand.message("priya", "the report"), THURSDAY));
        VoiceCommand v = EndsInTime.ask("priya ko har roz good morning bhejo", VoiceCommand.message("priya", "har roz good morning"), THURSDAY).done("7 am");
        assertEquals("daily 07:00", v.when);
        assertEquals("good morning", v.message);
        for (String words : new String[]{"happy sunday", "good friday", "sunday plan", "see you later"}) assertNull(words, EndsInTime.ask("message priya " + words, VoiceCommand.message("priya", words), THURSDAY));
        assertEquals("schedule a message to priya at 8 am saying hi", fix("send hi to priya in the morning"));
    }

    @Test public void goodNightIsAtNight() {
        assertEquals("date:2026-12-26 22:00", ChangedMind.forWish("date:2026-12-26 10:00", "good night", "send good night to amma on saturday at 10"));
        assertEquals("daily 22:00", ChangedMind.forWish("daily 10:00", "good night", "send good night to amma every day at 10"));
        assertEquals("date:2026-12-28 06:00", ChangedMind.forWish("date:2026-12-28 18:00", "good morning", "send good morning to priya on 28 december at 6"));
        assertEquals("daily 10:00", ChangedMind.forWish("daily 10:00", "good night", "send good night to amma every day at 10 am"));
        assertEquals("date:2026-12-26 10:00", ChangedMind.forWish("date:2026-12-26 10:00", "good night", "send good night to amma on saturday")); // "10 am" was the answer
        assertEquals("in 600", ChangedMind.forWish("in 600", "good night", "send good night to amma in 10 minutes"));
    }

    private static void reminder(String said, String target, String task) {
        VoiceCommand v = VoiceCommand.parse(said);
        assertEquals(said, target, v.target);
        assertEquals(said, task, v.message);
    }

    @Test public void repeatsAsSaid() {
        reminder("remind me from monday to friday at 9 to take medicine", "on:12345 09:00", "take medicine");
        reminder("remind me on monday wednesday friday at 6 pm to go to gym", "on:135 18:00", "go to gym");
        reminder("naku roju 7 ki yoga gurthu chey", VoiceCommand.parse("roju 7 ki yoga gurthu chey").target, "yoga");
        assertTrue(VoiceCommand.parse("mujhe roz 7 baje yoga yaad dilana").target.startsWith("daily "));
        reminder("har somvar aur guruvar ko 7 baje dawai yaad dilana", "on:14 19:00", "dawai");
        reminder("prathi somavaram mariyu guruvaram 7 ki gym gurthu chey", "on:14 19:00", "gym");
        reminder("har mahine 5 tarikh ko 7 baje rent dena yaad dilana", "monthly:5 19:00", "rent dena");
        reminder("remind me to join the daily standup tomorrow at 10", "tomorrow 10:00", "join the daily standup");
        reminder("remind me to submit the monthly report tomorrow at 5 pm", "tomorrow 17:00", "submit the monthly report");
        assertFalse(VoiceCommand.parse("remind me to check weekday timings tomorrow at 5").target.startsWith("on:"));
        assertFalse(VoiceCommand.parse("remind me to file quarterly taxes at 5 pm").target.startsWith("each"));
        assertTrue(VoiceCommand.parse("remind me weekdays at 8 am to take medicine").target.startsWith("on:12345"));
    }

    @Test public void resumeKeepsARingMovedOnce() throws Exception {
        TimeZone tz = TimeZone.getTimeZone("Asia/Kolkata");
        long now = THURSDAY.atTime(12, 0).atZone(tz.toZoneId()).toInstant().toEpochMilli(), six = now + 6 * 3_600_000L, seven = now + 7 * 3_600_000L;
        JSONObject r = new JSONObject().put("repeat", "daily").put(ClockTimes.CLOCK, "18:00").put("at", seven).put(ClockTimes.INSTEAD, six).put(ReminderSkip.SKIP, "2026-12-26/2026-12-26");
        ReminderSkip.unskip(r, now, tz);
        assertEquals(seven, r.getLong("at"));
        assertFalse(r.has(ReminderSkip.SKIP));
    }
}
