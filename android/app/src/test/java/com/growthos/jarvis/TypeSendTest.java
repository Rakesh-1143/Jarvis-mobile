package com.growthos.jarvis;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.List;
import org.junit.Test;

public class TypeSendTest {
    private static void is(String said, String words, boolean bottom, boolean send) {
        assertArrayEquals(said, new String[]{words, bottom ? "1" : "0", send ? "1" : "0"}, TypeSend.parse(said));
    }

    @Test public void ownersPhrasings() {
        is("click on the text box and send hi", "hi", false, true);
        is("at the bottom there is a text area, click on it and send hi", "hi", true, true);
        is("at the bottom there is a text area click on it and send hi", "hi", true, true);
        is("there is a message box at the bottom tap on it and send hello", "hello", true, true);
        is("type hi and send", "hi", false, true);
        is("write hello in the message box and send it", "hello", false, true);
        is("there is a chat box at the bottom type hi in it", "hi", true, false);
        is("type hi in the chat box and send it", "hi", false, true);
        is("send hi here", "hi", false, true);
        is("send good morning in this chat", "good morning", false, true);
        is("tap the message box and type hello", "hello", false, false);
        is("click on the text box at the bottom and type how are you and send it", "how are you", true, true);
    }

    @Test public void leavesOtherCommandsAlone() {
        assertNull(TypeSend.parse("type hi")); // the plain TYPE command still does that
        assertNull(TypeSend.parse("type hi in the chat box")); // TYPE_IN by the box's name still does that
        assertNull(TypeSend.parse("type biryani in the search bar"));
        assertNull(TypeSend.parse("click on it and send it")); // tapping send, not typing "it"
        assertNull(TypeSend.parse("send a message to ravi saying hi here"));
        assertNull(TypeSend.parse("send hi"));
        assertNull(TypeSend.parse("send money here"));
        assertNull(TypeSend.parse("open whatsapp"));
        assertNull(TypeSend.parse(null));
    }

    @Test public void targets() {
        assertEquals("~send:bottom", TypeSend.target(new String[]{"hi", "1", "1"}));
        assertEquals("~", TypeSend.target(new String[]{"hi", "0", "0"}));
        assertEquals("~send", TypeSend.target(new String[]{"hi", "0", "1"}));
    }

    @Test public void voiceCommandRoutesToTypeIn() {
        VoiceCommand c = VoiceCommand.parse("at the bottom there is a text area, click on it and send hi");
        assertEquals(VoiceCommand.Type.TYPE_IN, c.type);
        assertEquals("~send:bottom", c.target);
        assertEquals("hi", c.message);
        c = VoiceCommand.parse("can you click on the text box and send hi");
        assertEquals(VoiceCommand.Type.TYPE_IN, c.type);
        assertEquals("~send", c.target);
        c = VoiceCommand.parse("type hi and send");
        assertEquals(VoiceCommand.Type.TYPE_IN, c.type);
        assertEquals("~send", c.target);
        List<String> steps = VoiceCommand.stepTexts("type hi and send");
        assertTrue(steps.toString(), steps.isEmpty()); // one step, not "type hi" then a separate "send it"
        assertEquals(VoiceCommand.Type.TYPE, VoiceCommand.parse("type hello").type);
    }

    @Test public void refusesCodesAndCards() {
        assertNotNull(TypeSend.refusal("4111 1111 1111 1111"));
        assertNotNull(TypeSend.refusal("123456"));
        assertNull(TypeSend.refusal("hi"));
        assertNull(TypeSend.refusal("see you at 5"));
    }

    @Test public void picksTheBox() {
        assertEquals(-1, TypeSend.pickBox(new int[0], new int[0], new boolean[0], false));
        // a search box at the top and the message box at the bottom
        assertEquals(1, TypeSend.pickBox(new int[]{100, 2000}, new int[]{180, 2100}, new boolean[]{false, false}, true));
        assertEquals(0, TypeSend.pickBox(new int[]{100, 2000}, new int[]{180, 2100}, new boolean[]{true, false}, false));
        assertEquals(1, TypeSend.pickBox(new int[]{100, 2000}, new int[]{180, 2100}, new boolean[]{true, false}, true));
        assertEquals(1, TypeSend.pickBox(new int[]{100, 2000}, new int[]{180, 2100}, new boolean[]{false, false}, false));
    }

    @Test public void picksTheSendButton() {
        int[] box = {40, 2000, 900, 2100};
        // menu top-left, attach left of the box, an unnamed icon right of it, a named Send button
        String[] labels = {"Open menu", "Attach file", "", "Send message"};
        int[][] rects = {{0, 50, 100, 150}, {0, 2000, 40, 2100}, {920, 2010, 1000, 2090}, {1000, 2010, 1080, 2090}};
        assertEquals(3, TypeSend.pickSend(labels, rects, box));
        // no named button: the unnamed icon on the box's row, to its right
        assertEquals(2, TypeSend.pickSend(new String[]{"Open menu", "Attach file", ""}, new int[][]{rects[0], rects[1], rects[2]}, box));
        // only voice and mic buttons: none
        assertEquals(-1, TypeSend.pickSend(new String[]{"Start voice mode", "Microphone"}, new int[][]{rects[2], rects[3]}, box));
        // send id name ("send_button" becomes "send button")
        assertEquals(0, TypeSend.pickSend(new String[]{"send button"}, new int[][]{rects[3]}, box));
        // an unnamed icon far above the box is not its send button
        assertEquals(-1, TypeSend.pickSend(new String[]{""}, new int[][]{{920, 50, 1000, 150}}, box));
    }

    @Test public void inputPlaceholders() {
        assertTrue(TypeSend.inputLabel("Reply to Claude"));
        assertTrue(TypeSend.inputLabel("Type a message"));
        assertFalse(TypeSend.inputLabel("Settings"));
        assertFalse(TypeSend.inputLabel(null));
    }
}
