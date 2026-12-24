package com.growthos.jarvis;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.time.LocalDate;
import java.util.Arrays;
import org.junit.Test;

/** "send ravi happy birthday tomorrow at 9 am" is never words to send now ({@link EndsInTime}). */
public class EndsInTimeTest {
    private static final LocalDate THURSDAY = LocalDate.of(2026, 12, 24);

    private static AskUnclear.Ask ask(String words) { return ask("", words); }
    private static AskUnclear.Ask ask(String heard, String words) { return EndsInTime.ask(heard, VoiceCommand.message("ravi", words), THURSDAY); }
    private static String is(VoiceCommand c) { return c == null ? null : c.type + ":" + c.message + (c.when.isEmpty() ? "" : "@" + c.when); }

    @Test public void aWishWithATimeIsScheduledWithoutAQuestion() {
        String[][] all = {
                {"happy birthday tomorrow at 9 am", "happy birthday@tomorrow 09:00"}, {"Happy Birthday tomorrow at 9 a.m.", "Happy Birthday@tomorrow 09:00"},
                {"good night at 10 pm", "good night@today 22:00"}, {"happy new year at midnight", "happy new year@today 00:00"},
                {"good morning in 10 minutes", "good morning@in 600"}, {"happy new year on friday at 9 am", "happy new year@tomorrow 09:00"},
                {"happy birthday kal subah 9 baje", "happy birthday@tomorrow 09:00"}, {"kal subah 9 baje happy birthday", "happy birthday@tomorrow 09:00"},
                {"janamdin mubarak ho kal shaam 6 baje", "janamdin mubarak ho@tomorrow 18:00"},
                {"happy birthday repu udayam 9 ki", "happy birthday@tomorrow 09:00"}, {"happy birthday repu 9 am ki", "happy birthday@tomorrow 09:00"},
                {"puttinaroju subhakankshalu repu udayam 9 gantalaku", "puttinaroju subhakankshalu@tomorrow 09:00"},
        };
        for (String[] a : all) {
            AskUnclear.Ask k = ask(a[0]);
            assertNotNull(a[0], k);
            assertNull(a[0], k.question);
            assertEquals(a[0], "SEND_LATER:" + a[1], is(k.done("")));
        }
        assertEquals("SEND_LATER:పుట్టినరోజు శుభాకాంక్షలు@tomorrow 09:00", is(ask("రవికి మెసేజ్ పంపు పుట్టినరోజు శుభాకాంక్షలు రేపు ఉదయం 9 గంటలకు", "పుట్టినరోజు శుభాకాంక్షలు రేపు ఉదయం 9 గంటలకు").done("")));
        assertEquals("SEND_LATER:जन्मदिन मुबारक@tomorrow 09:00", is(ask("रवि को मैसेज भेजो जन्मदिन मुबारक कल सुबह 9 बजे", "जन्मदिन मुबारक कल सुबह 9 बजे").done("")));
    }

    @Test public void aTimeThatMayBelongToTheWordsAsks() {
        AskUnclear.Ask k = ask("the meeting is tomorrow at 9");
        assertEquals("Send it tomorrow at 9, Boss, or now?", k.question);
        for (String now : new String[]{"now", "abhi", "ippudu", "अभी", "ఇప్పుడు", "send it now"}) {
            assertEquals(now, "SEND_MESSAGE:the meeting is tomorrow at 9", is(k.done(now)));
            assertTrue("not asked twice", k.done(now).sendAsSaid);
            assertNull(EndsInTime.ask("", k.done(now), THURSDAY));
        }
        // sent later, it keeps the time: "the meeting is" alone says nothing
        for (String later : new String[]{"tomorrow", "kal", "repu", "tomorrow at 9", "not now", "later"}) assertEquals(later, "SEND_LATER:the meeting is tomorrow at 9@tomorrow~ 09:00", is(k.done(later)));
        for (String unclear : new String[]{"yes", "hmm", "now or tomorrow"}) assertNull(unclear, k.done(unclear));
        assertEquals("SEND_LATER:bring milk@today 18:00", is(ask("bring milk at 6 pm").done("later")));
        assertEquals("Send it tomorrow at 9, Boss, or now?", ask("meeting repu 9 ki").question);
        assertEquals("Send it tomorrow at 9, Boss, or now?", ask("meeting kal 9 baje").question);
    }

