package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import org.junit.Test;

/** Songs and search-then-act jobs done on the phone, without Gemini. */
public class SearchStepsTest {
    private static String said(String text) {
        VoiceCommand c = VoiceCommand.parse(text);
        return c.type + " [" + c.target + "]" + (c.message.isEmpty() ? "" : " [" + c.message + "]");
    }

    @Test public void playASongSearchesYouTube() {
        assertEquals("SEARCH [youtube] [believer]", said("play believer"));
        assertEquals("SEARCH [youtube] [arijit singh]", said("play arijit singh songs"));
        assertEquals("SEARCH [youtube] [arijit singh]", said("play songs of arijit singh"));
        assertEquals("SEARCH [youtube] [believer]", said("Hey Jarvis, play believer song"));
        assertEquals("SEARCH [youtube music] [kesariya]", said("play kesariya on youtube music")); // the app said wins
    }

    @Test public void notEveryPlayIsASong() {
        assertEquals(VoiceCommand.Type.PLAY_ITEM, VoiceCommand.parse("play the first video").type);
        assertEquals(VoiceCommand.Type.MEDIA, VoiceCommand.parse("play some music").type);
        assertEquals(VoiceCommand.Type.UNKNOWN, VoiceCommand.parse("play a game").type);
        assertEquals(VoiceCommand.Type.UNKNOWN, VoiceCommand.parse("play chess with me").type);
        assertTrue(VoiceCommand.parse("play it again").type != VoiceCommand.Type.SEARCH); // repeats the song, never a search
        assertEquals(VoiceCommand.parse("repeat this song").type, VoiceCommand.parse("play it again").type);
        assertEquals(VoiceCommand.Type.UNKNOWN, VoiceCommand.parse("play ludo").type);
        // Everyday speech in the room is not a song request.
        for (String t : new String[] {"put on your shoes", "put on a jacket", "play outside", "play with the dog", "play fair",
                "put on a timer for 5 minutes", "put on the fan", "play my voicemail", "play store", "play together",
                "play the guitar", "play tennis", "play pubg", "play along", "play nice", "play safe", "play me", "play him",
                "play voice note", "play the recording", "play netflix", "play spotify", "play a joke on him"}) {
            VoiceCommand c = VoiceCommand.parse(t);
            assertTrue(t + " -> " + c.type + " " + c.target, c.type != VoiceCommand.Type.SEARCH || !c.target.equals("youtube"));
        }
        assertEquals("SEARCH [youtube] [kesariya]", said("put on the song kesariya"));
        assertTrue("a song guess is marked loose", VoiceCommand.parse("play believer").loose);
        assertFalse("an app named is not a guess", VoiceCommand.parse("play believer on youtube").loose);
    }

    @Test public void searchThenActOnTheResults() {
        assertEquals(Arrays.asList("search believer on youtube", "play the first video"),
                VoiceCommand.stepTexts("open youtube and search believer and play the first video"));
        assertEquals(Arrays.asList("search lofi on youtube", "play the first one"),
                VoiceCommand.stepTexts("open youtube search lofi and play the first one"));
        assertEquals(Arrays.asList("search believer on youtube", "play the second one"),
                VoiceCommand.stepTexts("search believer on youtube and play the second one"));
        assertEquals(Arrays.asList("search tom and jerry", "play the first video"),
                VoiceCommand.stepTexts("search tom and jerry and play the first video"));
        assertEquals(Arrays.asList("search believer on youtube", "scroll down", "play the first one"),
                VoiceCommand.stepTexts("search believer on youtube then scroll down and play the first one"));
        assertEquals(Arrays.asList("search lofi on youtube", "scroll down", "play the second video"),
                VoiceCommand.stepTexts("open youtube and search lofi and scroll down and play the second video"));
        assertEquals(Arrays.asList("search shoes on amazon", "scroll down"),
                VoiceCommand.stepTexts("search shoes on amazon and scroll down"));
        assertTrue(VoiceCommand.runsAsSteps("open youtube and search believer and play the first video"));
        assertEquals("SEARCH [youtube] [believer]", said("search believer on youtube"));
    }

    @Test public void andInsideTheSearchWordsStaysInTheSearch() {
        assertNull(VoiceCommand.searchThen("search salt and pepper"));
        assertNull(VoiceCommand.searchThen("search tom and jerry on youtube"));
        assertEquals("SEARCH [youtube] [tom and jerry]", said("search tom and jerry on youtube"));
        assertFalse(VoiceCommand.runsAsSteps("search salt and pepper"));
    }
}
