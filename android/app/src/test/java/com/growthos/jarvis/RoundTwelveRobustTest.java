package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.nio.file.Files;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.LocalDateTime;
import org.junit.Test;

/** Round 12 phone-side robustness: guarded answers, the early end of a listen, odd payloads and alarm times. */
public class RoundTwelveRobustTest {

    // ----- EverydayJobs: the round 12 answers can't stop Jarvis -----

    @Test public void round12TargetsAreKnown() {
        for (String t : new String[]{"fun:sw:start", "fun:countdown:10", "handy:timer_pause", "daily12:night", "extra12:until", "more:tip:10:800"})
            assertTrue(t, EverydayJobs.isRound12(t));
        for (String t : new String[]{null, "", "timer_left", "now_playing", "shuffle:on", "storage", "funny"})
            assertFalse(String.valueOf(t), EverydayJobs.isRound12(t));
    }

    @Test public void everydayJobsGuardsTheRound12Answers() throws Exception {
        String src = read("EverydayJobs.java");
        assertTrue(src.contains("if (round12(heard, c, done)) return;"));
        assertTrue(src.contains("catch (RuntimeException ex)"));
        assertTrue(src.contains("s.say(ROUND12_SORRY, done)"));
        assertTrue(src.contains("msg = c.message == null ? \"\" : c.message"));
        // The answers are no longer called outside the guard.
        int guard = src.indexOf("private boolean round12(");
        assertEquals(-1, src.indexOf("FunVoiceJobs.run(", src.indexOf("void everyday(")));
        assertTrue(src.indexOf("Extra12.answer(") > guard);
    }

    @Test public void answersWithOddPayloadsDoNotThrow() {
        LocalDateTime night = LocalDateTime.of(2026, 12, 13, 23, 59);
        for (String[] x : new String[][]{{"extra12:until", "0:00|"}, {"extra12:until", "12:00|p"}, {"extra12:until", "0:00|a"},
                {"extra12:leap", "0000"}, {"extra12:leap", "9999"}, {"extra12:leap", "next"}, {"extra12:dayof", "2023-02-29"},
                {"extra12:dayof", "9999-12-31"}, {"extra12:dateon", "MONDAY|next"}, {"extra12:nothing", ""}})
            assertNotNull(x[1], Extra12.answer(x[0], x[1], night));
        assertNotNull(HandyVoice.answer("handy:every:2 hours", null));
        assertNotNull(HandyVoice.answer("handy:unknown", null));
        assertNotNull(MoreAnswers.answer("more:split:100", "", LocalDate.of(2026, 12, 31)));
        assertNotNull(MoreAnswers.answer("more:tip", "", LocalDate.of(2026, 12, 31)));
    }

    @Test public void countdownIsOneUtterance() {
        // One say() call, so "stop" / "chup" stops the whole countdown and nothing blocks a thread between numbers.
        assertEquals("3. 2. 1. Go!", FunVoice.countdown(3));
        assertFalse(FunVoice.countdown(30).contains("\n"));
    }

    // ----- next alarm (Android's AlarmClockInfo may be null, or already past) -----

    @Test public void noAlarmOrPastAlarmSaysNone() {
        long now = 1_765_000_000_000L;
        assertEquals("Good night, Boss. You have no alarm set for the morning.", Daily12.night(0, now));
        assertEquals("Good night, Boss. You have no alarm set for the morning.", Daily12.night(now - 1, now));
        assertEquals("Boss, you have no alarms set.", Daily12.alarmIn(0, now));
        assertTrue(Daily12.alarmIn(now + 3 * 86_400_000L + 60_000, now).contains("3 days from now"));
        assertTrue(Daily12.night(now + 30_000, now).contains("less than a minute"));
    }

    @Test public void nextAlarmReadIsGuarded() throws Exception {
        String src = read("Daily12Jobs.java");
        assertTrue(src.contains("am == null ? null : am.getNextAlarmClock()"));
        assertTrue(src.contains("a == null ? 0 : a.getTriggerTime()"));
        assertTrue(src.contains("catch (RuntimeException e)"));
    }

    // ----- phone recognizer: early end -----

    @Test public void clearCommandDoesNotCutAnAnswerToJarvisQuestion() {
        assertFalse(PhoneRecognizer.clearCommandMayEnd("What should the message say, Boss?", 500));
        assertFalse(PhoneRecognizer.clearCommandMayEnd("  Which app?  ", 0));
        assertTrue(PhoneRecognizer.clearCommandMayEnd("What should the message say, Boss?", PhoneRecognizer.ANSWER_WINDOW_MS + 1));
        assertTrue(PhoneRecognizer.clearCommandMayEnd("It's 5 PM, Boss.", 100));
        assertTrue(PhoneRecognizer.clearCommandMayEnd("", 100));
        assertTrue(PhoneRecognizer.clearCommandMayEnd(null, 100));
    }

    @Test public void earlyEndIsDroppedWhenTheListenEnds() throws Exception {
        String src = read("PhoneRecognizer.java");
        int results = src.indexOf("public void onResults(Bundle b) {"), error = src.indexOf("public void onError(int e) {");
        assertTrue(results > 0 && error > 0);
        assertTrue(src.indexOf("cancelEarlyEnd();", results) < src.indexOf("if (s.recognizer != mine)", results));
        assertTrue(src.indexOf("cancelEarlyEnd();", error) < src.indexOf("if (s.recognizer != mine)", error));
        // A stale early end (an older listen) never stops the recognizer that listens now.
        assertTrue(src.contains("if (s.recognizer != mine || !words.equals(partial[0])) return;"));
        assertTrue(src.contains("boolean clear = (shortAnswer || commandEnds) && (shortAnswer ? ShortAnswer.complete(words) : ClearCommand.complete(words));"));
    }

    @Test public void clearCommandHandlesNothingHeard() {
        assertFalse(ClearCommand.complete(null));
        assertFalse(ClearCommand.complete(""));
        assertFalse(ClearCommand.endEarly(null, 100));
        assertTrue(ClearCommand.endEarly("turn on the torch", ClearCommand.STABLE_CHUNKS));
    }

    // ----- contacts watcher -----

    @Test public void contactsAreWatchedOnceWithTheAppContext() throws Exception {
        String src = read("Contacts.java");
        assertTrue(src.contains("private static synchronized void watch(Context c)"));
        assertTrue(src.contains("if (watching) return;"));
        assertTrue(src.contains("c.getApplicationContext()"));
    }

    private static String read(String file) throws Exception {
        for (String p : new String[]{"android/app/src/main/java/com/growthos/jarvis/", "app/src/main/java/com/growthos/jarvis/", "src/main/java/com/growthos/jarvis/"})
            if (Files.exists(Paths.get(p + file))) return new String(Files.readAllBytes(Paths.get(p + file)), "UTF-8");
        return new String(Files.readAllBytes(Paths.get("android/app/src/main/java/com/growthos/jarvis/" + file)), "UTF-8");
    }
}
