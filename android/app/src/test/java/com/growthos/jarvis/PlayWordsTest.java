package com.growthos.jarvis;

import static org.junit.Assert.*;
import java.util.Arrays;
import org.junit.After;
import org.junit.Test;

/** Which words start the first video or song, and which only show the results. */
public class PlayWordsTest {
    private static String said(String s) {
        VoiceCommand c = VoiceCommand.parse(s);
        return (VoiceCommand.wantsPlay(s) ? "play " : "") + c.type + " " + c.target + ": " + c.message;
    }

    private static String type(String s) { VoiceCommand c = VoiceCommand.parse(s); return c.type + " " + c.target; }

    @After public void noAppsKnown() { SearchPlace.installed = null; }

    @Test public void theVideoStarts() {
        for (String s : new String[] {"play believer on youtube", "open youtube and play believer", "Hey Jarvis, can you open YouTube and play believer?", "open youtube then play believer", "go to youtube and put on believer", "open youtube, search believer and play it",
                "search believer on youtube and play it", "search for believer and play it", "youtube pe believer chalao", "youtube kholo aur believer chalao", "youtube open karke believer play karo", "youtube lo believer play chey", "youtube lo believer pettu", "youtube open chesi believer play cheyyi",
                "believer youtube lo play chey", "let me watch believer", "i want to watch believer on youtube", "start believer on youtube", "put believer on youtube", "यूट्यूब पर believer चलाओ", "యూట్యూబ్ లో believer పెట్టు"}) assertEquals(s, "play SEARCH youtube: believer", said(s));
        assertEquals("play SEARCH spotify: believer", said("open spotify and play believer"));
        assertEquals("play SEARCH youtube: songs", said("open youtube and play something"));
    }

    @Test public void onlyTheResultsAreShown() {
        for (String s : new String[] {"search believer on youtube", "open youtube and search believer", "find believer on youtube", "show me believer on youtube", "believer on youtube", "youtube lo believer chupinchu"}) assertEquals(s, "SEARCH youtube: believer", said(s));
        assertFalse(VoiceCommand.wantsPlay("search believer on youtube and play the second one")); // a step of its own, when the results are there
        assertFalse(VoiceCommand.wantsPlay(null));
    }

    @Test public void dontPlay() {
        assertEquals("MEDIA pause: ", said("gaana mat chalao"));
        assertEquals("MEDIA pause: ", said("music mat bajao"));
        assertFalse(VoiceCommand.wantsPlay("aaj ka alarm mat bajao"));
        assertEquals("CANCEL : ", said("don't play believer"));
    }

    /** Nothing to look for: it points at the screen, or is another job. */
    @Test public void noSearchForThese() {
        for (String s : new String[] {"open youtube and play the first video", "open youtube and play it", "open youtube and play next video", "open whatsapp and watch ravi's status", "open youtube and scroll down", "start a timer", "put the phone on silent", "let me see", "", "open youtube"}) assertNull(s, PlayWords.command(s));
        assertNull(PlayWords.command(null));
        assertEquals("play PLAY_ITEM 1: video", said("play the first video"));
        assertEquals("play MEDIA play: ", said("play music"));
        assertEquals("MEDIA next", type("play the next video on youtube"));
        assertEquals("MEDIA previous", type("play the previous song on spotify"));
        for (String s : new String[] {"open youtube and play shorts", "open youtube and watch shorts", "start shorts on youtube"}) assertEquals(s, "OPEN_APP youtube shorts", type(s));
        assertEquals("OPEN_APP netflix", type("let me watch netflix"));
        for (String s : new String[] {"put captions on youtube", "start a live on youtube", "see my history on youtube", "turn on subtitles on youtube"}) assertNull(s, PlayWords.command(s));
    }

    @Test public void oneJobOrTwo() {
        assertTrue(MultiTask.parts("open youtube, search believer and play it").isEmpty());
        assertTrue(MultiTask.parts("search believer on youtube and play it").isEmpty());
        assertEquals(Arrays.asList("play believer on youtube", "increase the volume"), MultiTask.parts("play believer on youtube and increase the volume"));
        assertFalse(PlayWords.oneJob("search believer and play the second one"));
        // With the phone's apps known, "youtube and increase the volume" is no app: the search was for "believer on youtube".
        SearchPlace.installed = Arrays.asList(new AppMatcher.App("YouTube", "com.google.android.youtube"));
        assertEquals(Arrays.asList("search believer on youtube", "increase the volume"), VoiceCommand.stepTexts("play believer on youtube and increase the volume"));
        assertEquals("believer", VoiceCommand.steps("play believer on youtube and increase the volume").get(0).message);
    }

    /** "Play it" right after a search starts the first result; before it played the song that was paused. */
    @Test public void playItAfterASearch() {
        VoiceCommand search = VoiceCommand.parse("search believer on youtube"), play = VoiceCommand.parse("play it");
        for (String s : new String[] {"play it", "play", "Jarvis play that please", "play the video", "chalao", "pettu"}) {
            VoiceCommand c = AfterThat.next(search, "search believer on youtube", s, VoiceCommand.parse(s), "");
            assertNotNull(s, c);
            assertEquals(s, "PLAY_ITEM 1 video", c.type + " " + c.target + " " + c.message);
        }
        assertNull(AfterThat.next(search, "play believer on youtube", "play it", play, "")); // it plays already: go on with it
        assertNull(AfterThat.next(VoiceCommand.search("amazon", "shoes"), "search shoes on amazon", "play it", play, ""));
        assertEquals(VoiceCommand.Type.MEDIA, AfterThat.next(search, "youtube pe believer chalao", "stop", VoiceCommand.parse("stop"), "").type);
    }

    @Test public void searchAndPlayAResultStaysOnThePhone() {
        for (String t : new String[] {"open youtube search telugu songs and play the first one", "Open YouTube and search believer and play the first video", "search lofi on youtube and play the second one, please", "open youtube, search lofi, then play the third video"}) {
            assertTrue(t, PlayWords.playsResult(t));
            assertEquals(t, 2, VoiceCommand.stepTexts(t).size());
        }
        for (String t : new String[] {"open amazon search shoes and open the first one", "open netflix search dark and play the first one", "open youtube and play believer", "search tom and jerry on youtube", null}) assertFalse(String.valueOf(t), PlayWords.playsResult(t));
    }
}
