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
}
