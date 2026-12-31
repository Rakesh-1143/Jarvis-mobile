package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;

import org.junit.Test;

/**
 * Round 12 whole-round regression guard: commands that worked at the end of round 11 (d2cd636) and must keep doing
 * the same thing. Found by parsing every sweep phrase and every short test string with both builds and comparing;
 * these are the call / message / switch / alarm commands whose result did not change and must not drift later.
 */
public class RoundTwelveRegressionTest {
    private static void is(String said, VoiceCommand.Type type, String target, String message) {
        VoiceCommand c = VoiceCommand.parse(said);
        assertEquals(said, type, c.type);
        assertEquals(said, target, c.target);
        assertEquals(said, message, c.message.trim());
    }

    @Test public void callsStillGoToTheSamePerson() {
        is("ravi ko call karo", VoiceCommand.Type.CALL, "ravi", "");
        is("amma ki phone cheyyi", VoiceCommand.Type.CALL, "amma", "");
        is("ravi ko video call karo", VoiceCommand.Type.WHATSAPP_CALL, "ravi", "video");
    }

    @Test public void aPhoneNumberAfterAtOrOnIsNeverTakenAsAReminderTime() {
        for (String s : new String[]{"call ravi at 9876543210", "call ravi on 9876543210",
                "call the office at 04023456789", "call ravi at home"}) {
            VoiceCommand c = VoiceCommand.parse(s);
            assertEquals(s, VoiceCommand.Type.CALL, c.type);
            assertNotEquals(s, VoiceCommand.Type.REMINDER, c.type);
        }
        is("call 9876543210 at 5 pm", VoiceCommand.Type.REMINDER, "17:00", "call 9876543210"); // it looked for "9876543210 at 5 pm" in the contacts
    }

    @Test public void messagesKeepTheirNameAndWords() {
        is("message ravi i'm coming", VoiceCommand.Type.SEND_MESSAGE, "ravi", "i'm coming");
        is("text ravi call me", VoiceCommand.Type.SEND_MESSAGE, "ravi", "call me");
        is("send ravi a message saying hello", VoiceCommand.Type.SEND_MESSAGE, "ravi", "hello");
        is("papa ko message bhejo ki main aa raha hoon", VoiceCommand.Type.SEND_MESSAGE, "papa", "main aa raha hoon");
        is("ravi ki message pampu nenu vastunna", VoiceCommand.Type.SEND_MESSAGE, "ravi", "nenu vastunna");
    }

    @Test public void unclearMessagesStillGoToTheAiNotToAContact() {
        for (String s : new String[]{"message ravi yes", "text ravi bring milk"}) {
            assertEquals(s, VoiceCommand.Type.UNKNOWN, VoiceCommand.parse(s).type);
        }
    }

    @Test public void switchesAlarmsAndAppsUnchanged() {
        is("wifi on cheyyi", VoiceCommand.Type.TOGGLE, "wifi", "on");
        is("bluetooth off cheyyi", VoiceCommand.Type.TOGGLE, "bluetooth", "off");
        is("torch on cheyyi", VoiceCommand.Type.TORCH, "on", "");
        is("6 baje ka alarm lagao", VoiceCommand.Type.ALARM, "06:00", "");
        is("10 minute ka timer lagao", VoiceCommand.Type.TIMER, "600", "");
        is("youtube kholo", VoiceCommand.Type.OPEN_APP, "youtube", "");
        is("gaana bajao", VoiceCommand.Type.MEDIA, "play", "");
    }

    @Test public void aRealNameIsStillSaved() {
        is("call me ravi", VoiceCommand.Type.SET_NAME, "ravi", "");
        is("call me tony stark", VoiceCommand.Type.SET_NAME, "tony stark", "");
    }
}
