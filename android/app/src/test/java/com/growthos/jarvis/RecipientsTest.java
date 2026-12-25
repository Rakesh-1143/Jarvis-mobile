package com.growthos.jarvis;

import static org.junit.Assert.*;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Test;

/** Several chats in one spoken message, and the words Jarvis says before and after sending to them. */
public class RecipientsTest {
    private static List<String> l(String... s) { return Arrays.asList(s); }

    @Test public void splitsTwoOrThreeNames() {
        assertEquals(l("rahul", "priya"), Recipients.split("rahul and priya"));
        assertEquals(l("rahul", "priya", "amit"), Recipients.split("rahul, priya and amit"));
        assertEquals(l("rahul", "priya", "amit"), Recipients.split("rahul, priya, amit"));
        assertEquals(l("rahul", "priya"), Recipients.split("rahul aur priya"));
        assertEquals(l("rahul", "priya"), Recipients.split("rahul & priya"));
        assertEquals(l("rahul", "family group"), Recipients.split("rahul and the family group"));
        assertEquals(l("rahul", "priya"), Recipients.split("to rahul and priya"));
    }

    @Test public void oneNameStaysOne() {
        assertEquals(l("family group"), Recipients.split("family group"));
        assertEquals(l("ravi kumar"), Recipients.split("ravi kumar"));
        assertEquals(l("sandy"), Recipients.split("sandy")); // "and" inside a word is not a split
        assertEquals(l("rahul and group"), Recipients.split("rahul and group")); // "group" alone names nobody
        assertTrue(Recipients.split("").isEmpty());
        assertTrue(Recipients.split(null).isEmpty());
    }

    @Test public void theSameNameTwiceIsOneRecipient() {
        assertEquals(l("rahul"), Recipients.split("rahul and rahul"));
    }

    @Test public void moreThanThreeAreKeptSoTheCallerCanSaySo() {
        assertEquals(4, Recipients.split("a1 and b2 and c3 and d4").size());
        assertEquals(3, Recipients.MAX);
        assertEquals("Boss, I can message up to 3 chats at a time. Please name fewer.", Recipients.tooMany());
    }

    @Test public void aContactSavedAsTheWholeNameIsOnePerson() {
        assertTrue(Recipients.wholeName("tom and jerry", l("Tom and Jerry", "Rahul")));
        assertTrue(Recipients.wholeName("tom and jerry", l("Tom & Jerry")));
        assertFalse(Recipients.wholeName("rahul and priya", l("Rahul", "Priya")));
        assertFalse(Recipients.wholeName("", l("Rahul")));
    }

    @Test public void confirmationNamesEveryChatExactlyAsItReads() {
        assertEquals("Send 'good night' to Family ❤️, Boss?", Recipients.confirm("good night", l("Family ❤️")));
        assertEquals("Send 'I'm running late' to Rahul Sharma and Priya, Boss?", Recipients.confirm("I'm running late ", l("Rahul Sharma", "Priya")));
        assertEquals("Send 'hi' to Family ❤️, Rahul Sharma and Office Friends, Boss?", Recipients.confirm("hi", l("Family ❤️", "Rahul Sharma", "Office Friends")));
    }

    @Test public void summarySaysWhatWentWhere() {
        assertEquals("Sent to Rahul and Priya, Boss.", Recipients.summary(l("Rahul", "Priya"), Collections.emptyList()));
        assertEquals("Sent to Rahul. Not sent to Priya and Amit, Boss.", Recipients.summary(l("Rahul"), l("Priya", "Amit")));
        assertEquals("Boss, nothing was sent to Family ❤️.", Recipients.summary(Collections.emptyList(), l("Family ❤️")));
        assertEquals("Boss, nothing was sent.", Recipients.summary(Collections.emptyList(), Collections.emptyList()));
    }

    @Test public void notFoundNamesBothPlacesLooked() {
        assertEquals("Boss, I couldn't find family group in your contacts or WhatsApp chats.", Recipients.notFound("family group "));
    }

