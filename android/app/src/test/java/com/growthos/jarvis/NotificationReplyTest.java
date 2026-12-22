package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

/** Which sentences may reply through a notification's Reply box (the phone side is checked on the virtual phone). */
public class NotificationReplyTest {
    private static boolean asks(String said) { return NotificationReply.asksReply(said, VoiceCommand.parse(said)); }

    @Test public void replyWithWordsSaid() {
        assertTrue(asks("reply to rahul saying yes"));
        assertTrue(asks("reply to Rahul saying I'm coming"));
    }

    @Test public void notWithoutReplyOrWords() {
        assertFalse(asks("message rahul saying yes")); // a plain message keeps the usual path
        assertFalse(asks("send a message to rahul"));
        assertFalse(asks("read my notifications"));
        assertFalse(NotificationReply.asksReply("reply to rahul", new VoiceCommand(VoiceCommand.Type.SEND_MESSAGE, "rahul", "")));
        assertFalse(NotificationReply.asksReply("reply to rahul saying yes", new VoiceCommand(VoiceCommand.Type.CALL, "rahul")));
    }

    private static List<String[]> two() {
        List<String[]> l = new ArrayList<>();
        NotificationReply.addChoice(l, new String[]{"k1", "Rahul Sharma", "WhatsApp"});
        NotificationReply.addChoice(l, new String[]{"k2", "Rahul Verma", "Messages"});
        NotificationReply.addChoice(l, new String[]{"k3", "Rahul Sharma", "WhatsApp"}); // an older one from the same chat
        return l;
    }

    @Test public void twoPeopleWithTheNameAreAskedNotGuessed() {
        List<String[]> l = two();
        assertEquals(2, l.size());
        assertEquals("k1", l.get(0)[0]); // the newest of that chat stays
        assertEquals("Boss, I see Rahul Sharma on WhatsApp, or Rahul Verma on Messages. Which one should I reply to?", NotificationReply.whichOne(l));
        assertEquals(1, NotificationReply.pick("Verma", l));
        assertEquals(0, NotificationReply.pick("rahul sharma", l));
        assertEquals(1, NotificationReply.pick("the one on messages", l));
        assertEquals(0, NotificationReply.pick("the first one", l));
        assertEquals(1, NotificationReply.pick("second one", l));
        assertEquals(-1, NotificationReply.pick("rahul", l)); // both are Rahul
        assertEquals(-1, NotificationReply.pick("no leave it", l));
        assertEquals(-1, NotificationReply.pick("sharma or verma", l));
    }

    @Test public void groupChatsAreNeverRepliedTo() {
        assertEquals("Rahul", NotificationReply.chatTitle("Rahul (2 messages)", null));
        assertEquals("Rahul", NotificationReply.chatTitle("Rahul", "Rahul"));
        assertNull(NotificationReply.chatTitle("Rahul", "Family"));
        assertNull(NotificationReply.chatTitle("Family: Rahul", null));
        assertNull(NotificationReply.chatTitle("Rahul @ Family", null));
        assertNull(NotificationReply.chatTitle("", null));
    }

    @Test public void aNotificationThatNowShowsSomeoneElseGetsNothing() {
        assertTrue(NotificationReply.samePerson("Rahul", "rahul"));
        assertFalse(NotificationReply.samePerson("Rahul", "Priya")); // the app reused the key for another chat
        assertFalse(NotificationReply.samePerson("Rahul", null)); // gone, or a group / code now
    }
}
