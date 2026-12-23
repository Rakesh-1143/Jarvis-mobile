package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Quicker answers: which sentences end the listen early, the pause between two jobs, and the start-up practice sentences. */
public class FasterAnswersTest {
    private static final String[] CLOSED = {"turn on wifi", "turn off the wi-fi", "switch on bluetooth", "turn on my hotspot", "turn off mobile data",
            "turn on airplane mode", "dark mode on", "bluetooth off", "wifi band karo", "wifi on karo", "bluetooth chalu kar do", "torch on cheyyi",
            "torch band karo", "volume full karo", "volume kam karo", "volume badhao", "volume penchu", "gaana band karo", "phone lock karo",
            "call cut karo", "cut the call", "end the call", "hang up", "battery kitna hai", "battery entha undi", "time kya hua", "time entha",
            "hey jarvis turn on the torch", "Jarvis, wifi off."};

    @Test public void moreFinishedCommandsEndTheListenEarly() {
        for (String s : CLOSED) {
            assertTrue(s, ClearCommand.complete(s));
            // Ending early is only right for words Jarvis then understands as they are.
            assertNotEquals(s, VoiceCommand.Type.UNKNOWN, VoiceCommand.parse(s).type);
        }
    }

    @Test public void sentencesThatGoOnKeepTheFullWait() {
        for (String s : new String[]{"turn on", "turn on the", "turn on wifi and", "turn on wifi and bluetooth", "wifi band karo aur", "turn on hotspot for",
                "turn on do not disturb", "do not disturb on", "volume", "volume up", "volume up to", "set volume to", "volume full", "mute the", "open youtube", "open whatsapp",
                "call", "call ravi", "end", "time", "time kya", "battery", "message ravi", "tell ravi wifi band karo", "send hi to ravi", "play a song", "turn off the alarm",
                "hey jarvis", "jarvis", "remind me", "pay ravi", "yes"})
            assertFalse(s, ClearCommand.complete(s));
    }

    @Test public void aJobThatIsOverNeedsNoPause() {
        assertEquals(StepWait.SHORT_MS, StepWait.before(VoiceCommand.Type.TORCH, VoiceCommand.Type.VOLUME_SET));
        assertEquals(StepWait.SHORT_MS, StepWait.before(VoiceCommand.Type.VOLUME, VoiceCommand.Type.OPEN_APP));
        // Whatever opens an app or a page, or is not known to be over, keeps the old pause.
        for (VoiceCommand.Type t : new VoiceCommand.Type[]{VoiceCommand.Type.OPEN_APP, VoiceCommand.Type.TIMER, VoiceCommand.Type.ALARM, VoiceCommand.Type.TOGGLE, VoiceCommand.Type.DND,
                VoiceCommand.Type.SEND_MESSAGE, VoiceCommand.Type.CALL, VoiceCommand.Type.BRIGHTNESS, VoiceCommand.Type.MEDIA, VoiceCommand.Type.UNKNOWN, null})
            assertEquals("" + t, StepWait.USUAL_MS, StepWait.before(t, VoiceCommand.Type.TORCH));
    }

    @Test public void anAppJustOpenedIsWaitedFor() {
        assertEquals(StepWait.APP_MS, StepWait.before(VoiceCommand.Type.OPEN_APP, VoiceCommand.Type.SCROLL));
        assertEquals(StepWait.APP_MS, StepWait.before(VoiceCommand.Type.SEARCH, VoiceCommand.Type.TAP));
        assertTrue(StepWait.forApp(VoiceCommand.Type.OPEN_APP, VoiceCommand.Type.SCROLL));
        assertFalse("search results load from the internet", StepWait.forApp(VoiceCommand.Type.SEARCH, VoiceCommand.Type.PLAY_ITEM));
        assertFalse(StepWait.forApp(VoiceCommand.Type.OPEN_APP, VoiceCommand.Type.TORCH));
        assertFalse(StepWait.forApp(VoiceCommand.Type.TORCH, VoiceCommand.Type.SCROLL));
    }

    @Test public void practiceSentencesAreUnderstoodAndChangeNothing() {
        VoiceCommand.Type[] before = types();
        WarmWords.run();
        org.junit.Assert.assertArrayEquals(before, types());
        assertEquals(VoiceCommand.Type.ALARM, VoiceCommand.parse(WarmWords.SENTENCES[4]).type); // Hindi script reaches the alarm rules
        assertEquals(VoiceCommand.Type.TORCH, VoiceCommand.parse(WarmWords.SENTENCES[5]).type); // Telugu script too
    }

    private static VoiceCommand.Type[] types() {
        VoiceCommand.Type[] t = new VoiceCommand.Type[CLOSED.length];
        for (int i = 0; i < t.length; i++) t[i] = VoiceCommand.parse(CLOSED[i]).type;
        return t;
    }
}
