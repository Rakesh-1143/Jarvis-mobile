package com.growthos.jarvis;

import static org.junit.Assert.*;

import java.util.Arrays;
import java.util.List;
import org.junit.Test;

/** "What's the last message", "last message kya hai", "what did he say", "read this chat" in an open WhatsApp chat. */
public class OpenChatTest {
    private static final List<String[]> RAVI = rows("Ravi", "Where are you?", "", "On the way", "Ravi", "Ok", "Ravi", "Are you coming tonight?"),
            GROUP = rows("Rahul", "Who is coming?", "", "I am", "Suresh", "Match at 5", "Rahul", "See https://maps.google.com/xyz now", "", "ok");

    private static List<String[]> rows(String... w) {
        String[][] r = new String[w.length / 2][];
        for (int i = 0; i < r.length; i++) r[i] = new String[]{w[2 * i], w[2 * i + 1]};
        return Arrays.asList(r);
    }

    private static String p(String said) { VoiceCommand c = VoiceCommand.parse(said); return c.type + "|" + c.target + "|" + c.message; }

    @Test public void theLastMessage() {
        for (String t : new String[]{"what's the last message", "read the last message in this chat", "last message", "last message kya hai", "aakhri message padho", "chivari message chaduvu", "చివరి మెసేజ్ చదువు", "आखिरी मैसेज पढ़ो",
                "what was the last message", "who sent the last message", "who messaged me last"}) assertEquals(t, "READ_NOTIFICATIONS||last", p(t));
        assertEquals("READ_NOTIFICATIONS||last:3", p("read the last 3 messages"));
        assertEquals("READ_NOTIFICATIONS||last:5", p("read last five messages"));
        assertEquals(3, OpenChat.count("last:3"));
        assertEquals(1, OpenChat.count("last"));
        assertEquals(0, OpenChat.count(""));
    }

    @Test public void whatTheySaid() {
        for (String t : new String[]{"what has he sent", "read his last message", "read her messages", "usne kya bola", "atanu em annadu", "అతను ఏమన్నాడు", "what did they say"}) assertEquals(t, "MESSAGES_FROM", p(t).split("\\|")[0]);
        assertEquals("MESSAGES_FROM|ravi|", p("what's ravi's last message"));
        assertEquals("MESSAGES_FROM|ravi|", p("ravi ka last message padho"));
        for (String t : new String[]{"read these messages", "read all the messages", "ye messages padho", "read this chat"}) assertEquals(t, "READ_SCREEN||", p(t));
        for (String t : new String[]{"who wrote this book", "tell ravi the last message was wrong", "last song", "read the last chapter"}) assertNull(t, OpenChat.parse(t));
    }

    @Test public void saysWhoWroteWhat() {
        assertEquals("Ravi: Are you coming tonight?", OpenChat.say(RAVI, 1));
        assertEquals("You: On the way. Ravi: Ok. Are you coming tonight?", OpenChat.say(RAVI, 3));
        assertEquals("Rahul: Who is coming? You: I am. Suresh: Match at 5. Rahul: See a link now. You: ok", OpenChat.say(GROUP, 8));
    }

    @Test public void onlyWhatIsNew() {
        assertEquals("Ravi: Ok. Are you coming tonight?", OpenChat.say(OpenChat.since(RAVI), 4));
        assertEquals("after the owner's own answer: the last thing the others wrote", "Suresh: Match at 5. Rahul: See a link now", OpenChat.say(OpenChat.since(GROUP), 4));
        assertEquals("Suresh: Match at 5", OpenChat.say(OpenChat.by(GROUP, "suresh"), 4));
        assertTrue(OpenChat.by(GROUP, "amma").isEmpty());
        assertTrue(OpenChat.since(rows("", "hi")).isEmpty());
    }
}
