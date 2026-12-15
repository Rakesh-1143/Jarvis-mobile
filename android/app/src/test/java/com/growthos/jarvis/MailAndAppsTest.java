package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class MailAndAppsTest {
    private static String p(String s) {
        VoiceCommand v = VoiceCommand.parse(s);
        return v.type + "|" + v.target + "|" + v.message;
    }

    @Test public void mailFromSomeone() {
        assertEquals("MAIL|from:amazon|", p("any emails from amazon"));
        assertEquals("MAIL|from:amazon|", p("read my emails from amazon"));
        assertEquals("MAIL|from:ravi|", p("did ravi email me"));
        assertEquals("MAIL|from:ravi|", p("read the mail from ravi"));
        assertEquals("MAIL|list|", p("any new emails"));
        assertEquals("OPEN_APP|gmail|", p("open gmail"));
    }

    @Test public void whatsappStatus() {
        assertEquals("OPEN_APP|whatsapp status|", p("post a status on whatsapp"));
        assertEquals("OPEN_APP|whatsapp status|", p("check my whatsapp status"));
    }

    @Test public void factsAboutPeopleAndWhatToCallMe() {
        assertEquals("REMEMBER||my wife's name is priya", p("my wife's name is priya"));
        assertEquals("REMEMBER||my mom's birthday is 5 march", p("my mom's birthday is 5 march"));
        assertEquals("SET_NAME|ali|", p("my name is ali"));
        assertEquals("SET_NAME|sir|", p("from now on call me sir"));
    }
}
