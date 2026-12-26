package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** "Play a song" with nothing to go on with: what the answer to "What should I play, Boss?" becomes. */
public class MusicAskTest {

    @Test public void theAnswerIsWhatToPlay() {
        assertEquals("play telugu songs", MusicAsk.request("telugu songs"));
        assertEquals("play believer", MusicAsk.request(" believer "));
        assertEquals("a request of its own stays", "play believer on spotify", MusicAsk.request("play believer on spotify"));
        assertEquals("open spotify", MusicAsk.request("open spotify"));
        for (String any : new String[]{"anything", "any song", "something", "play anything", "kuch bhi", "edaina", "songs", "anything is fine"})
            assertEquals(any, "play latest songs", MusicAsk.request(any));
    }

    @Test public void theAnswerIsUnderstood() {
        for (String answer : new String[]{"telugu songs", "believer", "anything", "play arijit singh songs"})
            assertEquals(answer, VoiceCommand.Type.SEARCH, VoiceCommand.parse(MusicAsk.request(answer)).type);
    }
}
