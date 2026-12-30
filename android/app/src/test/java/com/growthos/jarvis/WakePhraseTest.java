package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** "Hey Jarvis" said anywhere in a sentence, "Stop Jarvis", and the 10-minute conversation window. */
public class WakePhraseTest {
    @Test public void wakePhraseAtTheStart() {
        assertEquals("open YouTube", WakePhrase.command("Hey Jarvis, open YouTube"));
        assertEquals("what time is it", WakePhrase.command("ok jarvis what time is it"));
        assertEquals("set a timer for 5 minutes", WakePhrase.command("jarvis set a timer for 5 minutes"));
    }

    @Test public void wakePhraseAtTheEnd() {
        assertEquals("open youtube", WakePhrase.command("open youtube hey jarvis"));
        assertEquals("what's the weather", WakePhrase.command("what's the weather, Jarvis?"));
    }

    @Test public void wakePhraseInTheMiddle() {
        assertEquals("turn on the torch", WakePhrase.command("so um hey jarvis turn on the torch"));
        assertEquals("open whatsapp", WakePhrase.command("I was saying hey jarvis open whatsapp"));
        // Words after the last wake phrase win.
        assertEquals("call amma", WakePhrase.command("hey jarvis hey jarvis call amma"));
    }

    @Test public void onlyTheWakePhrase() {
        assertEquals("", WakePhrase.command("hey jarvis"));
        assertEquals("", WakePhrase.command("Hey Jarvis."));
        assertEquals("", WakePhrase.command("hey jarvis hey jarvis"));
    }

    @Test public void commonMishearings() {
        assertEquals("open camera", WakePhrase.command("hey jervis open camera"));
        assertEquals("flip a coin", WakePhrase.command("a jarvas flip a coin"));
        assertTrue(WakePhrase.soundsLike("hey travis open camera"));
        assertFalse(WakePhrase.contains("hey travis open camera")); // too risky to strip, but confirms a soft wake
    }

    @Test public void keepsWhatWasSaidExactly() {
        // Commas split routines and capitals matter in dictated messages, so the rest is returned as heard.
        assertEquals("open YouTube, then set a timer for 5 minutes", WakePhrase.command("Hey Jarvis, open YouTube, then set a timer for 5 minutes"));
        assertEquals("message Ravi saying I'll be late, sorry!", WakePhrase.command("hey Jarvis message Ravi saying I'll be late, sorry!"));
        assertEquals("set a timer", WakePhrase.command("can you, Jarvis, set a timer"));
        // The kept punctuation does not confuse the command parser.
        assertEquals(VoiceCommand.parse("open youtube").type, VoiceCommand.parse(WakePhrase.command("Hey Jarvis, open YouTube.")).type);
        assertEquals(VoiceCommand.parse("set a timer for 5 minutes").type, VoiceCommand.parse(WakePhrase.command("Jarvis, set a timer for 5 minutes!")).type);
    }

    @Test public void theNameInsideASentenceIsNotAWakePhrase() {
        assertNull(WakePhrase.command("message Ravi Jarvis is ready"));
        assertNull(WakePhrase.command("play Kalki trailer"));
        assertNull(WakePhrase.command("play Kalki"));
        assertNull(WakePhrase.command("play a jarvis song"));
        assertFalse(WakePhrase.contains("tell mom that Jarvis works now"));
        // With a greeting it counts anywhere.
        assertEquals("play Kalki trailer", WakePhrase.command("hey kalki play Kalki trailer"));
        assertEquals("open maps", WakePhrase.command("Kalki open maps"));
    }

    /** "How do I turn on Hey Jarvis" asks about the name: it isn't cut at it. */
    @Test public void aQuestionAboutTheWakePhraseIsKeptWhole() {
        assertEquals("how do I turn on hey Jarvis", WakePhrase.command("how do I turn on hey Jarvis"));
        assertEquals("how do I turn on hey Jarvis", WakePhrase.command("hey Jarvis how do I turn on hey Jarvis"));
        assertEquals("do I have to say hey Jarvis every time", WakePhrase.command("do I have to say hey Jarvis every time"));
        assertEquals("open camera", WakePhrase.command("how do I look hey Jarvis open camera"));
    }

