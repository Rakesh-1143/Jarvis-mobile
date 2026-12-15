package com.growthos.jarvis;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Calendar;
import java.util.List;
import org.junit.Test;

/** Round 12: chained named timers ask 15 or 50; good night / next alarm / examples answers (Daily12). */
public class RoundTwelveDailyTest {

    private static VoiceCommand info(String target, String msg) { return new VoiceCommand(VoiceCommand.Type.INFO, target, msg); }

    @Test public void namedTimerCountsAsANumberedCommand() {
        assertTrue(PlanCheck.usesNumber(info("fun:timer:900", "pasta")));
        assertTrue(PlanCheck.usesNumber(new VoiceCommand(VoiceCommand.Type.TIMER, "900")));
        assertFalse(PlanCheck.usesNumber(info("fun:sw:start", "")));
        assertFalse(PlanCheck.usesNumber((VoiceCommand) null));
    }

    @Test public void namedTimerLaterInAChainIsAsked() {
        List<String> guesses = Arrays.asList("turn on wifi and set a pasta timer for 15 minutes", "turn on wifi and set a pasta timer for 50 minutes");
        VoiceCommand wifi = new VoiceCommand(VoiceCommand.Type.TOGGLE, "wifi on");
        ArrayDeque<VoiceCommand> rest = new ArrayDeque<>();
        rest.add(info("fun:timer:900", "pasta"));
        assertArrayEquals(new int[]{15, 50}, PlanCheck.chainDoubt(wifi, rest, guesses));
        // A plain timer later in a chain is asked the same way.
        ArrayDeque<VoiceCommand> plain = new ArrayDeque<>();
        plain.add(new VoiceCommand(VoiceCommand.Type.TIMER, "900"));
        assertArrayEquals(new int[]{15, 50}, PlanCheck.chainDoubt(wifi, plain, guesses));
        // Nothing with a number: no question; guesses that agree: no question.
        assertNull(PlanCheck.chainDoubt(wifi, new ArrayDeque<>(), guesses));
        assertNull(PlanCheck.chainDoubt(wifi, null, guesses));
        assertNull(PlanCheck.chainDoubt(wifi, rest, Arrays.asList("turn on wifi and set a pasta timer for 15 minutes")));
        // The named timer alone still asks.
        assertArrayEquals(new int[]{15, 50}, PlanCheck.chainDoubt(info("fun:timer:900", "pasta"), null, guesses));
    }

    @Test public void aiPlanWithANamedTimerAsksToo() {
        List<String> guesses = Arrays.asList("turn on wifi and set a pasta timer for 15 minutes", "turn on wifi and set a pasta timer for 50 minutes");
        List<VoiceCommand> steps = Arrays.asList(new VoiceCommand(VoiceCommand.Type.TOGGLE, "wifi on"), info("fun:timer:900", "pasta"));
        PlanCheck.Verdict v = PlanCheck.check(guesses, new java.util.ArrayList<>(steps), 1.0, "", null, "");
        assertEquals("Boss, did you say 15 or 50?", v.ask);
    }

    @Test public void conversationChecksTheQueuedSteps() throws Exception {
        String src = new String(Files.readAllBytes(Paths.get(root() + "Conversation.java")));
        assertTrue(src.contains("PlanCheck.chainDoubt(null, s.pendingGuesses == guesses ? s.pending : null, guesses)"));
    }

    private static String root() {
        for (String p : new String[]{"android/app/src/main/java/com/growthos/jarvis/", "app/src/main/java/com/growthos/jarvis/", "src/main/java/com/growthos/jarvis/"})
            if (Files.exists(Paths.get(p + "Conversation.java"))) return p;
        return "android/app/src/main/java/com/growthos/jarvis/";
    }

    private static String[] p(String t) { return Daily12.parse(t); }

    @Test public void goodNightInThreeLanguages() {
        for (String t : new String[]{"good night", "good night jarvis", "goodnight boss", "shubh ratri", "subh ratri jarvis", "good night cheppu", "jarvis good night bolo"})
            assertArrayEquals(t, new String[]{"INFO", "daily12:night", ""}, p(t));
        for (String t : new String[]{"good night everyone at the party", "good night moon", "play good night song", "when i say good night turn on dnd"})
            assertNull(t, p(t));
    }

    @Test public void goodMorningInHindiAndTelugu() {
        for (String t : new String[]{"subh prabhat", "shubh prabhat jarvis", "suprabhat", "shubhodayam", "good morning cheppu", "subh prabhat bolo"})
            assertArrayEquals(t, new String[]{"BRIEFING", "", ""}, p(t));
    }

