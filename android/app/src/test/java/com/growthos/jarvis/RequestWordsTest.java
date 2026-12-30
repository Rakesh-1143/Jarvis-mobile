package com.growthos.jarvis;

import static org.junit.Assert.*;
import org.junit.Test;

/** Short phrases heard without "Hey Jarvis": which of them are worth one of the few free AI requests. */
public class RequestWordsTest {
    @Test public void whatAPhoneIsAskedToDo() {
        for (String s : new String[] {"go previous", "one more", "bring that back", "peeche jao", "wapas", "venakki vellu", "malli chey", "like it", "Please go to the other one", "यह हटाओ", "ఇంకోటి చూపించు"}) assertTrue(s, RequestWords.action(s));
    }

    @Test public void talkInTheRoomIsNot() {
        for (String s : new String[] {"yeah okay", "ha ha", "mm hmm", "he was a very nice man", "I love you too", "welcome to my channel guys", "", null}) assertFalse(s, RequestWords.action(s));
    }

    /** A question is answered, and worth saying that the AI couldn't be reached. */
    @Test public void questionsCountAsRequests() {
        assertTrue(RequestWords.request("who is that"));
        assertTrue(RequestWords.request("idi enti"));
        assertTrue(RequestWords.request("really?"));
        assertFalse(RequestWords.request("yeah okay"));
        assertFalse(RequestWords.action("who is that"));
    }

    /** In a longer sentence the word has to stand where a request has it. */
    @Test public void aWordInTheMiddleOfAStoryDoesntCount() {
        assertFalse(RequestWords.action("then my brother said open to everyone there"));
        assertTrue(RequestWords.action("us wale video ko hatao"));
        assertFalse(ActiveSession.forTheAi("yeah okay"));
        assertTrue(ActiveSession.forTheAi("go previous"));
    }
}