    @Test public void aTimeInsideTheWordsIsLeftAlone() {
        for (String s : new String[]{"main kal 9 baje aaunga", "meeting kal 9 baje hai", "shaam 6 baje milte hain", "nenu repu 9 ki vastanu", "meeting repu 9 ki undi", "kal 9 baje aana",
                "i will reach in 10 minutes", "i will come tomorrow", "see you tomorrow morning", "happy to see you tomorrow", "i am at home", "buy 5 eggs", "hi", "room 9"}) assertNull(s, ask(s));
    }

    @Test public void aWishWithOnlyADayAsksTheTime() {
        for (String s : new String[]{"happy birthday tomorrow", "kal happy birthday", "tomorrow happy birthday", "happy birthday repu", "happy birthday tomorrow morning"}) {
            assertEquals(s, "What time tomorrow, Boss?", ask(s).question);
            for (String a : new String[]{"9 am", "subah 9 baje", "udayam 9 ki"}) assertEquals(s, "SEND_LATER:happy birthday@tomorrow 09:00", is(ask(s).done(a)));
            assertNull(ask(s).done("hmm"));
        }
        assertEquals("SEND_LATER:happy birthday@tomorrow 09:00", is(ask("happy birthday tomorrow morning").done("9")));
    }

    @Test public void aLaterDayIsUsed() {
        AskUnclear.Ask k = ask("happy new year on monday at 9 am");
        assertNull(k.question); // read back before it is scheduled
        assertEquals("SEND_LATER:happy new year@date:2026-12-28 09:00", is(k.done("")));
        k = ask("the meeting is on monday at 9 am");
        assertEquals("Send it on Monday, 28 December at 9 am, Boss, or now?", k.question);
        assertEquals("SEND_MESSAGE:the meeting is on monday at 9 am", is(k.done("now")));
    }

    @Test public void textMessagesAskToo() {
        VoiceCommand sms = VoiceCommand.parse("send sms to ravi happy birthday tomorrow at 9 am");
        assertEquals("SMS:happy birthday tomorrow at 9 am", is(sms));
        AskUnclear.Ask k = EndsInTime.ask("", sms, THURSDAY);
        assertEquals("Send it on WhatsApp tomorrow at 9 am, Boss, or as a text now?", k.question);
        assertEquals("SMS:happy birthday", is(k.done("text now")));
        assertEquals("SEND_LATER:happy birthday@tomorrow 09:00", is(k.done("whatsapp tomorrow")));
    }

    @Test public void theTimeAfterTheVerb() {
        for (String s : new String[]{"ravi ko happy birthday bhejo kal subah 9 baje", "ravi ki happy birthday pampu repu udayam 9 ki"}) assertEquals(s, "SEND_LATER:happy birthday@tomorrow 09:00", is(VoiceCommand.parse(s)));
    }

    @Test public void twoNamesThenTheWords() {
        java.util.List<String> saved = Arrays.asList("Amma", "Nanna", "Ravi Kumar");
        assertArrayEquals(new String[]{"amma and nanna", "Happy anniversary"}, Recipients.namesThenWords(new String[]{"amma", "and nanna Happy anniversary"}, saved));
        assertArrayEquals(new String[]{"amma and nanna and ravi kumar", "hi"}, Recipients.namesThenWords(new String[]{"amma", "nanna and ravi kumar hi"}, saved));
        assertNull(Recipients.namesThenWords(new String[]{"amma", "nanna has fever"}, saved));
        assertNull(Recipients.namesThenWords(new String[]{"amma", "and priya hi"}, saved));
        assertFalse(EndsInTime.timeOnly("happy birthday tomorrow at 9"));
        assertTrue(EndsInTime.timeOnly("tomorrow at 9"));
    }
}
