package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.List;
import org.junit.Test;

/** E-mails: the inbox is read as senders and subjects only; a mail is opened and read in full only when asked. */
public class MailTest {
    private static String said(String text) {
        VoiceCommand c = VoiceCommand.parse(text);
        return c.type + " [" + c.target + "]";
    }

    @Test public void inboxWordingsReadTitles() {
        for (String s : new String[]{"read my emails", "check my gmail", "read my inbox", "any new emails", "do i have any new mails",
                "read my email titles", "mails chadhuvu", "na emails chadivi vinipinchu", "jarvis read my mails please"})
            assertEquals(s, "MAIL [list]", said(s));
    }

    @Test public void openingOneMailByNumber() {
        assertEquals("MAIL [open:1]", said("open the first email"));
        assertEquals("MAIL [open:2]", said("read the second mail"));
        assertEquals("MAIL [open:3]", said("go into the third mail"));
        assertEquals("MAIL [open:4]", said("open mail number 4"));
        assertEquals("MAIL [open:1]", said("open the latest email"));
        assertEquals("MAIL [open:2]", said("rendo mail open cheyyi"));
        assertEquals("MAIL [open:1]", said("first mail chadhuvu"));
    }

    @Test public void openingOneMailBySender() {
        assertEquals("MAIL [from:amazon]", said("open the mail from amazon"));
        assertEquals("MAIL [from:ravi kumar]", said("read the email from ravi kumar"));
        assertEquals("MAIL [from:amazon]", said("read the amazon mail"));
        assertEquals("MAIL [from:hdfc]", said("what did hdfc email me"));
        assertEquals("MAIL [from:amazon]", said("amazon nundi mail open cheyyi"));
    }

    @Test public void readingTheOpenMail() {
        assertEquals("MAIL [read]", said("read this email"));
        assertEquals("MAIL [read]", said("read the full mail"));
        assertEquals("MAIL [read]", said("ee mail motham chadhuvu"));
    }

    @Test public void otherMailJobsStayTheSame() {
        assertEquals(VoiceCommand.Type.OPEN_APP, VoiceCommand.parse("open gmail").type);
        assertEquals(VoiceCommand.Type.EMAIL, VoiceCommand.parse("send an email to ravi saying hi").type);
        assertEquals(VoiceCommand.Type.EMAIL, VoiceCommand.parse("email ravi that i am late").type);
        assertEquals("READ_NOTIFICATIONS [gmail]", said("read gmail notifications"));
        assertTrue(VoiceCommand.isPrivate(VoiceCommand.Type.MAIL));
    }

    @Test public void rowBecomesSenderAndSubject() {
        String[] t = Mail.title(Arrays.asList("Amazon.in", "10:42 AM", "Your order has been shipped", "Your package with Boat headphones will arrive on Monday"));
        assertEquals("Amazon.in", t[0]);
        assertEquals("Your order has been shipped", t[1]);
        t = Mail.title(Arrays.asList("Unread", "HDFC Bank (3)", "Yesterday", "Account statement for November", "Dear customer…"));
        assertEquals("HDFC Bank", t[0]);
        assertEquals("Account statement for November", t[1]);
        t = Mail.title(Arrays.asList("Unread, Ravi Kumar, Trip plan, Let's meet on Sunday, 5 Dec"));
        assertEquals("Ravi Kumar", t[0]);
        assertEquals("Trip plan", t[1]);
    }

    @Test public void headersAndButtonsAreNotMails() {
        assertNull(Mail.title(Arrays.asList("Primary")));
        assertNull(Mail.title(Arrays.asList("Promotions", "3 new")));
        assertNull(Mail.title(Arrays.asList("Compose")));
    }

    private static final List<List<String>> INBOX = Arrays.asList(
            Arrays.asList("Primary"),
            Arrays.asList("Promotions", "5 new"),
            Arrays.asList("Amazon.in", "10:42 AM", "Your order has been shipped", "Boat headphones arrive Monday"),
            Arrays.asList("Ravi Kumar", "9:15 AM", "Trip plan", "Let's meet on Sunday"),
            Arrays.asList("LinkedIn", "Dec 5", "You appeared in 12 searches", "See who's looking"));

    @Test public void inboxSpeaksOnlyTitles() {
        List<String[]> titles = Mail.titles(INBOX);
        assertEquals(3, titles.size());
        assertEquals("3", titles.get(0)[2]); // Amazon is the third row on screen
        String spoken = Mail.speakTitles(titles, 5);
        assertTrue(spoken, spoken.contains("from Amazon.in: Your order has been shipped") && spoken.contains("Second, from Ravi Kumar: Trip plan"));
        assertFalse(spoken, spoken.contains("Boat headphones") || spoken.contains("Sunday")); // no snippets
        assertTrue(Mail.speakTitles(Mail.titles(Arrays.asList(Arrays.asList("Primary"))), 5).contains("don't see any mails"));
    }

    @Test public void findsTheSender() {
        List<String[]> titles = Mail.titles(INBOX);
        assertEquals(0, Mail.from(titles, "amazon"));
        assertEquals(1, Mail.from(titles, "ravi"));
        assertEquals(2, Mail.from(titles, "linked in"));
        assertEquals(0, Mail.from(titles, "amajon"));
        assertEquals(1, Mail.from(titles, "trip plan"));
        assertEquals(-1, Mail.from(titles, "flipkart"));
    }
}
