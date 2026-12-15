package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

/** A third set of everyday wordings (not used while building), plus "again", "undo that", "turn it off". */
public class EverydayTest {
    private static final String[][] CASES = {
            // calls / messages
            {"give amma a call", "CALL"},
            {"can you call nanna for me", "CALL"},
            {"phone ravi", "CALL"},
            {"dial 9876543210", "CALL"},
            {"ring sita", "CALL"},
            {"whatsapp ravi that i'm running late", "SEND_MESSAGE"},
            {"text priya saying good night", "SEND_MESSAGE"},
            {"let amma know i reached home", "SEND_MESSAGE"},
            {"send ravi a message saying call me", "SEND_MESSAGE"},
            {"video call amma on whatsapp", "WHATSAPP_CALL"},
            // apps
            {"launch spotify", "OPEN_APP"},
            {"start the camera", "OPEN_APP"},
            {"open up instagram", "OPEN_APP"},
            {"take me to settings", "OPEN_APP"},
            {"open my gallery", "OPEN_APP"},
            // media
            {"play the next song", "MEDIA"},
            {"skip this song", "MEDIA"},
            {"resume music", "MEDIA"},
            {"go back to the previous song", "MEDIA"},
            {"play arijit singh songs on spotify", "SEARCH"},
            {"put some music on", "MEDIA"},
            // volume / brightness / switches
            {"turn the volume up", "VOLUME"},
            {"louder please", "VOLUME"},
            {"make it quieter", "VOLUME"},
            {"volume to 20 percent", "VOLUME_SET"},
            {"dim the screen", "BRIGHTNESS"},
            {"make the screen brighter", "BRIGHTNESS"},
            {"brightness to max", "BRIGHTNESS"},
            {"switch on wifi", "TOGGLE"},
            {"turn bluetooth off", "TOGGLE"},
            {"enable airplane mode", "TOGGLE"},
            {"disable mobile data", "TOGGLE"},
            {"turn on the hotspot", "TOGGLE"},
            {"turn the flashlight on", "TORCH"},
            {"torch please", "TORCH"},
            {"switch off the torch", "TORCH"},
            // time / date / weather / info
            {"what's the time right now", "TIME"},
            {"tell me the date", "DATE"},
            {"what day is it today", "DATE"},
            {"how's the weather today", "WEATHER"},
            {"is it going to rain tomorrow", "WEATHER"},
            {"weather in bangalore tomorrow", "WEATHER"},
            {"how much charge is left", "BATTERY"},
            {"what's my battery level", "BATTERY"},
            // alarms / timers / reminders
            {"wake me up at 5:45 tomorrow", "ALARM"},
            {"set an alarm for 7 in the morning", "ALARM"},
            {"alarm for 6 30", "ALARM"},
            {"set a timer for 3 minutes", "TIMER"},
            {"10 minute timer", "TIMER"},
            {"remind me to buy milk at 6 pm", "REMINDER"},
            {"remind me in an hour to call ravi", "REMINDER"},
            {"remind me every night at 10 to take tablets", "REMINDER_PLAN"},
            {"remind me next monday at 9 to pay fees", "REMINDER_PLAN"},
            {"stop the alarm", "ALARM_CONTROL"},
            {"snooze it", "ALARM_CONTROL"},
            // notes / lists / memory / expenses
            {"note that the wifi password is on the router", "NOTE"},
            {"make a note to call the plumber", "NOTE"},
            {"add eggs to the shopping list", "LIST_ADD"},
            {"what's on the grocery list", "LIST_READ"},
            {"remember my car is parked on level 3", "REMEMBER"},
            {"where did i park", "RECALL"},
            {"i paid 150 for auto", "EXPENSE_ADD"},
            {"spent 2000 on groceries", "EXPENSE_ADD"},
            {"how much have i spent this month", "EXPENSE_TOTAL"},
            // dnd / silent / quiet
            {"silent mode", "RINGER"},
            {"vibrate mode on", "RINGER"},
            {"turn off silent mode", "RINGER"},
            {"do not disturb for 30 minutes", "QUIET_FOR"},
            {"put the phone on silent for an hour", "QUIET_FOR"},
            // calendar / briefing / missed calls / notifications
            {"what's on my calendar today", "CALENDAR"},
            {"do i have any meetings tomorrow", "CALENDAR"},
            {"good morning jarvis", "BRIEFING"},
            {"what did i miss", "INFO"}, // catch me up: one summary of missed calls and messages
            {"any missed calls", "MISSED_CALLS"},
            {"who called me today", "MISSED_CALLS"},
            {"read my whatsapp messages", "READ_NOTIFICATIONS"},
            // screen / system
            {"take a screenshot", "SCREENSHOT"},
            {"lock the screen", "LOCK"},
            {"go to home screen", "HOME"},
            {"show recent apps", "RECENTS"},
            {"scroll down a bit", "SCROLL"},
            {"open quick settings", "PHONE_ACTION"},
            {"close all apps", "PHONE_ACTION"},
            {"find my phone", "FIND_PHONE"},
            // navigation
            {"take me to the nearest petrol bunk", "NAVIGATE"},
            {"directions to hyderabad airport", "NAVIGATE"},
            {"how do i get to charminar", "NAVIGATE"},
            {"navigate home", "NAVIGATE"},
            // conversation
            {"thanks a lot", "CANCEL"},
            {"that's all for now", "CANCEL"},
            {"never mind", "CANCEL"},
            {"stop listening", "END_SESSION"},
            {"repeat that", "REPEAT"},
            {"say that again", "REPEAT"},
            // telugu-english
            {"ravi ki phone chey", "CALL"},
            {"amma ki message pettu nenu vastunna", "SEND_MESSAGE"},
            {"youtube terichu", "OPEN_APP"},
            {"pata aapu", "MEDIA"},
            {"volume thagginchu", "VOLUME"},
            {"alarm 6 ki pettu", "ALARM"},
            {"10 nimishala timer", "TIMER"},
            {"weather ela undi", "WEATHER"},
            {"time entha", "TIME"},
    };