    @Test public void aDictatedMessageMayContainTheName() {
        assertEquals("send a message to mom saying hi Jarvis says hi",
                WakePhrase.command("hey Jarvis send a message to mom saying hi Jarvis says hi"));
        assertEquals("take a note that hey Jarvis is working", WakePhrase.command("ok jarvis take a note that hey Jarvis is working"));
        // Starting over is not dictation: the last command wins.
        assertEquals("open camera", WakePhrase.command("hey jarvis tell me the time hey jarvis open camera"));
        assertEquals("open youtube", WakePhrase.command("hey jarvis search hey jarvis open youtube"));
        assertEquals("stop", WakePhrase.command("hey jarvis type hey jarvis stop"));
        assertEquals("open camera", WakePhrase.command("jarvis jarvis open camera"));
        // Not dictation: the last wake phrase still wins.
        assertEquals("call amma", WakePhrase.command("hey jarvis hey jarvis call amma"));
    }

    @Test public void aMisheardNameIsRemovedOnlyAfterASoftWake() {
        assertNull(WakePhrase.command("hey travis open camera"));
        assertEquals("open camera", WakePhrase.afterSoftWake("hey travis open camera"));
        assertEquals("open camera", WakePhrase.afterSoftWake("hey jarvis open camera"));
        assertNull(WakePhrase.afterSoftWake("I love Travis Scott"));
        assertNull(WakePhrase.afterSoftWake("Travis Scott new song"));
        assertNull(WakePhrase.afterSoftWake("they told travis to call mom"));
    }

    @Test public void noWakePhrase() {
        assertNull(WakePhrase.command("open youtube"));
        assertNull(WakePhrase.command("jarvisville is a town"));
        assertNull(WakePhrase.command(null));
        assertFalse(WakePhrase.soundsLike("service is down"));
    }

    @Test public void oldWordsBeforeTheWakePhraseAreCut() {
        assertEquals("three four five six seven eight nine ten",
                WakePhrase.command("one two three four five six seven eight nine ten hey jarvis"));
    }

    @Test public void stopJarvisEndsTheConversation() {
        for (String s : new String[]{"stop jarvis", "Stop Jarvis.", "jarvis stop", "stop listening", "hey jarvis stop",
                "go to sleep", "jarvis go to sleep", "that's all jarvis", "thanks that's all jarvis", "bye jarvis", "okay stop jarvis now"}) {
            assertTrue(s, VoiceCommand.isEndSession(s));
            assertEquals(s, VoiceCommand.Type.END_SESSION, VoiceCommand.parse(s).type);
        }
    }

    @Test public void stopJarvisAfterOtherTalk() {
        assertTrue(VoiceCommand.endsWithStop("the weather in hyderabad is sunny stop jarvis"));
        assertTrue(VoiceCommand.endsWithStop("jarvis stop"));
        assertFalse(VoiceCommand.endsWithStop("stop jarvis from talking about the weather"));
        assertFalse(VoiceCommand.endsWithStop("open youtube hey jarvis"));
        assertTrue(VoiceCommand.isTurnOff("hey jarvis turn off jarvis"));
    }

    @Test public void otherStopsAreNotTheEndOfTheConversation() {
        assertFalse(VoiceCommand.isEndSession("stop the timer"));
        assertFalse(VoiceCommand.isEndSession("stop the music"));
        assertFalse(VoiceCommand.isEndSession("stop"));
        assertEquals(VoiceCommand.Type.STOP_LISTENING, VoiceCommand.parse("turn off jarvis").type);
        assertEquals(VoiceCommand.Type.STOP_LISTENING, VoiceCommand.parse("disable wake word").type);
    }

    @Test public void conversationWindowLastsTenMinutesFromTheLastCommand() {
        ActiveSession s = new ActiveSession(ActiveSession.DEFAULT_WINDOW_MS);
        assertFalse(s.active(0));
        s.start(1000);
        assertTrue(s.active(1000 + 9 * 60_000));
        assertEquals(10, s.minutesLeft(1000));
        s.touch(1000 + 9 * 60_000); // a command at minute 9 restarts the window
        assertTrue(s.active(1000 + 18 * 60_000));
        assertFalse(s.active(1000 + 19 * 60_000 + 1));
        s.start(0);
        s.end();
        assertFalse(s.active(1));
        s.touch(2); // a command after the end does not reopen it
        assertFalse(s.active(3));
    }

    @Test public void missesBackOffWhenTheRecognizerKeepsFailing() {
        ActiveSession s = new ActiveSession(60_000);
        s.start(0);
        assertEquals(150, s.missed());
        s.missed(); s.missed();
        assertEquals(500, s.missed());
        for (int i = 0; i < 30; i++) s.missed();
        assertEquals(5000, s.missed());
    }

    @Test public void backgroundChatterIsIgnored() {
        assertFalse(ActiveSession.worthAnswering("yeah okay", false));
        assertTrue(ActiveSession.worthAnswering("who won the match yesterday", false));
        assertTrue(ActiveSession.worthAnswering("torch", true));
    }
}
