package com.growthos.jarvis;

import static org.junit.Assert.*;
import java.util.Arrays;
import java.util.Collections;
import org.junit.Test;

/** "Clear history": said to Jarvis on the phone it went to the online AI, which can't clear anything. */
public class ClearHistoryTest {
    private static boolean clears(String said) {
        VoiceCommand c = VoiceCommand.parse(said);
        return c.type == VoiceCommand.Type.INFO && ClearHistory.TARGET.equals(c.target);
    }

    @Test public void allTheWaysToAskForIt() {
        for (String s : new String[] {"clear history", "clear my history", "Hey Jarvis, clear history please", "can you clear my chat history", "delete the history", "erase history", "clear chat", "clear the chat", "clear our conversation",
                "delete my conversation history", "wipe out all my history", "clear the command history", "clear everything I said to you", "delete all I have told you",
                "history clear karo", "history delete kar do", "meri chat history delete karo", "history saaf karo", "history mita do", "sari history hata do",
                "history clear cheyyi", "history delete chey", "naa history teeseyi", "history motham clear cheyyandi", "chat history delete cheyyi"}) assertTrue(s, clears(s));
    }

    /** Another history, or something else that is cleared. */
    @Test public void otherThingsStayAsTheyWere() {
        for (String s : new String[] {"clear youtube history", "clear my browsing history", "clear call history", "clear agent history", "clear notifications", "delete all my notes", "clear my shopping list", "history delete cheyyaku", "history delete cheyyoddu",
                "tell me the history of India", "history of Hyderabad", "search history of rome", "delete the last word", "forget my name", "clear", "open history", "don't clear history"}) assertFalse(s, clears(s));
    }

    /** "Clear my browser history" was read as a web search for the word "history". */
    @Test public void theBrowsersHistoryIsNoSearch() { assertEquals(VoiceCommand.Type.UNKNOWN, VoiceCommand.parse("clear my browser history").type); }

    @Test public void theQuestionSaysWhichHistory() {
        assertEquals("Clear everything you said to me, Boss? Your notes, reminders and saved facts stay.", ClearHistory.question(null));
        assertEquals("I'll clear only my own history with you, Boss, not YouTube's. Your notes, reminders and saved facts stay. Shall I?", ClearHistory.question("YouTube"));
        for (String pkg : new String[] {"com.google.android.youtube", "com.android.chrome", "com.whatsapp", "org.telegram.messenger"}) assertTrue(pkg, ClearHistory.hasOwn(pkg));
        assertFalse(ClearHistory.hasOwn("com.android.settings"));
        assertFalse(ClearHistory.hasOwn(null));
    }

    @Test public void theAnswerCanNameTheOtherOne() {
        assertTrue(ClearHistory.meansApp(Collections.singletonList("no, YouTube's"), "YouTube"));
        assertTrue(ClearHistory.meansApp(Arrays.asList("know you tube", "no you tube"), "YouTube"));
        assertTrue(ClearHistory.meansApp(Collections.singletonList("the browser history"), "Chrome"));
        assertFalse(ClearHistory.meansApp(Collections.singletonList("yes"), "YouTube"));
        assertFalse(ClearHistory.meansApp(Collections.singletonList("no"), "YouTube"));
        assertFalse("no app was named in the question", ClearHistory.meansApp(Collections.singletonList("youtube"), null));
    }

    /** Jarvis never clears anything in another app: it says where the owner does it. */
    @Test public void theOwnerClearsTheOtherOne() {
        assertTrue(ClearHistory.whereWords("com.google.android.youtube", "YouTube").contains("Clear all watch history"));
        assertTrue(ClearHistory.whereWords("com.android.chrome", "Chrome").contains("Delete browsing data"));
        assertTrue(ClearHistory.whereWords("com.whatsapp", "WhatsApp").startsWith("I don't delete chats in WhatsApp"));
    }
}
