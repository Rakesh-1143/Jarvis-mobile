package com.growthos.jarvis;

import static org.junit.Assert.*;
import org.junit.Test;

/** Which words open and close Jarvis's eyes, and which never do. */
public class EyesTest {
    private static Boolean said(String words) { return Eyes.command(words, false, true); }
    private static Boolean overheard(String words) { return Eyes.command(words, false, false); }

    @Test public void wordsThatNameTheEyesOpenThem() {
        for (String w : new String[]{"open your eyes", "Open your eyes.", "Hey Jarvis, open your eyes please", "can you open your eyes", "use your eyes", "live eyes", "start live camera", "vision mode",
                "look with the camera", "look at this with the camera", "see this through my camera and tell me the price", "use the camera to look at this", "camera talk",
                "aankhen kholo", "camera se dekho", "kallu teruvu", "nee kallu teruvu", "camera tho choodu"}) {
            assertEquals(w, Boolean.TRUE, said(w));
            assertEquals("also in conversation mode: " + w, Boolean.TRUE, overheard(w));
        }
    }

    @Test public void wordsForAnyoneCountOnlyWhenTheyAreForJarvis() {
        for (String w : new String[]{"look at this", "Look at this and tell me what it is", "look at what I\u2019m holding", "what am I holding", "what's in my hand", "what is this in my hand", "what's in front of me", "identify this", "recognise this object",
                "let me show you something", "can I show you something?", "ye dekho", "isko dekh ke batao", "mere haath mein kya hai", "idi choodu", "idi chusi cheppu", "naa chethilo emundi"}) {
            assertEquals(w, Boolean.TRUE, said(w));
            assertNull("maybe the TV: " + w, overheard(w));
        }
    }

    @Test public void thePhonesOwnCameraAndTheScreenStayAsTheyWere() {
        // What these did before: the camera app, a look at the screen, a question for the AI.
        for (String w : new String[]{"open camera", "open the camera", "open your camera", "turn on the camera", "take a photo", "camera", "close the camera", "turn off camera", "camera band karo",
                "what is this", "what's this", "what do you see", "idi enti", "ye kya hai", "read this for me", "translate this", "look here", "look at my last message", "look at this week's weather", "what is in front of the taj mahal",
                "open eye care", "open vision", "close my eyes for a minute", "stop looking", "show me something", "eyes", "the eyes", null, ""})
            assertNull(String.valueOf(w), said(w));
        assertEquals(VoiceCommand.Type.OPEN_APP, VoiceCommand.parse("open the camera").type);
        assertEquals(VoiceCommand.Type.CLOSE_APP, VoiceCommand.parse("close the camera").type);
        assertEquals(VoiceCommand.Type.SCREEN_LOOK, VoiceCommand.parse("what is this").type);
    }

    @Test public void theyCloseAgain() {
        for (String w : new String[]{"close your eyes", "shut your eyes", "turn off live camera", "aankhen band karo", "kallu moosuko"}) assertEquals(w, Boolean.FALSE, said(w));
        for (String w : new String[]{"stop looking", "don't look at it", "close it", "close the camera", "turn off camera", "camera band karo", "camera off cheyyi"}) {
            assertNull("closed already: another camera is meant: " + w, said(w));
            assertEquals("open: " + w, Boolean.FALSE, Eyes.command(w, true, true));
        }
        assertNull(Eyes.command("what is this", true, true));
    }
}
