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
        String[] chat = {"send message to ravi saying hi", "search cats on youtube", "tell me a joke",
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

    @Test public void callsOnlyOpenTheDialer() {
        assertEquals(android.content.Intent.ACTION_DIAL, TypedCommands.dial("919876543210").getAction());
        assertNotEquals(android.content.Intent.ACTION_CALL, TypedCommands.dial("919876543210").getAction());
    }

    @Test public void asksWhichOneForSharedNames() {
        java.util.List<AppMatcher.App> two = java.util.Arrays.asList(new AppMatcher.App("Ravi Teja", "1"), new AppMatcher.App("Ravi Kumar", "2"));
        assertEquals("Boss, I have 2 contacts called ravi: Ravi Teja or Ravi Kumar. Type the full name.", TypedCommands.whichOne("ravi ", two));
    }
}
