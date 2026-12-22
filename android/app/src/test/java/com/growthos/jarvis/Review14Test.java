package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.List;
import org.junit.Test;

/** Review 14: help phrasings that ask for a job, exact mail-reply words, emoji words that are names, avoiding tolls and highways. */
public class Review14Test {

    private static String one(String said) { return IndianPhrasingsProbeTest.shown(IndianPhrasingsProbeTest.route(said)); }

    @Test public void helpWithAJobDoesTheJob() {
        assertEquals("CALL:mom", one("help me call mom"));
        assertEquals("CALL:mom", one("can you help me call mom"));
        assertTrue(one("help me write a message to rahul"), one("help me write a message to rahul").startsWith("SEND_MESSAGE:rahul"));
        assertEquals("CALL:mummy", one("madad karo mummy ko call karne mein"));
        assertTrue(one("help me set an alarm for 6"), one("help me set an alarm for 6").startsWith("ALARM:"));
        // still the short help, and nothing made up from a vague ask
        assertEquals("HELP:", one("help me"));
        assertEquals("HELP:", one("madad karo"));
        assertTrue(one("help me out"), !one("help me out").startsWith("OPEN_APP"));
        assertTrue(one("help me with my homework"), one("help me with my homework").startsWith("UNKNOWN"));
    }

    private static String goal(String said) {
        List<VoiceCommand> got = IndianPhrasingsProbeTest.route(said);
        assertEquals(said, 1, got.size());
        assertEquals(said, VoiceCommand.Type.SCREEN_TASK, got.get(0).type);
        return got.get(0).message;
    }

    @Test public void mailReplyTypesEveryWordSaid() {
        assertTrue(goal("reply to the last email saying yes please").contains("type \"yes please\" and send it"));
        assertTrue(goal("reply to the last email saying thank you boss").contains("type \"thank you boss\""));
        assertTrue(goal("reply to my last email saying see you there na").contains("type \"see you there na\""));
        assertTrue(goal("reply to the last email saying i'll call back jarvis").contains("type \"i'll call back\""));
        assertTrue(goal("read my last email and reply saying yes please").contains("type \"yes please\""));
    }

    @Test public void emojiWordsThatAreNamesOrPlainWordsStay() {
        assertEquals("call smiley", Reword9.spoken("call smiley"));
        assertEquals("i'm meeting smiley", Reword9.spoken("i'm meeting smiley"));
        assertEquals("ok 😊", Reword9.spoken("ok smiley"));
        assertEquals("it's a cool sign", Reword9.spoken("it's a cool sign"));
        assertEquals("that's a sad sign", Reword9.spoken("that's a sad sign"));
        assertEquals("he gave the ok sign", Reword9.spoken("he gave the ok sign"));
        assertEquals("i love you ❤️", Reword9.spoken("i love you heart sign"));
        assertEquals("i love you ❤️", Reword9.spoken("i love you heart emoji"));
        assertEquals("good night ❤️", Reword9.spoken("good night with a heart sign"));
        assertEquals("hi", Reword9.spoken("hi"));
        assertEquals("SEND_MESSAGE:heart \"hi\"", one("send a message to heart saying hi"));
    }

    @Test public void avoidingTollsAndHighwaysTogether() {
        assertEquals("google.navigation:q=office&avoid=th", TravelMode.uri("office avoiding tolls and highways"));
        assertEquals("google.navigation:q=home&avoid=t", TravelMode.uri("home avoiding toll roads"));
        assertEquals("google.navigation:q=home&avoid=t", TravelMode.uri("home avoiding tolls"));
        assertEquals("google.navigation:q=mysore&avoid=h", TravelMode.uri("mysore without highways"));
        assertEquals("google.navigation:q=goa&avoid=tf", TravelMode.uri("goa avoiding the ferry and tolls"));
    }
}
