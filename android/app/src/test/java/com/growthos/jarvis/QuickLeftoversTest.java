package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;

import org.junit.Test;

/**
 * "jawab do rahul ko haan" is a reply to Rahul saying "haan" (as "reply to rahul saying haan"), not a reply to the
 * last chat with the words "rahul ko haan"; and Telugu-script commands said with a comma between them run as steps.
 */
public class QuickLeftoversTest {
    private static String said(String text) {
        VoiceCommand c = VoiceCommand.parse(text);
        return c.type + " [" + c.target + "] [" + c.message + "]";
    }

    @Test public void hindiReplyToANamedPerson() {
        assertEquals(said("reply to rahul saying haan"), said("jawab do rahul ko haan"));
        assertEquals("SEND_MESSAGE [rahul] [haan]", said("jawab do rahul ko haan"));
        assertEquals("SEND_MESSAGE [rahul] [haan]", said("rahul ko jawab do haan"));
        assertEquals("SEND_MESSAGE [rahul] [ok]", said("rahul ko reply karo ok"));
        assertEquals("SEND_MESSAGE [priya] [main aa raha hoon]", said("reply karo priya ko main aa raha hoon"));
        // No name: still a reply to the chat on the screen, as before.
        assertEquals("REPLY [] [haan]", said("jawab do haan"));
        // A message to a named person is SEND_MESSAGE, which asks before sending.
    }

    @Test public void teluguScriptCommaSplitsCommands() {
        assertTrue(ScreenVoiceProbeTest.fits("వైఫై ఆన్ చెయ్యి, బ్లూటూత్ ఆఫ్ చెయ్యి", "TOGGLE:wifi=on + TOGGLE:bluetooth=off"));
        assertEquals(Arrays.asList("వైఫై ఆన్ చెయ్యి", "బ్లూటూత్ ఆఫ్ చెయ్యి"), VoiceCommand.stepTexts("వైఫై ఆన్ చెయ్యి, బ్లూటూత్ ఆఫ్ చెయ్యి"));
        assertTrue(ScreenVoiceProbeTest.fits("అమ్మ కి కాల్ చెయ్యి, టార్చ్ ఆపు", "CALL:amma + TORCH:off"));
        // ", tarvata ..." still splits once, into the same two steps.
        assertTrue(ScreenVoiceProbeTest.fits("వైఫై ఆన్ చెయ్యి, తర్వాత యూట్యూబ్ తెరువు", "TOGGLE:wifi=on + OPEN_APP:youtube"));
        // A comma inside a message stays in the message: one step.
        assertTrue(ScreenVoiceProbeTest.fits("రవి కి హాయ్, ఎలా ఉన్నావు అని పంపు", "SEND_MESSAGE:ravi=హాయ్, ఎలా ఉన్నావు"));
        assertEquals("wifi on cheyyi", TeluguScript.latin("వైఫై ఆన్ చెయ్యి"));
    }
}
