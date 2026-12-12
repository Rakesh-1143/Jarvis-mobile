package com.growthos.jarvis;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.time.LocalTime;
import org.junit.Test;

/** Round 11 new voice features: time left on a timer, "the 6 am one" for which alarm, more auto-rotate wordings, shuffle. */
public class RoundElevenFeaturesTest {

    private static void is(String said, VoiceCommand.Type type, String target) {
        VoiceCommand c = VoiceCommand.parse(said);
        assertEquals(said, type, c.type);
        assertEquals(said, target, c.target);
    }

    // ---------- time left on the timer ----------

    @Test public void timeLeftQuestionsAreUnderstood() {
        for (String s : new String[]{"how much time left", "how much time is left on the timer", "how long left on my timer", "time left on timer",
                "how much time do i have left", "how many minutes left", "how long until my timer rings", "check my timer", "time left",
                "timer kitna bacha", "timer mein kitna time bacha hai", "kitna time bacha hai", "timer lo inka entha time undi", "timer entha undi"}) {
            is(s, VoiceCommand.Type.INFO, "timer_left");
        }
        is("how much storage is left", VoiceCommand.Type.INFO, "storage"); // unchanged
        is("how much battery is left", VoiceCommand.Type.BATTERY, "");
    }

    @Test public void timerStopInHindi() {
        is("timer band karo", VoiceCommand.Type.ALARM_CONTROL, "timer");
        is("timer roko", VoiceCommand.Type.ALARM_CONTROL, "timer");
        is("stop the timer", VoiceCommand.Type.ALARM_CONTROL, "timer");
    }

    private static final String LOG = "10:04 \"what time is it\" -> time\n10:00 \"set a timer for 10 minutes\" -> timer 10 minutes\n09:58 \"open youtube\" -> opened YouTube";

    @Test public void timerLeftReadsTheNewestTimerInTheLog() {
        assertArrayEquals(new int[]{10 * 3600, 600}, TimerLeft.lastTimer(LOG));
        assertEquals("10:00 \"set a timer for 10 minutes\" -> timer 10 minutes", TimerLeft.timerLine(LOG));
        assertEquals("About 6 minutes left on your 10 minute timer, Boss.", TimerLeft.words(LOG, LocalTime.of(10, 4, 30)));
        assertEquals("Less than a minute left on your 10 minute timer, Boss.", TimerLeft.words(LOG, LocalTime.of(10, 9, 50)));
        assertEquals("Boss, your 10 minute timer has already finished.", TimerLeft.words(LOG, LocalTime.of(10, 15, 0)));
        assertNull("rang long ago", TimerLeft.words(LOG, LocalTime.of(12, 0, 0)));
        String hour = "07:00 \"set a timer for 2 hours\" -> timer 2 hours";
        assertEquals("About 1 hour 30 minutes left on your 2 hour timer, Boss.", TimerLeft.words(hour, LocalTime.of(7, 30, 30)));
    }

    @Test public void stoppedOrUnknownTimerIsNotReported() {
        String stopped = "10:02 \"stop the timer\" -> alarm timer\n" + LOG;
        assertNull(TimerLeft.lastTimer(stopped));
        assertNull(TimerLeft.timerLine(stopped));
        assertNull(TimerLeft.words(stopped, LocalTime.of(10, 4)));
        assertNull(TimerLeft.words("", LocalTime.of(10, 4)));
        assertNull(TimerLeft.words(null, LocalTime.of(10, 4)));
        assertNull("a reminder isn't a timer", TimerLeft.words("10:00 \"x\" -> reminder in 10 minutes", LocalTime.of(10, 4)));
    }

    @Test public void timerSetJustBeforeMidnightStillCounts() {
        String late = "23:58 \"set a timer for 5 minutes\" -> timer 5 minutes";
        assertEquals("About 4 minutes left on your 5 minute timer, Boss.", TimerLeft.words(late, LocalTime.of(0, 0, 0)));
    }

