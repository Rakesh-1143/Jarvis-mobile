package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** With no AI key, "how are you", "who are you" and "good job" still get a short answer; "speak slowly" slows the voice. */
public class SmallTalkNoKeyTest {
    @Test public void smallTalk() {
        assertEquals("I'm good and ready, Boss. What should I do?", NoKeyAnswer.mood("How are you?"));
        assertEquals("I'm good and ready, Boss. What should I do?", NoKeyAnswer.mood("kaise ho jarvis"));
        assertEquals("I'm Jarvis, your voice assistant on this phone, Boss. Say: what can you do.", NoKeyAnswer.mood("what's your name"));
        assertEquals("Thank you, Boss.", NoKeyAnswer.mood("you're awesome"));
    }

    @Test public void slowly() {
        assertEquals(VoiceCommand.Type.SPEECH_SPEED, VoiceCommand.parse("speak slowly").type);
    }
}
