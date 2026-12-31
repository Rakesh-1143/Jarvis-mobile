package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.nio.file.Files;
import java.nio.file.Paths;
import org.junit.Test;

/** A bare "set an alarm" / "set a timer" / "remind me" asks for the time; the next answer completes the command. */
public class RoundNineAskTest {
    @Test public void bareCommandsAreFound() {
        assertEquals(AskMissing.Kind.ALARM, AskMissing.bare("set an alarm"));
        assertEquals(AskMissing.Kind.ALARM, AskMissing.bare("Set an alarm."));
        assertEquals(AskMissing.Kind.ALARM, AskMissing.bare("wake me up"));
        assertEquals(AskMissing.Kind.ALARM, AskMissing.bare("alarm laga do"));
        assertEquals(AskMissing.Kind.TIMER, AskMissing.bare("set a timer"));
        assertEquals(AskMissing.Kind.TIMER, AskMissing.bare("timer set karo"));
        assertEquals(AskMissing.Kind.REMINDER, AskMissing.bare("remind me"));
        assertEquals(AskMissing.Kind.REMINDER, AskMissing.bare("set a reminder please"));
    }

    @Test public void commandsWithATimeAreNotBare() {
        assertNull(AskMissing.bare("set an alarm for 6"));
        assertNull(AskMissing.bare("set a timer for 5 minutes"));
        assertNull(AskMissing.bare("remind me at 7 to call amma"));
        assertNull(AskMissing.bare("what is an alarm"));
        assertNull(AskMissing.bare(""));
        assertNull(AskMissing.bare(null));
    }

    @Test public void barePhrasesStillFallThroughTheParser() {
        for (String t : new String[]{"set an alarm", "set a timer", "remind me", "wake me up", "alarm laga do", "timer set karo"})
            assertEquals(t, VoiceCommand.Type.UNKNOWN, VoiceCommand.parse(t).type);
    }

    @Test public void questionsAskTheMissingPart() {
        assertTrue(AskMissing.question(AskMissing.Kind.ALARM).startsWith("What time should I set the alarm for"));
        assertTrue(AskMissing.question(AskMissing.Kind.TIMER).startsWith("For how long"));
        assertTrue(AskMissing.question(AskMissing.Kind.REMINDER).startsWith("When should I remind you, and what about"));
    }

    @Test public void answerCompletesTheCommand() {
        VoiceCommand a = VoiceCommand.parse(AskMissing.complete(AskMissing.Kind.ALARM, "6 30 am"));
        assertEquals(VoiceCommand.Type.ALARM, a.type);
        assertEquals("06:30", a.target);
        assertEquals("set an alarm for 7", AskMissing.complete(AskMissing.Kind.ALARM, "at 7"));
        VoiceCommand t = VoiceCommand.parse(AskMissing.complete(AskMissing.Kind.TIMER, "5 minutes"));
        assertEquals(VoiceCommand.Type.TIMER, t.type);
        assertEquals("300", t.target);
        assertEquals("set a timer for 5 minutes", AskMissing.complete(AskMissing.Kind.TIMER, "for 5 minutes"));
        VoiceCommand r = VoiceCommand.parse(AskMissing.complete(AskMissing.Kind.REMINDER, "at 7 to call amma"));
        assertEquals(VoiceCommand.Type.REMINDER, r.type);
        assertEquals("set an alarm for 8", AskMissing.complete(AskMissing.Kind.TIMER, "set an alarm for 8"));
    }

    @Test public void noAnswerOrAnotherBareCommandAsksNoMore() {
        assertNull(AskMissing.complete(AskMissing.Kind.ALARM, ""));
        assertNull(AskMissing.complete(AskMissing.Kind.ALARM, null));
        assertNull(AskMissing.complete(AskMissing.Kind.ALARM, "set an alarm"));
    }

    @Test public void conversationReusesTheAskThenListenFlow() throws Exception {
        String src = new String(Files.readAllBytes(Paths.get(root(), "android/app/src/main/java/com/growthos/jarvis/Conversation.java")), "UTF-8");
        assertTrue(src.contains("AskMissing.bare(text)"));
        assertTrue(src.contains("AskMissing.question(kind) : AskMissing.thatAlarm(alarm), () -> s.listen("));
        assertTrue(src.contains("ListenRecovery.endsFollowUp(said)"));
    }

    private static String root() {
        java.io.File f = new java.io.File("").getAbsoluteFile();
        while (f != null && !new java.io.File(f, "android/app/src/main").isDirectory()) f = f.getParentFile();
        return f == null ? "." : f.getPath();
    }
}
