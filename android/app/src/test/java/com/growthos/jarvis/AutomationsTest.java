package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import org.junit.Test;

public class AutomationsTest {
    private static String said(String text) {
        VoiceCommand c = VoiceCommand.parse(text);
        return c.type + " [" + c.target + "] [" + c.message + "]";
    }

    @Test public void timeTriggers() {
        assertEquals("AUTOMATION_SAVE [time:daily 22:00] [turn on do not disturb | set brightness to 20 percent]",
                said("Every day at 10 pm, turn on do not disturb and set brightness to 20 percent"));
        assertEquals("DAILY_BRIEFING [07:00] []", said("every morning at 7 give me my briefing")); // as an automation it was refused on the locked phone
        assertEquals("AUTOMATION_SAVE [time:daily 07:00] [give me my briefing | turn on wifi]", said("every morning at 7 give me my briefing and turn on wifi"));
        assertEquals("AUTOMATION_SAVE [time:daily 06:30] [turn off do not disturb]", said("at 6:30 am every day turn off do not disturb"));
        assertEquals("AUTOMATION_SAVE [time:weekly:1 09:00] [put my phone on silent]", said("every monday at 9 am put my phone on silent"));
        assertEquals("AUTOMATION_SAVE [time:daily 22:00] [turn on do not disturb]", said("every day at ten pm turn on do not disturb"));
    }

    @Test public void eventTriggers() {
        assertEquals("AUTOMATION_SAVE [charger_on] [set volume to 30 percent]", said("when I plug in the charger, set volume to 30 percent"));
        assertEquals("AUTOMATION_SAVE [charger_off] [turn off the torch]", said("whenever I unplug the charger turn off the torch"));
        assertEquals("AUTOMATION_SAVE [headset_on] [play music]", said("when I connect my headphones, play music"));
        assertEquals("AUTOMATION_SAVE [headset_off] [pause]", said("when I disconnect my earbuds pause"));
        assertEquals("AUTOMATION_SAVE [unlock_morning] [give me my briefing]", said("when I unlock my phone in the morning, give me my briefing"));
        assertEquals("AUTOMATION_SAVE [unlock] [what's the weather]", said("when I unlock my phone what's the weather"));
        assertEquals("AUTOMATION_SAVE [battery_below:15] [turn on battery saver | brightness 20 percent]", said("when battery drops below 15 percent, turn on battery saver and brightness 20 percent"));
        assertEquals("AUTOMATION_SAVE [battery_below:15] [turn off bluetooth]", said("when the battery is low turn off bluetooth"));
        assertEquals("AUTOMATION_SAVE [time:daily 22:00] [routine:good night]", said("every day at 10 pm run my good night routine"));
    }

    @Test public void refusesStepsThatNeedSomeone() {
        // Calls, messages, tapping, deleting: never automatic.
        assertNotEquals(VoiceCommand.Type.AUTOMATION_SAVE, VoiceCommand.parse("when i plug in the charger call amma").type);
        assertNotEquals(VoiceCommand.Type.AUTOMATION_SAVE, VoiceCommand.parse("every day at 9 am send message to ravi saying hi").type);
        assertNotEquals(VoiceCommand.Type.AUTOMATION_SAVE, VoiceCommand.parse("when i unlock my phone clear my shopping list").type);
        assertNotEquals(VoiceCommand.Type.AUTOMATION_SAVE, VoiceCommand.parse("every day at 8 pm tap the button").type);
        assertFalse(VoiceCommand.automationSafe(VoiceCommand.Type.CALL));
        assertTrue(VoiceCommand.automationSafe(VoiceCommand.Type.TOGGLE));
    }

    @Test public void listDeleteAndWording() {
        assertEquals("AUTOMATION_LIST [] []", said("what are my automations"));
        assertEquals("AUTOMATION_DELETE [charger] []", said("delete the charger automation"));
        assertEquals("AUTOMATION_DELETE [all] []", said("delete all my automations"));
        assertEquals("AUTOMATION_DELETE [10 pm] []", said("delete the automation at 10 pm"));
        assertEquals("every day at 10:00 PM", Automations.describe("time:daily 22:00"));
        assertEquals("every Monday at 9:00 AM", Automations.describe("time:weekly:1 09:00"));
        assertEquals("when you plug in the charger", Automations.describe("charger_on"));
        assertEquals("the first time you unlock your phone in the morning", Automations.describe("unlock_morning"));
        assertEquals("when the battery drops below 15 percent", Automations.describe("battery_below:15"));
        assertEquals("turn on dnd, then run your good night routine", Automations.describeSteps(Arrays.asList("turn on dnd", "routine:good night")));
        assertTrue(Automations.matches("charger_on", Arrays.asList("set volume to 30 percent"), "charger"));
        assertTrue(Automations.matches("time:daily 22:00", Arrays.asList("turn on do not disturb"), "10 pm"));
        assertTrue(Automations.matches("headset_on", Arrays.asList("play music"), "headphones"));
        assertFalse(Automations.matches("headset_on", Arrays.asList("play music"), "charger"));
    }

    @Test public void otherCommandsUnchanged() {
        assertEquals(VoiceCommand.Type.REMINDER_PLAN, VoiceCommand.parse("remind me every day at 8 am to take medicine").type);
        assertEquals(VoiceCommand.Type.DAILY_BRIEFING, VoiceCommand.parse("brief me every morning at 7").type);
        assertEquals(VoiceCommand.Type.ROUTINE_SAVE, VoiceCommand.parse("when i say good night turn on do not disturb").type);
        assertEquals(VoiceCommand.Type.TEACH, VoiceCommand.parse("when i say cloud open claude").type);
    }
}
