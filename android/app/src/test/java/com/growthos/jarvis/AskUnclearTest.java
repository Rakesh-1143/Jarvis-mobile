package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;

/** Commands that can be read two ways get one short question, in English, Hinglish and Telugu ({@link AskUnclear}). */
public class AskUnclearTest {
    /** A Thursday, 9:30 in the morning. */
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 24, 9, 30);

    private static AskUnclear.Ask ask(String said) { return AskUnclear.of(said, VoiceCommand.parse(said), NOW); }
    private static String question(String said) { AskUnclear.Ask a = ask(said); return a == null ? null : a.question; }
    private static String answer(String said, String answer) { AskUnclear.Ask a = ask(said); assertNotNull(said, a); return a.complete(answer); }
    private static String reads(String said) { VoiceCommand c = VoiceCommand.parse(said); return c.type + ":" + c.target; }

    @Test public void timerWithoutAUnitAsksWhich() {
        for (String s : new String[]{"timer for 5", "timer 5", "set a timer for 5", "set a timer for five", "start a timer for 5",
                "5 ka timer lagao", "paanch ka timer lagao", "timer lagao 5", "पांच का टाइमर लगाओ",
                "5 ki timer pettu", "aidu timer pettu", "timer pettu 5", "5 టైమర్ పెట్టు", "ఐదు టైమర్ పెట్టు"}) {
            assertEquals(s, "5 minutes or 5 seconds, Boss?", question(s));
            for (String m : new String[]{"minutes", "minute", "मिनट", "nimishalu", "నిమిషాలు"}) assertEquals(s + " > " + m, "TIMER:300", reads(answer(s, m)));
            assertEquals(s, "TIMER:5", reads(answer(s, "seconds")));
            assertEquals(s, "TIMER:600", reads(answer(s, "10 minutes")));
            for (String no : new String[]{"hmm", "yes", "minutes or seconds", "not minutes"}) assertNull(s + " > " + no, answer(s, no));
        }
        assertEquals("set a timer for 5 minutes and turn on the torch", answer("timer for 5 and turn on the torch", "minutes"));
    }

    @Test public void clearTimersAskNothing() {
        for (String s : new String[]{"timer for 5 minutes", "timer for half an hour", "5 minute ka timer lagao", "5 nimishala timer pettu", "timer for maggi",
                "start a timer for eggs", "timer for five people", "cancel the timer", "timer kitna bacha hai"}) assertNull(s, question(s));
        assertEquals("TIMER:150", reads("dhai minute ka timer"));
        assertEquals("TIMER:90", reads("dedh minute ka timer lagao"));
        assertEquals("TIMER:300", reads(AskMissing.complete(AskMissing.Kind.TIMER, "timer pettu", "aidu nimishalu")));
    }

    @Test public void screenTimeoutLongerAndShorter() {
        for (String s : new String[]{"screen timeout badhao", "increase the screen timeout", "screen timeout penchu", "screen time out badha do", "display timeout badhao",
                "keep the screen on longer", "screen jaldi band ho jata hai", "स्क्रीन टाइमआउट बढ़ाओ", "స్క్రీన్ టైమౌట్ పెంచు"}) assertEquals(s, "SCREEN_TIMEOUT:up", reads(s));
        for (String s : new String[]{"screen timeout kam karo", "reduce screen timeout", "screen timeout taggichu", "స్క్రీన్ టైమ్ అవుట్ తగ్గించు"}) assertEquals(s, "SCREEN_TIMEOUT:down", reads(s));
        assertEquals("SCREEN_TIMEOUT:120", reads("screen timeout 2 minutes"));
        assertEquals(60, DeviceControl.timeoutStep(30, true));
        assertEquals(120, DeviceControl.timeoutStep(90, true));
        assertEquals(1800, DeviceControl.timeoutStep(1800, true));
        assertEquals(60, DeviceControl.timeoutStep(90, false));
        assertEquals(15, DeviceControl.timeoutStep(15, false));
        VoiceCommand more = AfterThat.next(VoiceCommand.parse("screen timeout badhao"), "screen timeout badhao", "aur badhao", VoiceCommand.parse("aur badhao"), "");
        assertEquals("SCREEN_TIMEOUT:up", more.type + ":" + more.target);
    }

    @Test public void screenTimeoutWithoutALengthAsks() {
        for (String s : new String[]{"screen timeout", "screen timeout set karo", "screen timeout change karo", "screen timeout pettu", "screen timeout 45 minutes"}) {
            assertTrue(s, question(s).startsWith("How long should the screen stay on"));
            for (String a : new String[]{"2 minutes", "2", "do minute", "rendu nimishalu"}) assertEquals(s + " > " + a, "SCREEN_TIMEOUT:120", reads(answer(s, a)));
            assertNull(answer(s, "30")); // minutes or seconds
            assertNull(answer(s, "2 hours"));
        }
        assertEquals("How long should the screen stay on, Boss? From 15 seconds to 30 minutes.", question("change screen timeout")); // it opened the Display page and left the rest to the owner
    }

    @Test public void messageForTomorrowAsksTheTimeAndIsNotSentNow() {
        for (String s : new String[]{"kal ravi ko message bhejo happy birthday", "ravi ko kal message bhejo happy birthday", "tomorrow send ravi happy birthday",
                "tomorrow message ravi happy birthday", "send ravi a message tomorrow saying happy birthday", "repu ravi ki message pampu happy birthday",
                "repu ravi ki happy birthday ani message pampu", "रवि को कल मैसेज भेजो happy birthday", "రేపు రవికి మెసేజ్ పంపు happy birthday"}) {
            assertEquals(s, "What time tomorrow, Boss?", question(s));
            for (String a : new String[]{"9 am", "subah 9 baje", "udayam 9 ki", "ఉదయం 9 గంటలకు"}) {
                VoiceCommand c = VoiceCommand.parse(answer(s, a));
                assertEquals(s + " > " + a, VoiceCommand.Type.SEND_LATER, c.type);
                assertTrue(c.target, c.target.contains("ravi"));
                assertTrue(answer(s, a), answer(s, a).endsWith("tomorrow at 9 am saying happy birthday"));
            }
            assertNull(answer(s, "hmm"));
            assertNull(answer(s, "yes"));
        }
        assertEquals("in the evening: at 6 PM, read back first", "SEND_LATER tomorrow 18:00", VoiceCommand.parse("kal shaam ravi ko message bhejo hi").type + " " + VoiceCommand.parse("kal shaam ravi ko message bhejo hi").when);
        // the other person gets the words in the script they were said in
        assertTrue(answer("రేపు రవికి మెసేజ్ పంపు నేను వస్తాను", "9 am").endsWith("saying నేను వస్తాను"));
        assertEquals(VoiceCommand.Type.SEND_LATER, VoiceCommand.parse("kal subah 9 baje ravi ko message bhejo happy birthday").type);
    }

    @Test public void tomorrowInsideTheWordsIsPartOfTheMessage() {
        for (String s : new String[]{"message ravi i will come tomorrow", "ravi ko message bhejo kal aaunga", "ravi ki message pampu repu vastanu ani", "tell ravi tomorrow is a holiday",
                "ravi ko message bhejo ki kal milte hain", "kal ravi aaya tha", "tomorrow is ravi's birthday"}) assertNull(s, question(s));
    }

    @Test public void alarmForOneDayAsksEveryWeekOrOnce() {
        for (String s : new String[]{"set alarm for monday 7 am", "set an alarm for 7 am on monday", "set alarm for next monday 7 am", "wake me up on monday at 7 am",
                "somvar ko subah 7 baje alarm lagao", "monday ko 7 baje ka alarm lagao", "somavaram 7 ki alarm pettu", "सोमवार को 7 बजे अलार्म लगाओ", "సోమవారం 7 గంటలకు అలారం పెట్టు"}) {
            assertEquals(s, "Every Monday, Boss, or a reminder just once?", question(s));
            for (String a : new String[]{"every monday", "har somvar", "prathi somavaram"}) {
                VoiceCommand c = VoiceCommand.parse(answer(s, a));
                assertEquals(s + " > " + a, "ALARM:07:00:weekly:2", c.type + ":" + c.target + ":" + c.message);
            }
            for (String a : new String[]{"just once", "only this monday", "sirf ek baar", "okkasari"}) assertEquals(s + " > " + a, "REMINDER_PLAN:dow:1 07:00", reads(answer(s, a)));
            assertNull(answer(s, "yes"));
            assertEquals("no answer: it still rings that day", "weekly:2", ask(s).otherwise().message);
        }
        assertEquals("What time on Monday, Boss?", question("set an alarm for monday"));
        assertEquals("Every Monday, Boss, or a reminder just once?", question(answer("set an alarm for monday", "7 am")));
    }

    @Test public void alarmTheClockCanDoAsksNothing() {
        for (String s : new String[]{"set alarm for thursday 11 am", "set an alarm for friday 7 am"}) { // the next 11 AM and 7 AM are on those days
            assertNull(s, ask(s).question);
            assertEquals("", VoiceCommand.parse(ask(s).complete("")).message);
        }
        assertNotNull(question("set alarm for thursday 7 am")); // already past today
        for (String s : new String[]{"set an alarm for 7 am every monday", "set alarm for mondays at 7 am", "set alarm for weekdays 7 am", "set an alarm for 7 am"}) assertNull(s, ask(s));
        assertEquals("weekly:2", VoiceCommand.parse("har somvar 7 baje alarm lagao").message);
        assertEquals("weekly:2", VoiceCommand.parse("prathi somavaram 6 ki alarm pettu").message);
    }

    @Test public void reminderOfNothingAsksWhat() {
        for (String s : new String[]{"remind me at 6 pm", "remind me tomorrow at 9 am", "repu 9 ki gurthu cheyyi", "kal 9 baje yaad dilana", "remind me in 10 minutes"}) {
            assertEquals(s, "What should I remind you about, Boss?", question(s));
            VoiceCommand plain = VoiceCommand.parse(s), done = ask(s).done("to call amma");
            assertEquals(s, plain.type + plain.target + plain.when + "call amma", done.type + done.target + done.when + done.message);
            assertEquals("పాలు తేవాలి", ask(s).done("పాలు తేవాలి అని").message);
            assertEquals("reminder", ask(s).done("nothing").message);
            assertNull(ask(s).done("cancel"));
            assertEquals("no answer: never lost", plain.target, ask(s).otherwise().target);
        }
        assertNull(question("remind me at 6 pm to call amma"));
        for (String s : new String[]{"remind me tomorrow", "kal yaad dilana", "repu gurthu cheyyi"}) {
            assertEquals(s, "What should I remind you about tomorrow, Boss?", question(s));
            assertEquals("tomorrow 09:00/pay rent", ask(s).done("pay rent").target + "/" + ask(s).done("pay rent").message);
        }
        assertEquals("remind me tomorrow at 9", AskMissing.complete(AskMissing.Kind.REMINDER, "నాకు గుర్తు చేయి", "రేపు 9 కి"));
        assertEquals("remind me tomorrow at 9", AskMissing.complete(AskMissing.Kind.REMINDER, "मुझे याद दिलाना", "कल 9 बजे"));
        assertEquals(AskMissing.Kind.CANCEL_ALARM, AskMissing.bare("cancel tomorrow's alarm"));
    }

    @Test public void everyNameGetsTheMessage() {
        List<String> saved = Arrays.asList("Amma", "Nanna", "Ravi", "Ravi Kumar", "Mohammed Ali");
        assertEquals(Arrays.asList("amma", "nanna", "ravi"), Recipients.split("amma nanna and ravi", saved));
        assertEquals(Arrays.asList("amma", "nanna", "ravi"), Recipients.split("amma ko nanna ko aur ravi", saved));
        assertEquals(Arrays.asList("amma", "mohammed ali", "ravi kumar"), Recipients.split("amma mohammed ali and ravi kumar", saved));
        assertEquals(Arrays.asList("amma priya", "ravi"), Recipients.split("amma priya and ravi", saved)); // Priya isn't saved: kept as said
        assertEquals(Arrays.asList("ravi kumar"), Recipients.split("ravi kumar", saved));
        VoiceCommand c = VoiceCommand.parse("amma nanna aur ravi ko hi bhejo");
        assertEquals("SEND_MESSAGE:hi", c.type + ":" + c.message);
        assertEquals(Arrays.asList("amma", "nanna", "ravi"), Recipients.split(c.target, saved));
    }

    private static String tomorrow(String said, String answer) {
        AskUnclear.Ask a = AskUnclear.of(said, VoiceCommand.parse(said), java.time.LocalDateTime.of(2026, 12, 24, 9, 30));
        assertNotNull(said, a);
        assertEquals(said, "What time tomorrow, Boss?", a.question);
        VoiceCommand v = VoiceCommand.parse(a.complete(answer));
        return v.type + ":" + v.target + ":" + v.message + "@" + v.when;
    }

    @Test public void theDayAfterTheNameIsNotLost() {
        assertEquals("SEND_LATER:amma:happy birthday@tomorrow 09:00", tomorrow("send happy birthday to amma tomorrow", "9 am"));
        assertEquals("tomorrow 08:00", VoiceCommand.parse("send happy birthday to amma tomorrow morning").when);
        assertEquals("SEND_LATER:amma:@tomorrow 09:00", tomorrow("send a message to amma tomorrow", "9 am"));
        assertEquals("SEND_LATER:amma:@tomorrow 09:00", tomorrow("kal amma ko message bhejo", "9 am"));
        assertEquals("SEND_LATER:amma aur nanna:hi@tomorrow 09:00", tomorrow("kal amma aur nanna ko message bhejo hi", "9 am"));
        for (String now : new String[]{"message ravi see you tomorrow", "text ravi tomorrow never comes", "send ravi i am going to goa tomorrow", "send happy birthday to amma", "send 500 to ravi tomorrow"})
            assertNull(now, AskUnclear.of(now, VoiceCommand.parse(now), java.time.LocalDateTime.of(2026, 12, 24, 9, 30)));
    }
}