    @Test public void timerLeftMatchesWhatCommandRunnerRemembers() throws Exception {
        String runner = new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(src("CommandRunner.java"))), "UTF-8");
        assertTrue("the TIMER line TimerLeft reads", runner.contains("s.remember(heard, \"timer \" + len)"));
        assertTrue("the stop line TimerLeft reads", runner.contains("s.remember(heard, \"alarm \" + c.target)"));
    }

    private static String src(String name) {
        for (String root : new String[]{"src/main/java/com/growthos/jarvis/", "app/src/main/java/com/growthos/jarvis/", "android/app/src/main/java/com/growthos/jarvis/"}) {
            if (new java.io.File(root + name).exists()) return root + name;
        }
        return "android/app/src/main/java/com/growthos/jarvis/" + name;
    }

    // ---------- which alarm: "the 6 am one" ----------

    @Test public void whichAlarmAnswersWithOneOrWala() {
        String[][] cases = {{"the 6 am one", "cancel my alarm for 6 am"}, {"6 baje wala", "cancel my alarm for 6 baje"},
                {"6 baje ka", "cancel my alarm for 6 baje"}, {"the 6:30 one", "cancel my alarm for 6:30"}, {"the 7 o'clock one", "cancel my alarm for 7"},
                {"the 6 o'clock alarm", "cancel my alarm for 6"}, {"6 am wala", "cancel my alarm for 6 am"}, {"the one at 6 am", "cancel my alarm for 6 am"},
                {"subah 6 baje wala", "cancel my alarm for subah 6 baje"}};
        for (String[] c : cases) assertEquals(c[0], c[1], AskMissing.complete(AskMissing.Kind.CANCEL_ALARM, c[0]));
        assertEquals("cancel:06:00", VoiceCommand.parse(AskMissing.complete(AskMissing.Kind.CANCEL_ALARM, "the 6 am one")).target);
        assertEquals("cancel:06:00", VoiceCommand.parse(AskMissing.complete(AskMissing.Kind.CANCEL_ALARM, "6 baje wala")).target);
        assertNull("never a guess", AskMissing.complete(AskMissing.Kind.CANCEL_ALARM, "the morning one"));
        assertNull("never all", AskMissing.complete(AskMissing.Kind.CANCEL_ALARM, "all of them"));
        assertEquals("stop the alarm", AskMissing.complete(AskMissing.Kind.CANCEL_ALARM, "the ringing one"));
    }

    // ---------- auto-rotate ----------

    @Test public void moreRotateWordings() {
        for (String s : new String[]{"rotate screen", "rotate the screen", "turn auto rotate on", "auto rotate on karo", "screen rotation chalu karo",
                "rotation on", "enable the auto rotate", "turn on rotation"}) {
            is(s, VoiceCommand.Type.ROTATE, "on");
        }
        for (String s : new String[]{"turn auto rotate off", "auto rotate band karo", "rotation band karo", "auto rotate off kar do", "stop rotating the screen",
                "stop screen rotation", "lock screen in portrait", "portrait mode lock", "lock rotation", "turn off auto rotation"}) {
            is(s, VoiceCommand.Type.ROTATE, "off");
        }
    }

    // ---------- shuffle ----------

    @Test public void shuffleWordings() {
        for (String s : new String[]{"shuffle music", "shuffle songs", "shuffle", "shuffle on", "turn on shuffle", "play on shuffle", "play music on shuffle",
                "shuffle my playlist", "enable shuffle", "shuffle karo", "gaane shuffle karo", "shuffle pe chalao", "patalu shuffle cheyyi"}) {
            is(s, VoiceCommand.Type.INFO, "shuffle:on");
        }
        for (String s : new String[]{"shuffle off", "turn off shuffle", "stop shuffle", "disable shuffle", "shuffle band karo"}) {
            is(s, VoiceCommand.Type.INFO, "shuffle:off");
        }
        is("stop the music", VoiceCommand.Type.MEDIA, "pause"); // unchanged
    }

    @Test public void repeatSongWordings() {
        for (String s : new String[]{"repeat this song", "loop this song", "repeat the song", "put this song on repeat", "gaana repeat karo", "yeh gaana repeat pe lagao"}) {
            is(s, VoiceCommand.Type.INFO, "repeat_song:one");
        }
        for (String s : new String[]{"repeat the playlist", "repeat mode on", "turn on repeat"}) is(s, VoiceCommand.Type.INFO, "repeat_song:all");
        for (String s : new String[]{"repeat off", "turn off repeat", "stop repeating", "repeat band karo"}) is(s, VoiceCommand.Type.INFO, "repeat_song:off");
        // "repeat" alone still means "say that again"
        is("repeat", VoiceCommand.Type.REPEAT, "");
        is("repeat that", VoiceCommand.Type.REPEAT, "");
        assertEquals(1, NewMediaShuffle.repeatMode("one"));
        assertEquals(2, NewMediaShuffle.repeatMode("all"));
        assertEquals(0, NewMediaShuffle.repeatMode("off"));
        assertEquals("This song is on repeat in Spotify, Boss.", NewMediaShuffle.repeatWords("Spotify", "one", true, true));
        assertEquals("Repeat off, Boss.", NewMediaShuffle.repeatWords("", "off", true, true));
    }

    @Test public void shuffleWords() {
        assertEquals("Shuffle on in Spotify, Boss.", NewMediaShuffle.words("Spotify", true, true, true));
        assertEquals("Shuffle off, Boss.", NewMediaShuffle.words("", false, true, true));
        assertTrue(NewMediaShuffle.words(null, true, false, true).contains("nothing is playing"));
        assertTrue(NewMediaShuffle.words(null, true, false, false).contains("notification access"));
        assertEquals("android.support.v4.media.session.action.SET_SHUFFLE_MODE", NewMediaShuffle.ACTION);
    }
}