    @Test public void understandsEverydayWordings() {
        StringBuilder wrong = new StringBuilder();
        for (String[] c : CASES) { VoiceCommand v = VoiceCommand.parse(c[0]); if (!v.type.name().equals(c[1])) wrong.append("\n  ").append(c[0]).append(" -> ").append(v.type); }
        assertEquals("misunderstood:" + wrong, 0, wrong.length());
    }

    private static String said(String text) { VoiceCommand c = VoiceCommand.parse(text); return c.type + " [" + c.target + "]"; }

    @Test public void contextCommands() {
        assertEquals("AGAIN []", said("do it again"));
        assertEquals("AGAIN []", said("one more time"));
        assertEquals("AGAIN []", said("malli cheyyi"));
        assertEquals("UNDO []", said("undo that"));
        assertEquals("UNDO []", said("change it back"));
        assertEquals("IT_SWITCH [off]", said("turn it off"));
        assertEquals("IT_SWITCH [on]", said("switch it back on"));
        assertEquals("IT_SWITCH [off]", said("adi off cheyyi"));
        assertEquals("REPEAT []", said("repeat that")); // still repeats what Jarvis said
    }

    private static VoiceCommand cmd(String said) { return VoiceCommand.parse(said); }

    @Test public void undoAndSwitchMeaning() {
        assertEquals("off", VoiceCommand.inverse(cmd("turn on the torch")).target);
        assertEquals("off", VoiceCommand.inverse(cmd("turn on bluetooth")).message);
        assertEquals("normal", VoiceCommand.inverse(cmd("put my phone on silent")).target);
        assertEquals("down", VoiceCommand.inverse(cmd("volume up")).target);
        assertEquals("pause", VoiceCommand.inverse(cmd("play some music")).target);
        assertEquals(VoiceCommand.Type.LIST_REMOVE, VoiceCommand.inverse(cmd("add milk to my shopping list")).type);
        assertEquals(VoiceCommand.Type.EXPENSE_UNDO, VoiceCommand.inverse(cmd("i spent 200 on lunch")).type);
        assertEquals(VoiceCommand.Type.DND, VoiceCommand.inverse(cmd("do not disturb for 30 minutes")).type);
        assertNull(VoiceCommand.inverse(cmd("call amma"))); // calls are never undone or repeated silently
        assertEquals("off", VoiceCommand.withState(cmd("turn on the torch"), false).target);
        assertEquals("off", VoiceCommand.withState(cmd("turn on wifi"), false).message);
        assertNull(VoiceCommand.withState(cmd("what time is it"), false));
    }
}
