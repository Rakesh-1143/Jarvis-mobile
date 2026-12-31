package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;

import org.json.JSONObject;
import org.junit.Test;

public class NagTest {
    private static void nag(String said, String payload) {
        VoiceCommand v = VoiceCommand.parse(said);
        assertEquals(said, "moto14:nag", v.target);
        assertEquals(said, payload, v.message);
    }

    @Test public void untilDoneIsNeverPartOfTheTask() {
        nag("remind me at 5 pm to call the bank until i do it", "17:00||call the bank");
        nag("remind me every day at 8 am to take medicine until i take it", "daily 08:00||take medicine");
        nag("keep reminding me to call the bank at 5 pm", "17:00||call the bank");
        nag("keep reminding me to call the bank", "+600||call the bank");
        nag("remind me every month on the 5th to pay rent until i do it", "monthly:5 09:00||pay rent");
        nag("baar baar yaad dilana ki bank call karna hai", "+600||bank call karna hai");
    }

    @Test public void untilDoneSaidInTheMiddle() {
        nag("remind me every monday until i do it to submit the report", "weekly:1 09:00||submit the report");
        nag("remind me at 5 pm until i do it to call the bank", "17:00||call the bank");
    }

    @Test public void aDatedOneKeepsRinging() {
        VoiceCommand v = VoiceCommand.parse("remind me on the 5th to call ravi until i do it");
        assertEquals("moto14:nag", v.target);
        assertEquals("call ravi", v.message.substring(v.message.lastIndexOf('|') + 1));
    }

    @Test public void didItStopsTheRinging() {
        for (String t : new String[]{"i did it", "i've done it", "it's done", "i finished it", "stop reminding me", "ho gaya", "kar diya", "chesesanu", "ayipoyindi"})
            assertEquals(t, "moto14:nagdone", VoiceCommand.parse(t).target);
        for (String t : new String[]{"done", "is it done", "who did it", "i did it because i was angry", "stop reminding me about milk"})
            assertNotEquals(t, "moto14:nagdone", VoiceCommand.parse(t).target);
    }

    @Test public void ordinaryRemindersAreLeftAlone() {
        assertNull(Nag.parse("remind me at 5 pm to call the bank"));
        assertNull(Nag.parse("keep reminding"));
        assertNull(Nag.parse("wait until i do it"));
        assertEquals(VoiceCommand.Type.REMINDER, VoiceCommand.parse("remind me at 5 pm to call the bank").type);
    }

    @Test public void itRingsSixMoreTimesAndEnds() throws Exception {
        JSONObject r = new JSONObject().put("id", "voice-1").put("text", "call the bank").put("repeat", "daily").put(Nag.LEFT, Nag.TIMES);
        long now = 1_000_000L;
        int rings = 0;
        for (JSONObject n = Nag.following(r, now); n != null; n = Nag.following(n, now)) {
            rings++;
            assertEquals("nag-voice-1", n.getString("id"));
            assertEquals("none", n.getString("repeat")); // the daily one keeps its own times
            assertEquals(now + 600_000L, n.getLong("at"));
            assertEquals("voice-1".hashCode(), Nag.shown(n)); // the same notification, not a pile of them
        }
        assertEquals(6, rings);
        assertNull(Nag.following(new JSONObject().put("id", "voice-2").put("text", "x"), now));
    }

    @Test public void snoozingANagKeepsOneItem() throws Exception {
        assertEquals("snooze-voice-1", ReminderReceiver.snoozed("nag-voice-1", "x", 0).getString("id"));
        assertEquals("snooze-voice-1", ReminderReceiver.snoozed("nag-snooze-voice-1", "x", 0).getString("id"));
        assertEquals("snooze-voice-1", ReminderReceiver.snoozed("snooze-voice-1", "x", 0).getString("id"));
    }

    /** After a snooze "I did it" said "Nice, Boss", and the reminder rang again. */
    @Test public void aSnoozedOneIsStillRinging() throws Exception {
        org.json.JSONObject s = ReminderReceiver.snoozed("nag-voice-1", "call the bank", 1000);
        assertFalse("an ordinary snooze", Nag.rung(s));
        assertTrue(Nag.rung(s.put(Nag.LEFT, 3)));
        assertTrue(Nag.rung(new org.json.JSONObject().put("id", "nag-voice-1").put(Nag.LEFT, 0)));
        assertFalse("not rung yet", Nag.rung(new org.json.JSONObject().put("id", "voice-1").put(Nag.LEFT, 6)));
        assertFalse(Nag.rung(null));
    }
}
