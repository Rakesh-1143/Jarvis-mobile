package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.time.LocalDateTime;
import org.junit.Test;

/** Greetings for a day, a part of the day or midnight, wherever they are said; "remind amma to …"; a photo for later. */
public class SendWhenTest {
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 24, 10, 0); // a Thursday

    private static String read(String t) {
        VoiceCommand v = SendWhen.read(t, new VoiceCommand(VoiceCommand.Type.UNKNOWN, t), NOW, VoiceCommand::parse);
        return v == null ? "none" : v.type + " " + v.target + "|" + v.message + "|" + v.when;
    }

    private static AskUnclear.Ask ask(String t) { return SendWhen.ask(t, t, new VoiceCommand(VoiceCommand.Type.UNKNOWN, t), NOW); }

    @Test public void aGreetingGoesAtItsOwnHour() {
        assertEquals("SEND_LATER priya|good morning|date:2026-12-26 08:00", read("priya ko parso good morning bhejna"));
        assertEquals("SEND_LATER priya|good night|date:2026-12-27 21:00", read("priya ki sunday ratri good night pampu"));
        assertEquals("SEND_LATER priya|good morning|tomorrow 08:00", read("kal subah priya ko good morning bhejna"));
        assertEquals("SEND_LATER priya|good night|date:2026-12-27 10:00", read("schedule good night to priya on sunday at 10")); // PM is put in before it is read back
        assertEquals("SEND_LATER priya|happy birthday|today 00:00", read("priya ki ardharatri happy birthday pampu"));
        assertEquals("tomorrow 08:00", VoiceCommand.parse("send good morning to priya tomorrow morning").when);
        assertEquals("tomorrow 08:00", VoiceCommand.parse("priya ko kal subah good morning bhejna").when);
    }

    @Test public void theTimeIsAskedWhenTheWordsHaveNone() {
        AskUnclear.Ask a = ask("priya ki ellundi happy birthday cheppu");
        assertEquals("What time on Saturday, 26 December, Boss?", a.question);
        assertEquals("schedule a message to priya on 26 december 2026 at 9 am saying happy birthday", a.complete("9 am"));
        assertNull(a.complete("hmm"));
        assertEquals("What time on Monday, 28 December, Boss?", ask("priya ko 28 tarikh ko happy birthday bhejna").question);
        assertEquals("What time on Saturday, 26 December, Boss?", ask("priya ko 2 din baad happy birthday bhejo").question);
        assertEquals("What time tomorrow, Boss?", ask("priya ko kal happy birthday bhejna").question);
        AskUnclear.Ask week = ask("priya ki next week message pampu nenu vasthunna ani");
        assertEquals("Which day next week, Boss?", week.question);
        assertEquals("schedule a message to priya on 30 december 2026 at 9 am saying nenu vasthunna", week.complete("wednesday"));
        assertEquals("schedule a message to priya on 28 december 2026 at 6 pm saying nenu vasthunna", week.complete("monday at 6 pm"));
        assertNull(week.complete("at 6"));
    }

    @Test public void todayAloneIsNow() {
        assertEquals("SEND_MESSAGE priya|happy birthday|", read("priya ko aaj happy birthday bhejo"));
    }

    @Test public void daysInTheWordsStayThere() {
        for (String t : new String[]{"priya ko kal aana bolo", "tell priya the party is on friday night", "message priya see you on friday", "send hi to priya", "good morning priya", "remind me tomorrow to send hi to priya", "priya ko roz good morning bhejo"}) {
            assertEquals(t, "none", read(t));
            assertNull(t, ask(t));
        }
        assertEquals("SEND_MESSAGE see you on friday", VoiceCommand.parse("message priya see you on friday").type + " " + VoiceCommand.parse("message priya see you on friday").message);
    }

    @Test public void anotherTimeInTheAnswer() {
        assertEquals("tomorrow 09:00", SendWhen.otherTime("tomorrow 08:00", "no, at 9"));
        assertEquals("date:2026-12-27 22:30", SendWhen.otherTime("date:2026-12-27 21:00", "make it 10 30"));
        assertEquals("tomorrow 07:00", SendWhen.otherTime("tomorrow 08:00", "subah 7 baje"));
        assertEquals("tomorrow 18:00", SendWhen.otherTime("tomorrow 08:00", "at 6 pm"));
        for (String a : new String[]{"yes", "no", "cancel", "", "on friday at 9"}) assertNull(a, SendWhen.otherTime("tomorrow 08:00", a));
        assertNull("in 10 minutes has no clock time", SendWhen.otherTime("in 600", "at 9"));
    }

    // ---------- remind somebody else ----------

    private static String them(String t) {
        VoiceCommand v = SendWhen.remindThem(t, NOW);
        return v == null ? "none" : v.type + " " + v.target + "|" + v.message + "|" + v.when;
    }

    @Test public void remindingSomebodyElseIsAMessage() {
        assertEquals("SEND_MESSAGE priya|please remember to call me|", them("remind priya to call me"));
        assertEquals("SEND_MESSAGE priya|please remember to call me tomorrow|", them("remind priya to call me tomorrow"));
        assertEquals("SEND_LATER amma|please remember to take medicine|today 20:00", them("remind amma to take medicine at 8 pm"));
        assertEquals("SEND_LATER amma|please remember to take medicine|today 20:00", them("remind amma at 8 pm to take medicine"));
        assertEquals("SEND_LATER amma|please remember to take your medicine|daily 20:00", them("remind amma to take her medicine every day at 8 pm"));
        assertEquals("SEND_LATER priya|please remember to call me|tomorrow~ 05:00", them("remind priya to call me tomorrow at 5"));
        assertEquals("SEND_MESSAGE ravi kumar|please remember to bring the keys|", them("remind ravi kumar to bring the keys"));
        assertEquals("SEND_MESSAGE ravi|please remember the meeting tomorrow|", them("remind ravi about the meeting tomorrow"));
        assertEquals("the time belongs to the meeting", "SEND_MESSAGE ravi|please remember that the meeting is at 5|", them("remind ravi that the meeting is at 5"));
        assertEquals("the one messaged last", VoiceCommand.Type.REPLY, SendWhen.remindThem("remind her to call me", NOW).type);
    }

    @Test public void remindMeStaysMine() {
        for (String t : new String[]{"remind me to call priya", "remind me at 5 to call priya", "remind us to eat", "remind me tomorrow", "remind everyone to come", "remind priya", "open the reminders"}) assertEquals(t, "none", them(t));
        assertEquals(VoiceCommand.Type.REMINDER, VoiceCommand.parse("remind me at 5 to call priya").type);
    }

    // ---------- things that are no words ----------

    @Test public void aPhotoForLaterIsAReminder() {
        for (String[] s : new String[][]{{"send photo to priya in the evening", "remind me at 6 pm to send photo to priya"}, {"send the pdf to ravi tomorrow at 9", "remind me tomorrow at 9 am to send the pdf to ravi"},
                {"send my location to priya at 6 pm", "remind me at 6 pm to send my location to priya"}, {"priya ko kal photo bhejna", "remind me tomorrow to send photo to priya"}}) {
            AskUnclear.Ask a = SendWhen.thing(s[0], NOW);
            assertNotNull(s[0], a);
            assertTrue(a.question, a.question.startsWith("I can't send that later"));
            assertEquals(s[0], s[1].replace("9 am", "9"), a.complete("yes").replace("9 am", "9"));
            assertNull(a.complete("no"));
        }
        for (String t : new String[]{"send photo to priya", "send hi to priya at 6 pm", "send happy birthday to priya tomorrow", "open photos", "send the photo to priya today"}) assertNull(t, SendWhen.thing(t, NOW));
    }
}