    @Test public void duplicateTargetsGetTheMessageOnce() {
        List<ChatSend.Target> t = ChatSend.dedupe(Arrays.asList(new ChatSend.Target("Rahul", "91"), new ChatSend.Target("Family ❤️", null), new ChatSend.Target("Rahul", "91")));
        assertEquals(2, t.size());
        assertEquals("Family ❤️", t.get(1).label);
    }

    private static String more(String said, String... saved) {
        VoiceCommand c = VoiceCommand.parse(said);
        String[] all = Recipients.moreNames(c.target, c.message, n -> { for (String s : saved) if (AppMatcher.norm(s).equals(n)) return true; return false; });
        return all == null ? "only " + c.target : Recipients.split(all[0], l(saved)) + " " + all[1];
    }

    @Test public void everyNameWithItsOwnKiGetsTheGreeting() {
        String[] saved = {"Amma", "Nanna", "Ravi"};
        for (String s : new String[]{"amma ki nanna ki hi pampu", "amma ki nanna ki hi ani pampu", "amma ki nanna ki hi ani message pampu", "amma ki nannaki hi pampu",
                "amma ko nanna ko hi bhejo", "amma ko aur nanna ko hi bhejo", "amma ku nanna ku hi pampu", "amma ki mariyu nanna ki hi pampu", "amma ki inka nanna ki hi pampu",
                "whatsapp lo amma ki nanna ki hi pampu", "amma ki nanna gariki hi pampu"}) assertEquals(s, "[amma, nanna] hi", more(s, saved));
        assertEquals("[amma, nanna] good morning", more("amma ki nanna ki good morning pampu", saved));
        assertEquals("[amma, nanna, ravi] hi", more("amma ki nanna ki ravi ki hi pampu", saved));
        assertEquals("[amma, nanna] nenu vastunna", more("amma ki mariyu nanna ki nenu vastunna ani pampu", saved));
        assertEquals("[amma, nanna]", Recipients.split("amma ki nanna", l(saved)).toString()); // "amma ki nanna ki message pampu"
        assertEquals("[amma, nanna] హాయ్", Recipients.split(Recipients.moreNames("amma", "నాన్నకి హాయ్", "nanna"::equals)[0]) + " "
                + Recipients.moreNames("amma", "నాన్నకి హాయ్", "nanna"::equals)[1]);
    }

    @Test public void wordsAboutSomeoneStayWordsForOnePerson() {
        String[] saved = {"Amma", "Nanna", "Ravi"};
        for (String s : new String[]{"amma ki hi pampu", "amma ki nanna ki bagoledu ani pampu", "amma ki inka nanna ki bagoledu ani pampu", "amma ki nanna ki thanks cheppu ani pampu",
                "amma ki gym ki vastunna ani pampu", "ravi ki birthday ki happy birthday pampu", "amma ko nanna ko lene jana hai bhejo"})
            assertTrue(s + " > " + more(s, saved), more(s, saved).startsWith("only "));
        assertEquals("only amma", more("amma ki nanna ki hi pampu", "Amma")); // Nanna is not saved: read back as heard
    }

    @Test public void aLaterMessageKeepsItsTimeForEveryName() {
        VoiceCommand c = VoiceCommand.parse("repu 9 ki amma ki nanna ki hi pampu");
        String[] all = Recipients.moreNames(c.target, c.message, "nanna"::equals);
        VoiceCommand v = EndsInTime.to(c, all[0], all[1]);
        assertEquals(VoiceCommand.Type.SEND_LATER, v.type);
        assertEquals("amma and nanna|hi|" + c.when, v.target + "|" + v.message + "|" + v.when);
    }

    @Test public void aTimeBeforeSeveralNamesIsKept() {
        for (String s : new String[]{"kal subah 9 baje amma aur nanna ko message bhejo good morning", "kal subah 9 baje amma aur nanna ko good morning bhejo",
                "repu udayam 9 ki amma mariyu nanna ki message pampu good morning"}) {
            VoiceCommand c = VoiceCommand.parse(s);
            assertEquals(s, "SEND_LATER|tomorrow 09:00|[amma, nanna]|good morning", c.type + "|" + c.when + "|" + Recipients.split(c.target) + "|" + c.message);
        }
    }
}
