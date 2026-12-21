package com.growthos.jarvis;

import static org.junit.Assert.*;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Test;

/** Matching a spoken chat name to WhatsApp chat titles as they read, with or without the word "group". */
public class ChatNamesTest {
    private static List<String> l(String... s) { return Arrays.asList(s); }

    @Test public void groupSaidOrNotFindsTheTitleAsItReads() {
        List<String> titles = l("Rahul Sharma", "Family ❤️", "Office Friends", "Gym Group");
        assertEquals(l("Family ❤️"), ChatNames.matches("family group", titles));
        assertEquals(l("Family ❤️"), ChatNames.matches("the family group", titles));
        assertEquals(l("Family ❤️"), ChatNames.matches("family", titles));
        assertEquals(l("Gym Group"), ChatNames.matches("gym", titles));
        assertEquals(l("Gym Group"), ChatNames.matches("gym group", titles));
        assertEquals(l("Office Friends"), ChatNames.matches("office friends wala group", titles));
        assertEquals(l("Office Friends"), ChatNames.matches("officefriends", titles));
    }

    @Test public void anExactTitleWinsOverTitlesThatOnlyHoldTheWord() {
        List<String> titles = l("Sharma Family", "Family", "Family Trip 2024");
        assertEquals(l("Family"), ChatNames.matches("family group", titles));
    }

    @Test public void twoTitlesHoldingTheWordAreBothGivenSoJarvisAsks() {
        List<String> titles = l("Sharma Family", "Family Trip 2024", "College");
        assertEquals(l("Sharma Family", "Family Trip 2024"), ChatNames.matches("family group", titles));
    }

    @Test public void noGuessingFromSoundsOrPartsOfWords() {
        List<String> titles = l("Familia", "Families abroad", "Fam Jam");
        assertTrue(ChatNames.matches("family group", titles).isEmpty());
        assertTrue(ChatNames.matches("group", l("Family Group")).isEmpty()); // "group" alone names no chat
        assertTrue(ChatNames.matches("", titles).isEmpty());
        assertTrue(ChatNames.matches("family", Collections.singletonList("❤️❤️")).isEmpty()); // emoji-only titles never match
    }

    @Test public void theSameTitleTwiceOnScreenCountsOnce() {
        assertEquals(l("Family ❤️"), ChatNames.matches("family", l("Family ❤️", "Family ❤️")));
    }

    @Test public void saysGroup() {
        assertTrue(ChatNames.saysGroup("family group"));
        assertTrue(ChatNames.saysGroup("the office grp"));
        assertTrue(ChatNames.saysGroup("family group ko"));
        assertFalse(ChatNames.saysGroup("rahul"));
        assertFalse(ChatNames.saysGroup("groupon support"));
        assertFalse(ChatNames.saysGroup(null));
    }

    @Test public void searchWordsDropEmojiAndFiller() {
        assertEquals("family", ChatNames.query("the family group"));
        assertEquals("Family", ChatNames.query("Family ❤️"));
        assertEquals("Office Friends", ChatNames.query("Office Friends"));
        assertEquals("❤️", ChatNames.query("❤️")); // nothing else to search for
        assertEquals("परिवार", ChatNames.query("परिवार group"));
    }

    @Test public void whichChatNamesEveryTitle() {
        assertEquals("Boss, 2 WhatsApp chats match family: Sharma Family or Family Trip? Say the name, or say first or second.",
                ChatNames.whichChat("family", l("Sharma Family", "Family Trip")));
        assertEquals("Boss, 3 WhatsApp chats match family: A Family, B Family or C Family? Say the name, or say first, second or third.",
                ChatNames.whichChat("family", l("A Family", "B Family", "C Family")));
        assertEquals("Boss, 4 WhatsApp chats match family. Please say more of the name.",
                ChatNames.whichChat("family", l("A Family", "B Family", "C Family", "D Family")));
        // Read out loud they are the same: only first or second can tell them apart.
        assertEquals("Boss, 2 WhatsApp chats match family: Family ❤️ or Family 💙? Say first or second.",
                ChatNames.whichChat("family", l("Family ❤️", "Family 💙")));
    }

    @Test public void pickingAChat() {
        List<String> titles = l("Sharma Family", "Family Trip");
        assertEquals(1, ChatNames.pickChat("family trip", titles));
        assertEquals(0, ChatNames.pickChat("the first one", titles));
        assertEquals(1, ChatNames.pickChat("second", titles));
        assertEquals(-1, ChatNames.pickChat("no", titles));
        assertEquals(-1, ChatNames.pickChat("cancel", titles));
    }

    @Test public void lookAlikeTitlesArePickedOnlyByPlace() {
        List<String> titles = l("Family ❤️", "Family 💙");
        assertEquals(-1, ChatNames.pickChat("family", titles)); // could be either: never guess
        assertEquals(0, ChatNames.pickChat("first", titles));
        assertEquals(1, ChatNames.pickChat("the second one", titles));
        assertEquals(1, ChatNames.pickChat("doosra wala", titles));
        assertEquals(1, ChatNames.pickChat("last", titles));
        assertEquals(-1, ChatNames.pickChat("third", titles));
        assertEquals(-1, ChatNames.pickChat("first no second", titles));
        assertEquals(-1, ChatNames.pickChat("no", titles));
    }
}
