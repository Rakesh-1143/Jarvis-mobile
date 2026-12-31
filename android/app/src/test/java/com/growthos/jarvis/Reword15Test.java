package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

/** What was left over from saying 1,500 everyday sentences, and a contact's own page. */
public class Reword15Test {
    private static String p(String t) { VoiceCommand c = VoiceCommand.parse(t); return c.type + "|" + c.target + "|" + c.message; }
    private static void reads(String... pairs) { for (int i = 0; i < pairs.length; i += 2) assertEquals(pairs[i], pairs[i + 1], p(pairs[i])); }

    @Test public void leftovers() {
        reads("naa alarm 7 ki pettu", "ALARM|07:00|", "alarm at 7 pettu", "ALARM|07:00|", "mera alarm 7 baje ka laga do", "ALARM|07:00|", "cancel the reminder pay the bill", "REMINDER_DELETE|pay the bill|", "bill wala reminder hatao", "REMINDER_DELETE|bill|",
                "redial on speaker", "CALL_BACK||", "wapas call karo speaker pe", "CALL_BACK||", "what did ravi say last", "MESSAGES_FROM|ravi|", "photo ravi ki pampu", "OPEN_CHAT|ravi|photo", "add ravi to my contacts 9876543210", "CONTACT_ADD|ravi|9876543210",
                "skip the intro", "TAP|skip intro|", "reply to the last message on my way", "REPLY||on my way", "reply to the last message", "REPLY||", "last message kisne bheja", "READ_NOTIFICATIONS||last", "last song play karo", "MEDIA|previous|", "show me the contact list", "OPEN_APP|contacts|");
    }

    @Test public void theirNeighboursStay() {
        reads("cancel the reminder to pay the bill", "REMINDER_DELETE|pay the bill|", "reply to ravi on my way", "SEND_MESSAGE|ravi|on my way", "redial", "CALL_BACK||", "skip ad", "TAP|skip|", "send a photo to ravi", "OPEN_CHAT|ravi|photo", "set an alarm for 7 tomorrow", "ALARM|07:00|");
    }

    @Test public void aContactsOwnPage() {
        reads("open ravi's contact", "INFO|moto14:card|open|ravi", "edit ravi's contact", "INFO|moto14:card|edit|ravi", "delete the contact ravi", "INFO|moto14:card|delete|ravi", "ravi contact chupinchu", "INFO|moto14:card|open|ravi", "ravi ka contact dikhao", "INFO|moto14:card|open|ravi",
                "show me the contact page of amma", "INFO|moto14:card|open|amma", "open contacts", "OPEN_APP|contacts|", "show my contacts", "OPEN_APP|contacts|", "send ravi's contact to priya", "INFO|moto14:numsend|ravi|priya");
        assertNull(ContactPage.parse("delete contact 9876543210"));
        assertNull(ContactPage.parse("open emergency contact"));
    }
}
