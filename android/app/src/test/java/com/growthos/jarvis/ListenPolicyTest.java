package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ListenPolicyTest {
    private static final int NORMAL = ListenPolicy.MODE_NORMAL, RING = ListenPolicy.MODE_RINGTONE,
            CALL = ListenPolicy.MODE_IN_CALL, VOIP = ListenPolicy.MODE_IN_COMMUNICATION;

    private static String said(String text) {
        VoiceCommand c = VoiceCommand.parse(text);
        return c.type + " [" + c.target + "]" + (c.message.isEmpty() ? "" : " [" + c.message + "]");
    }

    @Test public void heyJarvisWorksInACallOnlyWithJarvisControl() {
        assertTrue(ListenPolicy.mayWake(NORMAL, false));
        assertTrue(ListenPolicy.mayWake(CALL, true));   // accessibility apps still get the mic in a call
        assertTrue(ListenPolicy.mayWake(VOIP, true));   // WhatsApp / Meet calls too
        assertFalse(ListenPolicy.mayWake(CALL, false)); // ordinary apps hear silence
        assertFalse(ListenPolicy.mayWake(VOIP, false));
        assertTrue(ListenPolicy.mayWake(RING, false));  // ringing doesn't block the mic: "answer" can be heard
    }

    @Test public void phoneRecognizerIsDeafInCalls() {
        assertTrue(ListenPolicy.phoneRecognizerHears(NORMAL));
        assertTrue(ListenPolicy.phoneRecognizerHears(RING));
        assertFalse(ListenPolicy.phoneRecognizerHears(CALL));
        assertFalse(ListenPolicy.phoneRecognizerHears(VOIP));
    }

    @Test public void withVoiceIdConversationModeNeedsFastListening() {
        assertTrue(ListenPolicy.conversationWithoutWake(false, false)); // no voice ID: as before
        assertTrue(ListenPolicy.conversationWithoutWake(true, true));   // each command's voice is checked
        assertFalse(ListenPolicy.conversationWithoutWake(true, false)); // Google recognizer: can't check, so "Hey Jarvis" each time
    }

    @Test public void echoFilterOnWheneverThePhoneMakesSound() {
        assertFalse(ListenPolicy.filters(false, false, NORMAL, false)); // quiet waiting: raw mic (better wake scores)
        assertFalse(ListenPolicy.filters(false, true, NORMAL, false));  // music or a video while waiting: raw mic (filters bent the voice)
        assertTrue(ListenPolicy.filters(true, false, NORMAL, false));   // Jarvis talking or listening
        assertTrue(ListenPolicy.filters(false, false, RING, false));
        assertTrue(ListenPolicy.filters(false, false, CALL, false));
        assertTrue(ListenPolicy.filters(false, false, NORMAL, true));    // noisy place mode: filter on while waiting too
    }

    @Test public void lowersMusicButNeverACall() {
        assertTrue(ListenPolicy.duckMedia(true, NORMAL));
        assertFalse(ListenPolicy.duckMedia(false, NORMAL));
        assertFalse(ListenPolicy.duckMedia(true, CALL));
    }

    @Test public void saysWhoIsCalling() {
        assertEquals("Ravi", ListenPolicy.caller("Ravi", "Incoming call"));
        assertEquals("Amma", ListenPolicy.caller("Incoming call", "Amma"));
        assertEquals("Kiran", ListenPolicy.caller("Incoming voice call from Kiran", ""));
        assertEquals("Kiran", ListenPolicy.caller("Kiran is calling", ""));
        assertEquals("Office", ListenPolicy.caller("Incoming WhatsApp call", "Office"));
        assertEquals("the number 9 8 4 8 0 1 2 3 4 5", ListenPolicy.caller("+91 98480 12345", "Incoming call"));
        assertEquals("an unknown number", ListenPolicy.caller("Incoming call", ""));
        assertEquals("an unknown number", ListenPolicy.caller(null, null));
        assertEquals("Boss, Ravi is calling. Answer or reject?", ListenPolicy.announcement("Ravi", true));
        assertEquals("Boss, Ravi is calling.", ListenPolicy.announcement("Ravi", false));
    }

    @Test public void understandsTheAnswerToACall() {
        assertEquals("answer", ListenPolicy.callReply("Answer"));
        assertEquals("answer", ListenPolicy.callReply("yes pick up"));
        assertEquals("answer", ListenPolicy.callReply("take the call"));
        assertEquals("answer", ListenPolicy.callReply("haan"));
        assertEquals("reject", ListenPolicy.callReply("reject it"));
        assertEquals("reject", ListenPolicy.callReply("I'm busy"));
        assertEquals("reject", ListenPolicy.callReply("cut the call"));
        assertEquals("reject", ListenPolicy.callReply("no"));
        assertEquals("", ListenPolicy.callReply("what time is it"));
        assertEquals("", ListenPolicy.callReply(""));
        assertEquals("", ListenPolicy.callReply(null));
    }

    @Test public void findsTheCallAppsButtons() {
        assertTrue(ListenPolicy.callButton("answer", "Answer"));
        assertTrue(ListenPolicy.callButton("answer", "ACCEPT"));
        assertTrue(ListenPolicy.callButton("reject", "Decline"));
        assertTrue(ListenPolicy.callButton("reject", "Hang up"));
        assertFalse(ListenPolicy.callButton("answer", "Decline"));
        assertFalse(ListenPolicy.callButton("reject", "Reply with message"));
        assertFalse(ListenPolicy.callButton("answer", null));
    }

    @Test public void speakerAndMuteInACall() {
        assertEquals("CALL_CONTROL [speaker_on]", said("speaker on"));
        assertEquals("CALL_CONTROL [speaker_on]", said("turn on the speaker"));
        assertEquals("CALL_CONTROL [speaker_on]", said("put the call on speaker"));
        assertEquals("CALL_CONTROL [speaker_off]", said("speaker off"));
        assertEquals("CALL_CONTROL [speaker_off]", said("take it off speaker"));
        assertEquals("CALL_CONTROL [mute]", said("mute my mic"));
        assertEquals("CALL_CONTROL [mute]", said("mute myself"));
        assertEquals("CALL_CONTROL [unmute]", said("unmute my mic"));
        assertEquals("CALL_CONTROL [unmute]", said("mic on"));
        assertEquals("CALL_CONTROL [mute]", said("turn off my microphone"));
        // Unchanged
        assertEquals("CALL_CONTROL [answer]", said("answer the call"));
        assertEquals("CALL_CONTROL [end]", said("hang up"));
        assertEquals("VOLUME [mute]", said("mute"));
    }

    @Test public void anUnverifiedWakeOverJarvissVoiceOnlyStopsTheTalk() {
        assertEquals(ListenPolicy.WakeAction.WAKE, ListenPolicy.afterVoiceCheck(true, false, true));
        assertEquals(ListenPolicy.WakeAction.WAKE, ListenPolicy.afterVoiceCheck(true, true, true));
        // The owner can always interrupt; someone else only silences Jarvis and gives no command.
        assertEquals(ListenPolicy.WakeAction.HUSH, ListenPolicy.afterVoiceCheck(false, true, true));
        assertEquals(ListenPolicy.WakeAction.IGNORE, ListenPolicy.afterVoiceCheck(false, true, false));
        assertEquals(ListenPolicy.WakeAction.IGNORE, ListenPolicy.afterVoiceCheck(false, false, true));
    }
}