    @Test public void nextAlarmInThreeLanguages() {
        for (String t : new String[]{"how long until my alarm", "how long till my next alarm", "how much time until my alarm", "when is my alarm", "when does my alarm go off",
                "what time is my alarm", "what time is my alarm set for", "alarm kitne baje hai", "mera alarm kitne baje ka hai", "agla alarm kab hai", "alarm kab bajega",
                "alarm bajne mein kitna time hai", "next alarm eppudu", "naa alarm eppudu mogutundi", "alarm enni gantalaku", "alarm ki inka entha time undi"})
            assertArrayEquals(t, new String[]{"INFO", "daily12:alarm_in", ""}, p(t));
        for (String t : new String[]{"when is my next alarm", "what is my next alarm", "set an alarm for 6", "alarm band karo", "alarm kitne baje lagau", "how long until christmas"}) assertNull(t, p(t));
    }

    @Test public void examplesInThreeLanguages() {
        for (String t : new String[]{"give me some examples", "what else can you do", "what all can you do", "kya kya kar sakte ho", "tum kya kar sakte ho", "nuvvu emi cheyagalavu", "meeru em chestaru"})
            assertArrayEquals(t, new String[]{"INFO", "daily12:examples", ""}, p(t));
        assertNull(p("what can you do")); // still the full help
        assertTrue(Daily12.EXAMPLES_ANSWER.contains("stopwatch") && Daily12.EXAMPLES_ANSWER.contains("Count down") && Daily12.EXAMPLES_ANSWER.contains("tip")
                && Daily12.EXAMPLES_ANSWER.contains("Split") && Daily12.EXAMPLES_ANSWER.contains("shopping list"));
    }

    @Test public void theExamplesWork() {
        for (String t : new String[]{"start a stopwatch", "count down from 10", "set a pasta timer for 15 minutes", "what is the tip on 800 at 10 percent", "split 1200 between 4", "add milk to my shopping list", "list mein anda add karo"})
            assertFalse(t, VoiceCommand.parse(t).type == VoiceCommand.Type.UNKNOWN);
    }

    @Test public void voiceCommandUsesDaily12() {
        assertEquals(VoiceCommand.Type.INFO, VoiceCommand.parse("alarm kitne baje hai").type);
        assertEquals("daily12:night", VoiceCommand.parse("shubh ratri").target);
        assertEquals(VoiceCommand.Type.BRIEFING, VoiceCommand.parse("suprabhat").type);
        assertEquals(VoiceCommand.Type.BRIEFING, VoiceCommand.parse("good morning jarvis").type);
        assertEquals(VoiceCommand.Type.HELP, VoiceCommand.parse("what can you do").type);
        assertEquals(VoiceCommand.Type.NEXT_ALARM, VoiceCommand.parse("when is my next alarm").type);
    }

    private static long at(int day, int h, int m) {
        Calendar c = Calendar.getInstance(); c.clear(); c.set(2026, Calendar.DECEMBER, day, h, m); return c.getTimeInMillis();
    }

    @Test public void alarmAnswers() {
        long now = at(13, 23, 10);
        assertEquals("Boss, your next alarm is at 6:30 AM tomorrow, 7 hours 20 minutes from now.", Daily12.alarmIn(at(14, 6, 30), now));
        assertEquals("Good night, Boss. Your alarm rings at 6:30 AM tomorrow, in 7 hours 20 minutes. Sleep well.", Daily12.night(at(14, 6, 30), now));
        assertEquals("Boss, you have no alarms set.", Daily12.alarmIn(0, now));
        assertEquals("Good night, Boss. You have no alarm set for the morning.", Daily12.night(0, now));
        assertEquals("11:40 PM today", Daily12.when(at(13, 23, 40), now));
        assertTrue(Daily12.when(at(16, 9, 0), now).startsWith("9:00 AM on Wednesday"));
        assertEquals("1 hour", Daily12.span(3_600_000));
        assertEquals("45 minutes", Daily12.span(45 * 60_000));
        assertEquals("1 minute", Daily12.span(30_000 + 30_000));
        assertEquals("less than a minute", Daily12.span(20_000));
        assertEquals("2 days 3 hours", Daily12.span((51 * 60 + 5) * 60_000L));
        assertNotNull(Daily12.when(at(31, 23, 0), at(31, 22, 0)));
        assertEquals("12:10 AM tomorrow", Daily12.when(nextYear(), at(31, 23, 50)));
    }

    private static long nextYear() { Calendar c = Calendar.getInstance(); c.clear(); c.set(2027, Calendar.JANUARY, 1, 0, 10); return c.getTimeInMillis(); }
}
