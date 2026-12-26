package com.growthos.jarvis;

import static org.junit.Assert.*;
import org.json.JSONObject;
import org.junit.Test;

/** Typed phone actions from the chat: only the short allowlist is done by the phone, everything else stays with the chat. */
public class TypedCommandsTest {
    private static VoiceCommand.Type type(String text) {
        VoiceCommand c = TypedCommands.allowed(text);
        return c == null ? null : c.type;
    }

    @Test public void allowlistedActionsAreDoneByThePhone() {
        assertEquals(VoiceCommand.Type.CALL, type("call amma"));
        assertEquals(VoiceCommand.Type.CALL, type("call 98765 43210"));
        assertEquals(VoiceCommand.Type.OPEN_APP, type("open camera"));
        assertEquals(VoiceCommand.Type.BATTERY, type("battery"));
        assertEquals(VoiceCommand.Type.BATTERY, type("what's my battery level"));
        assertEquals(VoiceCommand.Type.TORCH, type("turn on torch"));
        assertEquals(VoiceCommand.Type.ALARM, type("set alarm for 6:30 am"));
        assertEquals(VoiceCommand.Type.TIMER, type("set a timer for 5 minutes"));
        assertEquals(VoiceCommand.Type.VOLUME, type("volume up"));
    }

    @Test public void everythingElseStaysWithTheChat() {
        String[] chat = {"send message to ravi saying hi", "search cats on google", "tell me a joke",
                "which phone has the best battery for gaming", "delete all reminders", "remind me to call amma at 5 pm",
                "call him", "call this number", "turn on wifi", "what is the weather", ""};
        for (String t : chat) assertNull(t, TypedCommands.allowed(t));
        assertNull(TypedCommands.allowed(null));
        StringBuilder longText = new StringBuilder("call amma");
        while (longText.length() <= TypedCommands.MAX_TEXT) longText.append(" please");
        assertNull(TypedCommands.allowed(longText.toString()));
    }

    @Test public void notAllowedNeverTouchesThePhone() {
        // No context and a starter that fails the test: a refused command must return before using either.
        assertEquals("{\"handled\":false}", TypedCommands.run(null, "send message to ravi saying hi", i -> fail("started " + i)));
        assertEquals("{\"handled\":false}", TypedCommands.run(null, "tell me a joke", i -> fail("started " + i)));
    }

    @Test public void answersInThePagesFormat() throws Exception {
        JSONObject o = new JSONObject(TypedCommands.handled("Torch on, Boss."));
        assertTrue(o.getBoolean("handled"));
        assertEquals("Torch on, Boss.", o.getString("say"));
        assertFalse(new JSONObject(TypedCommands.notHandled()).getBoolean("handled"));
    }

    @Test public void callsOnlyOpenTheDialer() throws Exception {
        // Read the source: Gradle's unit tests use a stub android.jar where Intent.getAction() returns null.
        String src = null;
        for (String root : new String[]{"src/main/", "app/src/main/", "android/app/src/main/"}) {
            java.io.File f = new java.io.File(root + "java/com/growthos/jarvis/TypedCommands.java");
            if (f.exists()) src = new String(java.nio.file.Files.readAllBytes(f.toPath()), java.nio.charset.StandardCharsets.UTF_8);
        }
        assertNotNull("TypedCommands.java not found", src);
        assertTrue(src.contains("new Intent(Intent.ACTION_DIAL"));
        assertFalse(src.contains("ACTION_CALL"));
        assertFalse(src.contains("ACTION_CALL_PRIVILEGED"));
    }

    @Test public void asksWhichOneForSharedNames() {
        java.util.List<AppMatcher.App> two = java.util.Arrays.asList(new AppMatcher.App("Ravi Teja", "1"), new AppMatcher.App("Ravi Kumar", "2"));
        assertEquals("Boss, I have 2 contacts called ravi: Ravi Teja or Ravi Kumar. Type the full name.", TypedCommands.whichOne("ravi ", two));
    }

    /** The page asked a server that sleeps for it: "play believer on youtube" is the app's own job. */
    @Test public void youTubeIsOpenedByTheApp() {
        for (String t : new String[] {"play believer on youtube", "Hey Jarvis, play believer on YouTube please", "search believer on youtube", "open youtube and play believer", "play believer on yt"}) {
            VoiceCommand c = TypedCommands.allowed(t);
            assertNotNull(t, c);
            assertEquals(t, VoiceCommand.Type.SEARCH, c.type);
            assertEquals(t, "believer", c.message);
        }
        for (String t : new String[] {"search for a job", "search ravi in whatsapp", "search shoes on amazon", "play chess with me", "how do I search on youtube"}) assertNull(t, TypedCommands.allowed(t));
    }
}
