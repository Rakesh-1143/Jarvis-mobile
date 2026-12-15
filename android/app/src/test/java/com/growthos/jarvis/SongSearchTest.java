package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** "Identify this song" opens a song finder; a repeating alarm can name its days before the time. */
public class SongSearchTest {
    private static VoiceCommand p(String s) { return VoiceCommand.parse(s); }
    private static String w(String s) { VoiceCommand v = p(s); return v.type + "|" + v.target + "|" + v.message; }

    @Test public void namesASongPlayingNearby() {
        for (String x : new String[]{"identify this song", "shazam this", "shazam", "find this song", "recognize this music",
                "what song is playing around me", "ye gaana pehchano", "ee pata kanukko"})
            assertEquals(x, "INFO|moto14:song|", w(x));
        // What the phone itself plays is still read from the playing app; opening Shazam is still opening an app.
        assertEquals("INFO|now_playing|", w("what song is this"));
        assertEquals("INFO|now_playing|", w("name this song"));
        assertEquals(VoiceCommand.Type.OPEN_APP, p("open shazam").type);
        assertNull(SongSearch.parse("play this song"));
        assertNull(SongSearch.parse("find a song for my workout"));
    }

    @Test public void picksAFinderAndSaysSo() {
        assertEquals("shazam", SongSearch.pick(true, true));
        assertEquals("google", SongSearch.pick(false, true));
        assertEquals("", SongSearch.pick(false, false));
        assertTrue(SongSearch.words("shazam").contains("Shazam"));
        assertTrue(SongSearch.words("").contains("Play Store"));
    }

    @Test public void repeatingAlarmWithTheDaysFirst() {
        assertEquals("ALARM|06:00|weekdays", w("set an alarm for weekdays at 6"));
        assertEquals("ALARM|06:00|daily", w("set an alarm every day at 6"));
        assertEquals("ALARM|08:00|weekends", w("alarm for weekends at 8 am"));
        assertEquals("ALARM|06:30|weekdays", w("set alarm on weekdays at 6:30"));
        assertEquals("ALARM|07:00|daily", w("set an alarm every day at 7 in the morning"));
        assertEquals("ALARM|06:00|weekdays", w("set alarm for 6 am every weekday"));
        assertEquals("ALARM|06:00|", w("set an alarm for 6"));
    }

    @Test public void whereMusicPlaysIsNotAnApp() {
        for (String x : new String[]{"play music in the car", "play songs in my room", "play music on loop", "play music on speaker"})
            assertEquals(x, "MEDIA|play|", w(x));
        assertEquals("SEARCH|youtube|arijit", w("play arijit songs in the car"));
        assertEquals("SEARCH|spotify|music", w("play music on spotify"));
    }

    @Test public void readsTheLastNoteOrAll() {
        for (String x : new String[]{"read my last note", "what was my last note", "my last note", "read my latest note", "aakhri note sunao"})
            assertEquals(x, "READ_NOTES|last|", w(x));
        for (String x : new String[]{"what did i note down", "what's in my notes", "read all my notes", "mere notes padho", "read my notes"})
            assertEquals(x, "READ_NOTES||", w(x));
        assertEquals("NOTE||buy milk", w("note down buy milk"));
        assertEquals("Boss, your last note, from 15 Dec, 9:10 AM, says: buy milk.", Notes.lastWords(new String[]{"15 Dec, 9:10 AM", "buy milk "}));
        assertEquals("Boss, you have no notes.", Notes.lastWords(null));
    }
}
