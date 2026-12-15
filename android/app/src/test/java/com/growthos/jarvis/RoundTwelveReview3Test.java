package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Test;

/** Review of round 12: call with a time, early end of listening, good night, the 15-or-50 question in a chain. */
public class RoundTwelveReview3Test {

    private static VoiceCommand p(String s) { return VoiceCommand.parse(s); }

    @Test public void callWithTimeAndWhatsAppKeepsTheWhatsAppPartInTheReminder() {
        for (String s : new String[]{"call ravi at 5 pm on whatsapp", "call ravi on whatsapp at 5 pm"}) {
            VoiceCommand c = p(s);
            assertEquals(s, VoiceCommand.Type.REMINDER, c.type);
            assertEquals(s, "17:00", c.target);
            assertEquals(s, "call ravi on whatsapp", c.message);
        }
        VoiceCommand v = p("video call ravi at 5 pm");
        assertEquals(VoiceCommand.Type.REMINDER, v.type);
        assertEquals("video call ravi", v.message);
        assertEquals("call amma on speaker", p("call amma at 5 pm on speaker").message);
    }

    @Test public void sharpIsDroppedAndAChainIsNotSwallowedIntoTheReminder() {
        VoiceCommand c = p("call ravi at 5 pm sharp");
        assertEquals(VoiceCommand.Type.REMINDER, c.type);
        assertEquals("call ravi", c.message);
        // "... and turn on wifi" must never become part of the reminder's words.
        for (String s : new String[]{"call ravi at 9 and turn on wifi", "call ravi at 5 pm and tell him"}) {
            VoiceCommand x = p(s);
            assertFalse(s, x.type == VoiceCommand.Type.REMINDER && x.message.contains("and"));
        }
    }

    @Test public void callsThatAreNotATimeStayCalls() {
        for (String s : new String[]{"call ravi at home", "call amma at office", "call 1800 123 4567", "call ravi at 9876543210",
                "call the number at the bottom", "call mom at work", "call 108"}) {
            assertEquals(s, VoiceCommand.Type.CALL, p(s).type);
        }
    }

    @Test public void phoneSettingsWithATimeAreNeverARemindToCall() {
        for (String s : new String[]{"phone silent at 10 pm", "phone lock in 5 minutes", "ring alarm at 6 am", "phone dnd at 10 pm",
                "phone mute in 30 minutes", "call recording at 5"}) {
            VoiceCommand c = p(s);
            assertFalse(s, c.type == VoiceCommand.Type.REMINDER && c.message.startsWith("call "));
        }
        assertEquals("call mom on whatsapp", p("call mom tomorrow morning on whatsapp").message);
    }

    @Test public void ringTomorrowUsesTheSameTimeAsAnyReminderForTomorrow() {
        VoiceCommand ring = p("ring amma tomorrow"), plain = p("remind me tomorrow to call amma");
        assertEquals(plain.type, ring.type);
        assertEquals(plain.target, ring.target);
        assertEquals("call amma", ring.message);
    }

    @Test public void hindiCallLaterWithMujhe() {
        VoiceCommand c = p("mujhe ravi ko 5 baje call karna hai");
        assertEquals(VoiceCommand.Type.REMINDER, c.type);
        assertEquals("call ravi", c.message);
        assertEquals(p("ravi ko 5 baje call karna hai").target, c.target);
    }

    @Test public void clearCommandWaitsLongEnoughForSentencesThatGoOn() {
        assertTrue("fast listening waits at least 0.7 s", ClearCommand.STABLE_CHUNKS * 80 >= 700);
        assertTrue("phone recognizer waits at least 0.9 s of unchanged words", ClearCommand.PARTIAL_STABLE_MS >= 900);
        assertTrue(ClearCommand.PARTIAL_STABLE_MS < PhoneRecognizer.END_SILENCE_MS);
        assertTrue(ClearCommand.complete("next song please"));
        for (String s : new String[]{"turn on the torch and wifi", "turn on the torch for 5 minutes", "pause the music after this song",
                "lock the phone in 10 minutes"}) {
            assertFalse(s, ClearCommand.complete(s));
        }
        assertFalse(ClearCommand.endEarly("turn on the torch", 6));
    }

