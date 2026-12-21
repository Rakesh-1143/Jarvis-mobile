package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import org.junit.Test;

/** "No" right after an action marks a mistake; the same words later are checked first; failed screen steps are misses. */
public class LearnFromMistakesTest {
    @Test public void bareNoRightAfterAnActionIsAMistake() {
        assertTrue(Learning.saysThatWasWrong("no"));
        assertTrue(Learning.saysThatWasWrong("No no"));
        assertTrue(Learning.saysThatWasWrong("not that"));
        assertTrue(Learning.saysThatWasWrong("that's not what I asked for"));
        assertTrue(Learning.saysThatWasWrong("I didn't ask for that"));
        assertTrue(Learning.saysThatWasWrong("hey jarvis no"));
        assertTrue(Learning.saysThatWasWrong("adi kaadu"));
        // "stop" pauses music and "no, play Believer" is a new request: neither is a bare "that was wrong"
        assertFalse(Learning.saysThatWasWrong("stop"));
        assertFalse(Learning.saysThatWasWrong("no play believer"));
        assertFalse(Learning.saysThatWasWrong("not now"));
        assertFalse(Learning.saysThatWasWrong("open youtube"));
    }

    @Test public void onlyActionsCanBeMistakes() {
        assertTrue(Learning.doubtWorthy(VoiceCommand.Type.OPEN_APP));
        assertTrue(Learning.doubtWorthy(VoiceCommand.Type.TAP));
        assertTrue(Learning.doubtWorthy(VoiceCommand.Type.PLAY_ITEM));
        assertFalse(Learning.doubtWorthy(VoiceCommand.Type.TIME)); // an answer, not an action
        assertFalse(Learning.doubtWorthy(VoiceCommand.Type.CANCEL));
        assertFalse(Learning.doubtWorthy(null));
    }

    @Test public void remembersAndChecksTheSameWordsOnly() {
        Learning.Book b = new Learning.Book();
        assertTrue(b.doubt("play some music", "opened Spotify"));
        Learning.Doubt d = b.doubtFor("please play some music");
        assertNotNull(d); // filler words don't matter
        assertEquals("opened Spotify", d.what);
        assertEquals(1, d.count);
        assertNull(b.doubtFor("play some songs")); // similar words never match
        assertTrue(b.doubt("play some music", "opened YouTube Music"));
        assertEquals(2, b.doubtFor("play some music").count);
        assertEquals("opened YouTube Music", b.doubtFor("play some music").what);
        assertFalse(b.doubt("", "x"));
        // Kept across restarts
        Learning.Book again = Learning.Book.parse(b.lines());
        assertEquals(2, again.doubtFor("play some music").count);
        assertTrue(again.clearDoubt("play some music"));
        assertNull(again.doubtFor("play some music"));
        assertTrue(again.isEmpty());
    }

    @Test public void saysBackWhatItDid() {
        assertEquals("opened Spotify", Learning.whatIDid("opened Spotify; screen: Home, Search"));
        assertEquals("did that", Learning.whatIDid("understood as 2 steps on the phone"));
        assertEquals("did that", Learning.whatIDid(""));
    }

    @Test public void failedScreenStepsAreMisses() {
        assertTrue(Learning.isMiss("nothing called 'send' on screen; screen: Chats"));
        assertTrue(Learning.isMiss("could not tap item 2"));
        assertTrue(Learning.isMiss("no item 3; screen: Settings"));
        assertTrue(Learning.isMiss("connect: earbuds not listed"));
        assertTrue(Learning.isMiss("could not open chat ravi"));
        assertTrue(Learning.isMiss("app not found: hotstar")); // as before
        assertFalse(Learning.isMiss("tapped Send"));
        assertFalse(Learning.isMiss("opened Spotify"));
    }

    @Test public void whatHaveYouLearnedMentionsThem() {
        Learning.Book b = new Learning.Book();
        b.doubt("play some music", "opened Spotify");
        assertTrue(Learning.speak(b).contains("One thing you said no to; I'll check with you before doing them again."));
        b.miss("tap send");
        assertTrue(Learning.speak(b).contains("Things I couldn't do: tap send."));
        assertEquals(Arrays.asList("M\t1\ttap send", "D\t1\tplay music\topened Spotify"), b.lines());
    }
}
