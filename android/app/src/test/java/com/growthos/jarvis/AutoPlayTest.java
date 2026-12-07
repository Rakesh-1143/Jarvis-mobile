package com.growthos.jarvis;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import org.junit.Test;

/** "play believer" starts the song instead of only showing YouTube results. */
public class AutoPlayTest {
    @Test public void playWordsMeanStartIt() {
        for (String s : new String[]{"play believer", "Hey Jarvis, play believer song", "please play arijit singh songs on youtube",
                "put on some lofi", "listen to kesariya", "watch leo trailer on youtube", "can you play shape of you",
                "believer song pettu", "naatu naatu paata play cheyyi", "Jarvis play believer."}) {
            assertTrue(s, VoiceCommand.wantsPlay(s));
        }
    }

    @Test public void searchingIsNotPlaying() {
        for (String s : new String[]{"search believer on youtube", "find leo trailer", "open youtube and search believer",
                "what is believer about", "display settings", "replay", ""}) {
            assertFalse(s, VoiceCommand.wantsPlay(s));
        }
        assertFalse(VoiceCommand.wantsPlay(null));
    }

    @Test public void tapsOnlyWhenTheResultsAreForThisSearch() {
        assertTrue(Searches.showsResultsFor(Arrays.asList("Search YouTube", "believer", "Imagine Dragons - Believer (Official Music Video)"), "believer"));
        assertTrue(Searches.showsResultsFor(Arrays.asList("Arijit Singh songs"), "arijit singh"));
        assertFalse("still the home feed", Searches.showsResultsFor(Arrays.asList("Home", "Shorts", "Cooking video 2M views"), "believer"));
        assertFalse(Searches.showsResultsFor(Collections.emptyList(), "believer"));
        assertFalse(Searches.showsResultsFor(Arrays.asList("believer"), " "));
    }

    @Test public void musicAppsArePlayers() {
        assertTrue(Searches.isPlayer(Searches.MUSIC));
        assertTrue(Searches.isPlayer(Searches.SPOTIFY));
        assertFalse(Searches.isPlayer(Searches.YOUTUBE));
        assertFalse(Searches.isPlayer(null));
    }
}