    @Test public void goodNightInsideALongerSentenceIsStillAMessage() {
        for (String s : new String[]{"message ravi good night", "send good night to amma", "whatsapp ravi good night", "text amma good night"}) {
            VoiceCommand c = p(s);
            assertEquals(s, VoiceCommand.Type.SEND_MESSAGE, c.type);
            assertEquals(s, "good night", c.message);
        }
        for (String s : new String[]{"say good night to papa on whatsapp", "good night ravi", "tell papa good night", "good night message to ravi"}) {
            assertNull(s, Daily12.parse(s));
            assertNotEquals(s, "daily12:night", p(s).target);
        }
        assertEquals("daily12:night", p("good night").target);
    }

    @Test public void bareGoodNightInConversationModeIsNotAnswered() {
        assertTrue(Daily12.overheard(p("good night"), "good night"));
        assertTrue(Daily12.overheard(p("shubh ratri"), "shubh ratri"));
        assertFalse(Daily12.overheard(p("good night jarvis"), "good night jarvis"));
        assertFalse(Daily12.overheard(p("message ravi good night"), "message ravi good night"));
        assertFalse(Daily12.overheard(null, "good night"));
        String conv = src("Conversation.java");
        assertTrue(conv.contains("|| Daily12.overheard(c, text)"));
    }

    @Test public void listsSavedAsTheOrMyAreReadAsTheShoppingList() {
        assertEquals("shopping", Lists.canonical("the"));
        assertEquals("shopping", Lists.canonical("my"));
        assertEquals("to-do", Lists.canonical("the to do"));
        assertTrue(src("Lists.java").contains("k.matches(\"(?:the|my|a|our|this|that|your)\") ? \"shopping\" : k"));
    }

    private static String src(String name) {
        try {
            java.nio.file.Path p = java.nio.file.Paths.get("android/app/src/main/java/com/growthos/jarvis/" + name);
            if (!java.nio.file.Files.exists(p)) p = java.nio.file.Paths.get("src/main/java/com/growthos/jarvis/" + name);
            if (!java.nio.file.Files.exists(p)) p = java.nio.file.Paths.get("app/src/main/java/com/growthos/jarvis/" + name);
            return new String(java.nio.file.Files.readAllBytes(p), java.nio.charset.StandardCharsets.UTF_8);
        } catch (java.io.IOException e) {
            throw new AssertionError(e);
        }
    }

    @Test public void noAlarmAnswers() {
        assertEquals("Boss, you have no alarms set.", Daily12.alarmIn(0, 1000));
        assertTrue(Daily12.night(0, 1000).startsWith("Good night, Boss."));
        assertEquals("daily12:alarm_in", p("how long until my alarm").target);
    }

    @Test public void chainDoubtAsksOnceAndOnlyForANumberedStep() {
        List<String> two = Arrays.asList("turn on wifi and set a timer for 15 minutes", "turn on wifi and set a timer for 50 minutes");
        ArrayDeque<VoiceCommand> rest = new ArrayDeque<>();
        rest.add(new VoiceCommand(VoiceCommand.Type.TIMER, "900"));
        int[] pair = PlanCheck.chainDoubt(null, rest, two);
        assertNotNull(pair);
        assertEquals(15, pair[0]);
        assertEquals(50, pair[1]);
        // The picked answer is run as a single guess: nothing left to compare, so no second question.
        assertNull(PlanCheck.chainDoubt(null, rest, Collections.singletonList(two.get(0))));
        ArrayDeque<VoiceCommand> plain = new ArrayDeque<>();
        plain.add(new VoiceCommand(VoiceCommand.Type.TOGGLE, "wifi"));
        assertNull(PlanCheck.chainDoubt(null, plain, two));
    }

    @Test public void precompiledNumberWordsStillRead() {
        assertEquals("21", Spoken.numbers("twenty one"));
        assertEquals("99", Spoken.numbers("ninety nine"));
        assertEquals("5:30", Spoken.numbers("5:30"));
        assertEquals("6:30", Spoken.numbers("half past six"));
        assertEquals("6:30", Spoken.numbers("half past 6"));
        assertEquals(VoiceCommand.Type.TIMER, p("set a timer for twenty one minutes").type);
        assertEquals("1260", p("set a timer for twenty one minutes").target);
        assertEquals("1200", p("iravai nimishala timer").target);
    }
}
