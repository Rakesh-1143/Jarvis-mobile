package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.junit.Test;

/** The rule runner the Reword classes share, and the reader for a server's answer. */
public class WordRulesTest {
    private static final WordRules RULES = new WordRules(new String[][]{
            {"^(\\w+)\\s+ko\\s+(?:zara\\s+)?(?:call|(phone))\\s+lagao$", "call $1"},
            {"^play (.+)$", "play $1"},
            {"^play$", "never reached by play something"}});

    @Test public void theFirstRuleThatFitsTheWholeSentenceSaysIt() {
        assertEquals("call ravi", RULES.say("ravi ko call lagao"));
        assertEquals("a part that wasn't said adds nothing", "call ravi", RULES.say("ravi ko   zara call lagao"));
        assertNull("only part of the sentence fits", RULES.say("ravi ko call lagao abhi"));
        assertNull("the words stay the same", RULES.say("play kesariya"));
        assertNull(RULES.say(""));
        assertNull(RULES.say(null));
    }

    @Test public void onlyWordsTheParserReadsMakeACommand() {
        assertEquals(VoiceCommand.Type.CALL, WordRules.known("call ravi").type);
        assertNull(WordRules.known("blue seven elephant"));
        assertNull(WordRules.known(""));
        assertNull(WordRules.known(null));
    }

    @Test public void aServersAnswerIsReadWholeAndClosed() throws Exception {
        StringBuilder long1 = new StringBuilder();
        for (int i = 0; i < 3000; i++) long1.append("అమ్మ ");
        boolean[] closed = new boolean[1];
        // 7 bytes at a time: letters are cut in the middle, as on a real connection.
        InputStream in = new ByteArrayInputStream(long1.toString().getBytes(StandardCharsets.UTF_8)) {
            @Override public synchronized int read(byte[] b, int off, int len) { return super.read(b, off, Math.min(len, 7)); }
            @Override public void close() { closed[0] = true; }
        };
        assertEquals(long1.toString(), Streams.read(in));
        assertTrue(closed[0]);
        assertEquals("", Streams.read(null));
    }
}
