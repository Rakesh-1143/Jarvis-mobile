package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import org.junit.Test;

/** Review 15: "help me" never ends up inside a command; an emoji word the message talks about with "a" stays a word. */
public class Review15Test {

    private static String one(String said) { return IndianPhrasingsProbeTest.shown(IndianPhrasingsProbeTest.route(said)); }

    @Test public void helpMeIsNeverAnAppOrASearch() {
        assertEquals("SEARCH:amazon \"shoes\"", one("help me search shoes on amazon")); // was a search in an app called "help me"
        assertEquals("SEARCH: \"flights\"", one("help me search for flights"));
        assertEquals("MAP_SEARCH:restaurant", one("help me find a restaurant nearby")); // was "help me find a restaurant" on the map
        assertFalse(one("help me open"), one("help me open").startsWith("OPEN_APP")); // no app called "help me"
        assertFalse(one("help me play some songs on spotify"), one("help me play some songs on spotify").startsWith("SEARCH")); // searched "help me play some songs"
        // unchanged
        assertEquals("HELP:", one("help me"));
        assertEquals("CALL:mom", one("help me call mom"));
        assertEquals("OPEN_APP:camera", one("help me open camera"));
    }

    @Test public void anEmojiTheMessageTalksAboutStaysWords() {
        assertEquals("i saw a big smiley", Reword9.spoken("i saw a big smiley"));
        assertEquals("give me a thumbs up", Reword9.spoken("give me a thumbs up"));
        assertEquals("good night 😊", Reword9.spoken("good night with a smiley"));
        assertEquals("ok 👍", Reword9.spoken("ok thumbs up"));
        assertEquals("SEND_MESSAGE:ravi \"👍\"", one("send ravi a thumbs up"));
    }
}
